package id.gayuh.musehub.studio.core

import com.google.gson.Gson
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object MuseSkillEngine {

    private const val SKILL_DEDUP_COSINE_THRESHOLD = 0.88f
    private const val ARCHIVE_CONFIDENCE_THRESHOLD = 0.30f
    private const val MAX_CLOUD_SAFE_BYTES = 640_000

    private val localVectorCache = ConcurrentHashMap<String, FloatArray>()

    private val SECRET_PATTERNS = listOf(
        Regex("""\bsk-[A-Za-z0-9_-]{16,}\b"""),
        Regex("""\bAIza[0-9A-Za-z_-]{20,}\b"""),
        Regex("""\bgh[pousr]_[A-Za-z0-9]{20,}\b"""),
        Regex("""\bxox[baprs]-[A-Za-z0-9-]{14,}\b"""),
        Regex("""(?i)\bBearer\s+[A-Za-z0-9._~+/=-]{16,}\b"""),
        Regex("""(?i)(api[_-]?key|token|password|secret|cookie)\s*[:=]\s*["']?[^\s"';]{8,}["']?""")
    )

    fun redactSecrets(input: String): String {
        var cleaned = input
        SECRET_PATTERNS.forEach { rx ->
            cleaned = rx.replace(cleaned) { match ->
                val raw = match.value
                val prefix = raw.substringBefore('=', "").substringBefore(':', "")
                if (prefix.isNotBlank() && raw.length > prefix.length + 2 && (raw.contains('=') || raw.contains(':'))) {
                    "$prefix=[REDACTED]"
                } else {
                    "[REDACTED_SECRET]"
                }
            }
        }
        return cleaned
    }

    fun upsertSkill(
        existing: List<SkillVaultItem>,
        category: String,
        title: String,
        summary: String,
        sourceContainerId: String,
        initialConfidence: Float = 0.74f
    ): List<SkillVaultItem> {
        val cleanCat = redactSecrets(category.trim().ifBlank { "umum" }).lowercase(Locale.ROOT)
        val cleanTitle = redactSecrets(title.trim().take(120))
        val cleanSummary = redactSecrets(summary.trim().take(600))
        if (cleanTitle.isBlank() || cleanSummary.isBlank()) return existing

        val newVec = MuseVectorVaultEngine.embed128("$cleanCat $cleanTitle $cleanSummary")
        var bestIdx = -1
        var bestSim = 0f

        existing.forEachIndexed { index, item ->
            if (!item.archived) {
                val itemVec = localVectorCache.getOrPut("skill_${item.id}_${item.version}") {
                    MuseVectorVaultEngine.embed128("${item.category} ${item.title} ${item.summary}")
                }
                val sim = MuseVectorVaultEngine.cosineSimilarity(newVec, itemVec)
                if (sim > bestSim) {
                    bestSim = sim
                    bestIdx = index
                }
            }
        }

        val now = System.currentTimeMillis()
        return if (bestIdx >= 0 && bestSim >= SKILL_DEDUP_COSINE_THRESHOLD) {
            val target = existing[bestIdx]
            val merged = target.copy(
                summary = if (cleanSummary.length >= target.summary.length) cleanSummary else "${target.summary}\n• $cleanSummary".take(700),
                version = target.version + 1,
                confidenceScore = (target.confidenceScore + 0.06f).coerceIn(0f, 1f),
                updatedAtMs = now
            )
            localVectorCache["skill_${merged.id}_${merged.version}"] =
                MuseVectorVaultEngine.embed128("${merged.category} ${merged.title} ${merged.summary}")
            existing.toMutableList().apply { set(bestIdx, merged) }
        } else {
            val created = SkillVaultItem(
                id = "sk-${now}-${existing.size + 1}",
                category = cleanCat,
                title = cleanTitle,
                summary = cleanSummary,
                sourceContainerId = sourceContainerId,
                confidenceScore = initialConfidence.coerceIn(0f, 1f),
                version = 1,
                archived = false,
                updatedAtMs = now
            )
            localVectorCache["skill_${created.id}_${created.version}"] = newVec
            listOf(created) + existing
        }
    }

    fun applyFeedbackToSkills(
        skills: List<SkillVaultItem>,
        sourceContainerId: String,
        positive: Boolean
    ): List<SkillVaultItem> {
        val delta = if (positive) 0.12f else -0.22f
        val now = System.currentTimeMillis()
        return skills.map { item ->
            if (item.sourceContainerId == sourceContainerId || sourceContainerId.isBlank()) {
                val nextScore = (item.confidenceScore + delta).coerceIn(0f, 1f)
                item.copy(
                    confidenceScore = nextScore,
                    archived = nextScore < ARCHIVE_CONFIDENCE_THRESHOLD,
                    updatedAtMs = now
                )
            } else item
        }
    }

    fun selectTopSkillsAndCapabilities(
        effectiveRole: String,
        query: String,
        skillVault: List<SkillVaultItem>,
        capabilityLedger: List<CapabilityEntry>,
        containerId: String
    ): Pair<String, String> {
        val qVec = MuseVectorVaultEngine.embed128("$effectiveRole $query")
        val topSkills = skillVault
            .filter { !it.archived && it.confidenceScore >= ARCHIVE_CONFIDENCE_THRESHOLD }
            .map { sk ->
                val vec = localVectorCache.getOrPut("skill_${sk.id}_${sk.version}") {
                    MuseVectorVaultEngine.embed128("${sk.category} ${sk.title} ${sk.summary}")
                }
                val score = MuseVectorVaultEngine.cosineSimilarity(qVec, vec) * 0.7f + sk.confidenceScore * 0.3f
                sk to score
            }
            .sortedByDescending { it.second }
            .take(3)
            .map { it.first }

        val skillsBlock = if (topSkills.isNotEmpty()) {
            buildString {
                appendLine("Top-${topSkills.size} Skill Kolektif Relevan:")
                topSkills.forEach { sk ->
                    appendLine("- [${sk.category}] ${sk.title} (v${sk.version}, conf ${(sk.confidenceScore * 100).toInt()}%): ${sk.summary.take(220)}")
                }
            }.trim()
        } else ""

        val caps = capabilityLedger.filter { it.containerId == containerId || it.kind == "SPACE" }.take(6)
        val capsBlock = if (caps.isNotEmpty()) {
            buildString {
                appendLine("Kapabilitas VM Terpasang (${containerId}):")
                caps.forEach { c ->
                    appendLine("- [${c.kind}] ${c.name}${if (c.usageNote.isNotBlank()) ": ${c.usageNote.take(120)}" else ""}")
                }
            }.trim()
        } else ""

        return skillsBlock to capsBlock
    }

    fun findFailoverOrchestrator(
        accounts: List<MuseAccount>,
        exhaustedContainerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): MuseAccount? {
        return accounts.firstOrNull { acc ->
            acc.containerId != exhaustedContainerId &&
                acc.status != "cooldown" &&
                (acc.cooldownUntilMs <= 0L || acc.cooldownUntilMs <= nowMs)
        }
    }

    fun reindexObsidianAndSkills(snapshot: WorkspaceSnapshot): Long {
        val startNs = System.nanoTime()
        snapshot.obsidianNodes.take(300).forEach { node ->
            localVectorCache["obs_${node.id}"] =
                MuseVectorVaultEngine.embed128("${node.title} ${node.tags.joinToString(" ")} ${node.content}")
        }
        snapshot.skillVault.take(300).forEach { sk ->
            localVectorCache["skill_${sk.id}_${sk.version}"] =
                MuseVectorVaultEngine.embed128("${sk.category} ${sk.title} ${sk.summary}")
        }
        return (System.nanoTime() - startNs) / 1_000_000L
    }

    fun pruneForCloudSync(snapshot: WorkspaceSnapshot, gson: Gson = Gson()): WorkspaceSnapshot {
        var current = snapshot.copy(
            skillVault = snapshot.skillVault
                .filter { !it.archived }
                .take(180)
                .map { it.copy(title = redactSecrets(it.title), summary = redactSecrets(it.summary)) },
            capabilityLedger = snapshot.capabilityLedger.take(120),
            obsidianNodes = snapshot.obsidianNodes.take(200),
            projectWorkspaces = snapshot.projectWorkspaces.take(25).map { p ->
                p.copy(
                    chatMessages = p.chatMessages.takeLast(35),
                    projectArtifacts = p.projectArtifacts.takeLast(25).map { art ->
                        art.copy(content = redactSecrets(art.content).take(6000))
                    }
                )
            }
        )
        if (gson.toJson(current).toByteArray(Charsets.UTF_8).size <= MAX_CLOUD_SAFE_BYTES) return current

        current = current.copy(
            projectWorkspaces = current.projectWorkspaces.map { p ->
                p.copy(
                    chatMessages = p.chatMessages.takeLast(12),
                    projectArtifacts = p.projectArtifacts.takeLast(12).map { it.copy(content = it.content.take(2200)) }
                )
            },
            liveCommsTurns = current.liveCommsTurns.takeLast(15),
            sharedCortex = current.sharedCortex.copy(episodicBus = current.sharedCortex.episodicBus.takeLast(10))
        )
        if (gson.toJson(current).toByteArray(Charsets.UTF_8).size <= MAX_CLOUD_SAFE_BYTES) return current

        return current.copy(
            obsidianNodes = current.obsidianNodes.take(80),
            skillVault = current.skillVault.take(80),
            projectWorkspaces = current.projectWorkspaces.take(10).map { p ->
                p.copy(chatMessages = p.chatMessages.takeLast(6))
            }
        )
    }
}
