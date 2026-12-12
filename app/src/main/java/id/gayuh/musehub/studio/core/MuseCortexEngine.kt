package id.gayuh.musehub.studio.core

import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object MuseCortexEngine {

    fun nextContainerId(accounts: List<MuseAccount>): String {
        val used = accounts.mapNotNull {
            it.containerId.removePrefix("CTR-").toIntOrNull()
        }.toSet()
        var n = 1
        while (n in used) n++
        return "CTR-${n.toString().padStart(2, '0')}"
    }

    fun normalizeHandle(rawName: String): String {
        val cleaned = rawName.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), ".")
            .trim('.')
            .ifBlank { "muse.agent" }
        return "@$cleaned"
    }

    fun initialLetters(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.ROOT)
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
            else -> "MS"
        }
    }

    fun toWebViewProfileName(containerId: String): String {
        return containerId.trim().uppercase(Locale.ROOT).replace("-", "_").ifBlank { "CTR_01" }
    }

    fun cleanChromeMobileUserAgent(defaultUa: String?): String {
        val base = defaultUa.orEmpty()
        if (base.isBlank()) {
            return "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
        }
        return base.replace("; wv)", ")").replace(" wv ", " ")
    }

    fun resolveOmniboxUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "https://muse.ai/"
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            return trimmed
        }
        if (trimmed.contains('.') && !trimmed.contains(' ')) {
            return "https://$trimmed"
        }
        return "https://muse.ai/"
    }

    fun nowIsoTimestamp(ms: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(ms))
    }

    fun nowShortTimestamp(ms: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date(ms))
    }

    fun nowDateShortTimestamp(ms: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
        return fmt.format(Date(ms))
    }

    fun parseTagsInput(raw: String): List<String> {
        return raw.split(",", "#", ";")
            .map { it.trim().lowercase(Locale.ROOT).replace(" ", "-") }
            .filter { it.isNotBlank() }
            .distinct()
    }

    fun formatCooldownRemaining(cooldownUntilMs: Long, nowMs: Long = System.currentTimeMillis()): String? {
        if (cooldownUntilMs <= nowMs) return null
        val mins = ((cooldownUntilMs - nowMs) / 60_000L).coerceAtLeast(1L)
        return if (mins >= 60L) "${mins / 60L}j ${mins % 60L}m" else "${mins}m"
    }

    fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun derivePbkdf2PinHashHex(pin: String, saltHex: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), saltHex.toByteArray(Charsets.UTF_8), 60_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        return derived.joinToString("") { "%02x".format(it) }
    }

    fun defaultPromptTemplates(): List<PromptTemplate> = listOf(
        PromptTemplate(
            id = "tpl-arch-audit",
            title = "Audit Arsitektur & Celah Bug",
            category = "Engineering",
            content = "[PERAN: {{ROLE}} · {{CONTAINER_ID}}]\nAudit rancangan berikut secara tajam: cari edge case, bottleneck performa, race condition, dan berikan perbaikan konkret."
        ),
        PromptTemplate(
            id = "tpl-handoff-clean",
            title = "Serah Terima Ringkas Antar-Muse",
            category = "Koordinasi",
            content = "[SERAH TERIMA {{CONTAINER_ID}}]\nRingkas status akhir, keputusan teknis yang sudah dikunci, file terdampak, serta 3 langkah berikutnya untuk akun penerus."
        ),
        PromptTemplate(
            id = "tpl-spec-implement",
            title = "Eksekusi Spesifikasi Produk",
            category = "Build",
            content = "[EKSEKUTOR {{ACCOUNT_NAME}}]\nImplementasikan fitur berikut sesuai Global DNA tanpa placeholder atau asumsi tersembunyi:\n"
        )
    )

    fun renderPromptTemplate(tpl: PromptTemplate, account: MuseAccount, cortex: SharedCortexState): String {
        val body = tpl.content
            .replace("{{CONTAINER_ID}}", account.containerId)
            .replace("{{ACCOUNT_NAME}}", account.name)
            .replace("{{ROLE}}", account.role)
        return if (account.inheritGlobalDna && cortex.globalDna.isNotBlank()) {
            "$body\n\n[Global DNA]\n${cortex.globalDna.take(800)}"
        } else body
    }

    fun buildContextHandshakeMarkdown(
        account: MuseAccount,
        cortex: SharedCortexState,
        objective: String = ""
    ): String = buildString {
        appendLine("[HANDSHAKE KONTEKS MUSEHUB · ${account.containerId} (${account.name} · ${account.role})]")
        if (objective.isNotBlank()) appendLine("Tujuan Sesi: $objective")
        if (account.systemPrompt.isNotBlank()) appendLine("Persona Akun: ${account.systemPrompt}")
        if (account.memoryContext.isNotBlank()) appendLine("Memori Lokal Akun: ${account.memoryContext}")
        if (account.inheritGlobalDna && cortex.globalDna.isNotBlank()) {
            appendLine("\n### Global Memory / DNA")
            appendLine(cortex.globalDna.take(1200))
        }
        val caps = cortex.projectCapsules.take(3)
        if (caps.isNotEmpty()) {
            appendLine("\n### Kapsul Proyek Aktif")
            caps.forEach { appendLine("- **${it.name}**: ${it.summary.take(240)}") }
        }
        val recentEp = cortex.episodicBus.take(4)
        if (recentEp.isNotEmpty()) {
            appendLine("\n### Jejak Episodik Terbaru")
            recentEp.forEach { appendLine("- [${it.sourceContainerId}] ${it.summary}") }
        }
    }.trim()

    fun buildLiveInterAccountRelayPrompt(
        speaker: MuseAccount,
        previousSpeakerName: String,
        previousContainerId: String,
        nextTargetName: String,
        nextTargetContainerId: String,
        topic: String,
        incomingMessage: String,
        cortex: SharedCortexState,
        roundNumber: Int
    ): String = buildString {
        appendLine("[DISKUSI ANTAR-AKUN MUSE · PUTARAN $roundNumber]")
        appendLine("Kamu adalah ${speaker.name} (${speaker.containerId}, peran: ${speaker.role}).")
        if (speaker.systemPrompt.isNotBlank()) appendLine("Instruksi Peranmu: ${speaker.systemPrompt}")
        appendLine("Topik Utama: $topic")
        appendLine("Pesan Masuk dari $previousSpeakerName ($previousContainerId):")
        appendLine(incomingMessage)
        appendLine()
        appendLine("Berikan tanggapan kritis, solusi konkret, atau koreksi yang langsung bisa diteruskan ke $nextTargetName ($nextTargetContainerId).")
        if (speaker.inheritGlobalDna && cortex.globalDna.isNotBlank()) {
            appendLine("Patokan Global DNA: ${cortex.globalDna.take(500)}")
        }
    }.trim()

    fun buildStudioFastRelayReply(
        speaker: MuseAccount,
        previousSpeakerName: String,
        nextTargetName: String,
        topic: String,
        incomingMessage: String,
        cortex: SharedCortexState
    ): String {
        val dnaHint = if (cortex.globalDna.isNotBlank()) {
            " (selaras dengan Global DNA: ${cortex.globalDna.take(90)})"
        } else ""
        return "[${speaker.containerId} · ${speaker.role}] Menanggapi $previousSpeakerName terkait \"$topic\"$dnaHint:\n" +
            "• Poin masukan diterima: ${incomingMessage.take(160)}\n" +
            "• Rekomendasi ${speaker.name}: validasi kontrak data, kunci edge case sebelum dioper ke $nextTargetName."
    }

    fun appendEpisodic(
        cortex: SharedCortexState,
        sourceAccount: MuseAccount,
        summary: String
    ): SharedCortexState {
        val entry = EpisodicEntry(
            id = "ep-${System.nanoTime()}",
            timestamp = nowShortTimestamp(),
            sourceContainerId = sourceAccount.containerId,
            sourceAccountName = sourceAccount.name,
            summary = summary.trim()
        )
        return cortex.copy(episodicBus = (listOf(entry) + cortex.episodicBus).take(30))
    }

    fun distillTranscriptIntoCapsule(rawTranscript: String, sourceAccount: MuseAccount): ProjectCapsule {
        val clean = rawTranscript.trim()
        val firstLine = clean.lineSequence().firstOrNull { it.isNotBlank() }?.take(48) ?: "Kapsul ${sourceAccount.containerId}"
        return ProjectCapsule(
            id = "cap-${System.currentTimeMillis()}",
            name = firstLine,
            summary = clean.take(400),
            architecturePatterns = clean.lineSequence().filter { it.contains("API", true) || it.contains("arsitektur", true) }.take(3).joinToString("; "),
            workflowRules = "Sumber: ${sourceAccount.name} (${sourceAccount.containerId})",
            lessonsLearned = clean.takeLast(240),
            updatedAt = nowDateShortTimestamp()
        )
    }

    fun promoteNoteToCapsule(note: OperatorNote): ProjectCapsule {
        return ProjectCapsule(
            id = "cap-${System.currentTimeMillis()}",
            name = note.title.ifBlank { "Catatan Operator" },
            summary = note.content.take(420),
            architecturePatterns = note.tags.joinToString(", "),
            workflowRules = "Dipromosikan dari Catatan (${note.category})",
            lessonsLearned = note.checklist.joinToString("; ") { "${if (it.done) "[x]" else "[ ]"} ${it.text}" },
            updatedAt = nowDateShortTimestamp()
        )
    }

    fun buildDeterministicAgentsAndStateBundle(account: MuseAccount, cortex: SharedCortexState): String {
        return buildString {
            appendLine("# AGENTS.md & STATE.md — ${account.containerId} (${account.name})")
            appendLine("Role: ${account.role} | Handle: ${account.handle}")
            appendLine("## Global DNA")
            appendLine(cortex.globalDna.ifBlank { "(Belum diisi)" })
            appendLine("## Project Capsules (${cortex.projectCapsules.size})")
            cortex.projectCapsules.take(6).forEach {
                appendLine("- **${it.name}**: ${it.summary}")
            }
        }.trim()
    }

    fun planQuotaFailover(
        accounts: List<MuseAccount>,
        failingAccountId: String,
        cooldownMinutes: Int,
        reason: String,
        cortex: SharedCortexState
    ): FailoverPlan {
        val now = System.currentTimeMillis()
        val until = now + cooldownMinutes.coerceAtLeast(1) * 60_000L
        val failing = accounts.find { it.id == failingAccountId }
        val updated = accounts.map {
            if (it.id == failingAccountId) it.copy(cooldownUntilMs = until, cooldownReason = reason.ifBlank { "Limit kuota" })
            else it
        }
        val nextAcc = updated.firstOrNull {
            it.id != failingAccountId && it.status != "paused" && it.cooldownUntilMs <= now
        }
        val nextCortex = if (failing != null) {
            appendEpisodic(cortex, failing, "Failover kuota ${cooldownMinutes}m -> ${nextAcc?.containerId ?: "antrean"}")
        } else cortex
        val packet = if (nextAcc != null) {
            buildContextHandshakeMarkdown(nextAcc, nextCortex, "Lanjutan Failover dari ${failing?.containerId ?: "CTR"}")
        } else ""
        val msg = if (nextAcc != null) {
            "Failover aktif: beralih ke ${nextAcc.name} (${nextAcc.containerId}). Paket handoff disalin."
        } else {
            "Cooldown ${cooldownMinutes}m dicatat. Belum ada akun cadangan aktif lain."
        }
        return FailoverPlan(updated, nextCortex, nextAcc, packet, msg)
    }
}
