package id.gayuh.musehub.studio.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import id.gayuh.musehub.studio.core.ArtifactKind
import id.gayuh.musehub.studio.core.BridgeChannel
import id.gayuh.musehub.studio.core.BridgeMessage
import id.gayuh.musehub.studio.core.CapabilityEntry
import id.gayuh.musehub.studio.core.CoordinationTask
import id.gayuh.musehub.studio.core.DomSelectorConfig
import id.gayuh.musehub.studio.core.EpisodicEntry
import id.gayuh.musehub.studio.core.LiveCommsTurn
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.MuseSkillEngine
import id.gayuh.musehub.studio.core.MuseVectorVaultEngine
import id.gayuh.musehub.studio.core.NoteChecklistItem
import id.gayuh.musehub.studio.core.ObsidianMemoryNode
import id.gayuh.musehub.studio.core.OperatorNote
import id.gayuh.musehub.studio.core.ProjectArtifact
import id.gayuh.musehub.studio.core.ProjectCapsule
import id.gayuh.musehub.studio.core.ProjectChatMessage
import id.gayuh.musehub.studio.core.ProjectWorkspace
import id.gayuh.musehub.studio.core.PromptTemplate
import id.gayuh.musehub.studio.core.SessionMessage
import id.gayuh.musehub.studio.core.SharedArtifactItem
import id.gayuh.musehub.studio.core.SharedCortexState
import id.gayuh.musehub.studio.core.SkillVaultItem
import id.gayuh.musehub.studio.core.ThemePreference
import id.gayuh.musehub.studio.core.WorkspaceSnapshot
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

data class CloudSyncOutcome(
    val ok: Boolean,
    val message: String,
    val snapshot: WorkspaceSnapshot? = null
)

class MuseRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("musehub_native_prefs_v1", Context.MODE_PRIVATE)
    private val workspaceFile = File(appContext.filesDir, "musehub_workspace_v1.json")
    private val gson: Gson = GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create()
    private val compactGson: Gson = GsonBuilder().disableHtmlEscaping().create()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    fun loadThemePreference(): ThemePreference {
        val raw = prefs.getString(KEY_THEME, ThemePreference.SYSTEM.name)
        return runCatching { ThemePreference.valueOf(raw ?: ThemePreference.SYSTEM.name) }
            .getOrDefault(ThemePreference.SYSTEM)
    }

    fun saveThemePreference(pref: ThemePreference) = prefs.edit().putString(KEY_THEME, pref.name).apply()

    fun loadCloudBaseUrl(): String =
        prefs.getString(KEY_CLOUD_URL, DEFAULT_CLOUD_URL)?.trim().orEmpty().ifBlank { DEFAULT_CLOUD_URL }.trimEnd('/')

    fun saveCloudBaseUrl(rawUrl: String) =
        prefs.edit().putString(KEY_CLOUD_URL, rawUrl.trim().trimEnd('/').ifBlank { DEFAULT_CLOUD_URL }).apply()

    fun loadCloudAuthCookie(): String = prefs.getString(KEY_CLOUD_COOKIE, "")?.trim().orEmpty()
    fun saveCloudAuthCookie(cookiePair: String) = prefs.edit().putString(KEY_CLOUD_COOKIE, cookiePair.trim()).apply()

    fun isLocalPinEnabled(): Boolean =
        !prefs.getString(KEY_LOCAL_PIN_HASH, "").isNullOrBlank() && !prefs.getString(KEY_LOCAL_PIN_SALT, "").isNullOrBlank()

    fun setupOrUpdateLocalPin(newPin: String): Boolean {
        val clean = newPin.trim()
        if (clean.length < 4 || clean.length > 64) return false
        val salt = MuseCortexEngine.generateSaltHex()
        val hash = MuseCortexEngine.derivePbkdf2PinHashHex(clean, salt)
        prefs.edit().putString(KEY_LOCAL_PIN_SALT, salt).putString(KEY_LOCAL_PIN_HASH, hash).apply()
        return true
    }

    fun verifyLocalPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_LOCAL_PIN_SALT, "") ?: return false
        val expected = prefs.getString(KEY_LOCAL_PIN_HASH, "") ?: return false
        if (salt.isBlank() || expected.isBlank()) return true
        return constantTimeEquals(MuseCortexEngine.derivePbkdf2PinHashHex(pin.trim(), salt), expected)
    }

    fun removeLocalPin() = prefs.edit().remove(KEY_LOCAL_PIN_SALT).remove(KEY_LOCAL_PIN_HASH).apply()

    fun loadBriefDraft(projectId: String): String =
        prefs.getString("${KEY_BRIEF_DRAFT_PREFIX}$projectId", "") ?: ""

    fun saveBriefDraft(projectId: String, draft: String) =
        prefs.edit().putString("${KEY_BRIEF_DRAFT_PREFIX}$projectId", draft).apply()

    fun clearBriefDraft(projectId: String) =
        prefs.edit().remove("${KEY_BRIEF_DRAFT_PREFIX}$projectId").apply()

    fun loadReaderFontScale(): Float =
        prefs.getFloat(KEY_READER_FONT_SCALE, 1.0f).coerceIn(0.95f, 1.35f)

    fun saveReaderFontScale(scale: Float) =
        prefs.edit().putFloat(KEY_READER_FONT_SCALE, scale.coerceIn(0.95f, 1.35f)).apply()

    fun loadWorkspace(): WorkspaceSnapshot {
        if (!workspaceFile.exists()) return migrateNonDestructive(WorkspaceSnapshot())
        return runCatching {
            val root = JsonParser.parseString(workspaceFile.readText(Charsets.UTF_8)).asJsonObject
            migrateNonDestructive(parseCompatibleWorkspaceJson(root))
        }.getOrElse { migrateNonDestructive(WorkspaceSnapshot()) }
    }

    fun saveWorkspace(snapshot: WorkspaceSnapshot) {
        val stamped = migrateNonDestructive(
            snapshot.copy(
                version = "5.4",
                updatedAtMs = System.currentTimeMillis(),
                updatedAtIso = MuseCortexEngine.nowIsoTimestamp()
            )
        )
        runCatching {
            val tmp = File(appContext.filesDir, "musehub_workspace_v1.json.tmp")
            tmp.writeText(gson.toJson(stamped), Charsets.UTF_8)
            if (!tmp.renameTo(workspaceFile)) {
                workspaceFile.writeText(gson.toJson(stamped), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun exportWorkspaceJson(snapshot: WorkspaceSnapshot): String = gson.toJson(migrateNonDestructive(snapshot))

    fun importWorkspaceJson(rawJson: String, current: WorkspaceSnapshot, mergeSafely: Boolean): WorkspaceSnapshot? {
        return runCatching {
            val incoming = migrateNonDestructive(parseCompatibleWorkspaceJson(JsonParser.parseString(rawJson).asJsonObject))
            if (!mergeSafely) return@runCatching incoming
            val cids = current.accounts.map { it.containerId }.toSet()
            val pIds = current.projectWorkspaces.map { it.id }.toSet()
            val sIds = current.skillVault.map { it.id }.toSet()
            val vIds = current.obsidianNodes.map { it.id }.toSet()
            val nIds = current.operatorNotes.map { it.id }.toSet()
            current.copy(
                accounts = current.accounts + incoming.accounts.filter { it.containerId !in cids },
                projectWorkspaces = current.projectWorkspaces + incoming.projectWorkspaces.filter { it.id !in pIds },
                skillVault = current.skillVault + incoming.skillVault.filter { it.id !in sIds },
                obsidianNodes = current.obsidianNodes + incoming.obsidianNodes.filter { it.id !in vIds },
                operatorNotes = current.operatorNotes + incoming.operatorNotes.filter { it.id !in nIds }
            )
        }.getOrNull()
    }

    fun authenticateCloudPinBlocking(baseUrl: String, pin: String): CloudSyncOutcome {
        val cleanUrl = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_CLOUD_URL }
        saveCloudBaseUrl(cleanUrl)
        val payload = JsonObject().apply { addProperty("pin", pin.trim()) }
        val req = Request.Builder()
            .url("$cleanUrl/api/auth/verify-pin")
            .header("Content-Type", "application/json")
            .header("X-Requested-With", "MuseHub")
            .post(compactGson.toJson(payload).toRequestBody(JSON_MEDIA))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { res ->
                val bodyText = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val errMsg = runCatching { JsonParser.parseString(bodyText).asJsonObject.get("error")?.asString }.getOrNull()
                        ?: "Verifikasi PIN Cloud gagal (HTTP ${res.code})."
                    return CloudSyncOutcome(false, errMsg)
                }
                res.headers("Set-Cookie")
                    .map { it.substringBefore(';').trim() }
                    .firstOrNull { it.startsWith("musehub_auth=") }
                    ?.let { saveCloudAuthCookie(it) }
                CloudSyncOutcome(true, "Terhubung ke Cloud KV MuseHub.")
            }
        }.getOrElse { err ->
            CloudSyncOutcome(false, "Gagal menghubungi Cloud: ${err.message ?: "Periksa jaringan"}")
        }
    }

    fun pullFromCloudBlocking(currentLocal: WorkspaceSnapshot): CloudSyncOutcome {
        val baseUrl = loadCloudBaseUrl()
        val cookie = loadCloudAuthCookie()
        val reqBuilder = Request.Builder().url("$baseUrl/api/muse/workspace-sync").header("X-Requested-With", "MuseHub").get()
        if (cookie.isNotBlank()) reqBuilder.header("Cookie", cookie)

        return runCatching {
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                val bodyText = res.body?.string().orEmpty()
                if (res.code == 401) return CloudSyncOutcome(false, "Sesi Cloud terkunci. Masukkan PIN Cloud terlebih dahulu.")
                if (!res.isSuccessful) return CloudSyncOutcome(false, "Gagal menarik data Cloud (HTTP ${res.code}).")
                val root = JsonParser.parseString(bodyText).asJsonObject
                val snapElem = root.get("snapshot")?.takeIf { it.isJsonObject }
                    ?: root.get("workspace")?.takeIf { it.isJsonObject }
                if (snapElem == null) {
                    return CloudSyncOutcome(true, "Cloud KV masih kosong — siap diisi dari perangkat.", currentLocal)
                }
                val remoteSnap = parseCompatibleWorkspaceJson(snapElem.asJsonObject)
                val remoteSelectors = root.getAsJsonObject("domSelectors")?.let { parseDomSelectors(it) }
                    ?: currentLocal.domSelectors
                val merged = migrateNonDestructive(
                    remoteSnap.copy(
                        domSelectors = remoteSelectors,
                        operatorNotes = remoteSnap.operatorNotes.ifEmpty { currentLocal.operatorNotes },
                        projectWorkspaces = remoteSnap.projectWorkspaces.ifEmpty { currentLocal.projectWorkspaces },
                        skillVault = remoteSnap.skillVault.ifEmpty { currentLocal.skillVault },
                        capabilityLedger = remoteSnap.capabilityLedger.ifEmpty { currentLocal.capabilityLedger },
                        obsidianNodes = remoteSnap.obsidianNodes.ifEmpty { currentLocal.obsidianNodes }
                    )
                )
                val reindexMs = MuseSkillEngine.reindexObsidianAndSkills(merged)
                saveWorkspace(merged)
                CloudSyncOutcome(true, "Tersinkron (${merged.accounts.size} akun, ${merged.projectWorkspaces.size} project, re-index ${reindexMs}ms).", merged)
            }
        }.getOrElse { err ->
            CloudSyncOutcome(false, "Koneksi tarik Cloud gagal: ${err.message ?: "Periksa jaringan"}")
        }
    }

    fun pushToCloudBlocking(snapshot: WorkspaceSnapshot): CloudSyncOutcome {
        val baseUrl = loadCloudBaseUrl()
        val cookie = loadCloudAuthCookie()
        val pruned = MuseSkillEngine.pruneForCloudSync(snapshot, compactGson)
        val nowMs = System.currentTimeMillis()
        val cortexTree = compactGson.toJsonTree(pruned.sharedCortex).asJsonObject
        val wireObj = JsonObject().apply {
            addProperty("version", "5.4")
            addProperty("updatedAtMs", nowMs)
            addProperty("updatedAtIso", MuseCortexEngine.nowIsoTimestamp(nowMs))
            addProperty("syncNotesToCloud", pruned.syncNotesToCloud)
            add("accounts", compactGson.toJsonTree(pruned.accounts))
            add("bridges", compactGson.toJsonTree(pruned.bridges))
            add("sharedCortex", cortexTree)
            add("promptTemplates", compactGson.toJsonTree(pruned.promptTemplates))
            add("projectWorkspaces", compactGson.toJsonTree(pruned.projectWorkspaces))
            add("skillVault", compactGson.toJsonTree(pruned.skillVault))
            add("capabilityLedger", compactGson.toJsonTree(pruned.capabilityLedger))
            add("obsidianNodes", compactGson.toJsonTree(pruned.obsidianNodes))
            if (pruned.syncNotesToCloud) add("operatorNotes", compactGson.toJsonTree(pruned.operatorNotes))
        }

        val reqBuilder = Request.Builder()
            .url("$baseUrl/api/muse/workspace-sync")
            .header("Content-Type", "application/json")
            .header("X-Requested-With", "MuseHub")
            .post(compactGson.toJson(wireObj).toRequestBody(JSON_MEDIA))
        if (cookie.isNotBlank()) reqBuilder.header("Cookie", cookie)

        return runCatching {
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (res.code == 401) return CloudSyncOutcome(false, "Sesi Cloud memerlukan verifikasi PIN ulang.")
                if (!res.isSuccessful) return CloudSyncOutcome(false, "Gagal menyimpan ke Cloud KV (HTTP ${res.code}).")
                CloudSyncOutcome(true, "Workspace v1.3.0 tersinkron ke Cloud KV (< 650 KB).")
            }
        }.getOrElse { err ->
            CloudSyncOutcome(false, "Koneksi kirim Cloud gagal: ${err.message ?: "Periksa jaringan"}")
        }
    }

    fun migrateNonDestructive(raw: WorkspaceSnapshot): WorkspaceSnapshot {
        val accountsWithOrch = if (raw.accounts.isNotEmpty() && raw.accounts.none { it.isOrchestrator }) {
            raw.accounts.mapIndexed { idx, a -> if (idx == 0) a.copy(isOrchestrator = true) else a }
        } else raw.accounts

        val projects = if (raw.projectWorkspaces.isEmpty()) {
            val migratedArts = raw.sharedArtifacts.mapIndexed { idx, sa ->
                ProjectArtifact(
                    id = sa.id,
                    projectId = "proj-default",
                    title = sa.title,
                    kind = ArtifactKind.ARTIFACT,
                    versionNumber = 1,
                    versionLabel = "v1",
                    sourceContainerId = sa.sourceContainerId,
                    content = sa.content,
                    updatedAt = sa.updatedAt
                )
            }
            listOf(
                ProjectWorkspace(
                    id = "proj-default",
                    title = "Project Utama",
                    orchestratorContainerId = accountsWithOrch.firstOrNull { it.isOrchestrator }?.containerId ?: "",
                    projectArtifacts = migratedArts
                )
            )
        } else raw.projectWorkspaces

        return raw.copy(
            version = "5.4",
            layoutMode = if (raw.layoutMode == 2) 2 else 1,
            accounts = accountsWithOrch,
            projectWorkspaces = projects,
            promptTemplates = raw.promptTemplates.ifEmpty { MuseCortexEngine.defaultPromptTemplates() }
        )
    }

    fun parseCompatibleWorkspaceJson(obj: JsonObject): WorkspaceSnapshot {
        val cortexObj = obj.getAsJsonObject("sharedCortex")
        val accounts = obj.getAsJsonArray("accounts")?.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val o = el.asJsonObject
            val name = o.optString("name").ifBlank { "Muse Account" }
            val msgs = o.getAsJsonArray("messages")?.mapNotNull { mEl ->
                if (!mEl.isJsonObject) return@mapNotNull null
                val m = mEl.asJsonObject
                SessionMessage(
                    id = m.optString("id").ifBlank { "m-${System.nanoTime()}" },
                    senderRole = m.optString("senderRole").ifBlank { "user" },
                    senderLabel = m.optString("senderLabel").ifBlank { name },
                    sourceAccountHandle = m.optString("sourceAccountHandle"),
                    content = m.optString("content"),
                    timestamp = m.optString("timestamp").ifBlank { "Baru saja" }
                )
            } ?: emptyList()
            MuseAccount(
                id = o.optString("id").ifBlank { "acc-${System.nanoTime()}" },
                containerId = o.optString("containerId").ifBlank { "CTR-01" },
                name = name,
                handle = MuseCortexEngine.normalizeHandle(o.optString("handle").ifBlank { name }),
                email = o.optString("email"),
                role = o.optString("role").ifBlank { "Engineering Agent" },
                portalUrl = o.optString("portalUrl").ifBlank { "https://muse.ai/" },
                accentColor = o.optString("accentColor").ifBlank { "blue" },
                avatarUrl = o.optString("avatarUrl"),
                status = o.optString("status").ifBlank { "active" },
                isOrchestrator = o.optBoolean("isOrchestrator", false),
                systemPrompt = o.optString("systemPrompt"),
                memoryContext = o.optString("memoryContext"),
                inheritGlobalDna = o.optBoolean("inheritGlobalDna", true),
                subscribedCapsuleIds = o.optStringList("subscribedCapsuleIds"),
                quickPrompts = o.optStringList("quickPrompts"),
                messages = msgs,
                lastActiveAt = o.optString("lastActiveAt").ifBlank { "Baru saja" },
                cooldownUntilMs = o.optLong("cooldownUntilMs", 0L),
                cooldownReason = o.optString("cooldownReason")
            )
        } ?: emptyList()

        val projectWorkspaces = obj.getAsJsonArray("projectWorkspaces")?.mapNotNull { pEl ->
            if (!pEl.isJsonObject) return@mapNotNull null
            val p = pEl.asJsonObject
            val pId = p.optString("id").ifBlank { "proj-${System.nanoTime()}" }
            val arts = p.getAsJsonArray("projectArtifacts")?.mapNotNull { aEl ->
                if (!aEl.isJsonObject) return@mapNotNull null
                val a = aEl.asJsonObject
                val kind = runCatching { ArtifactKind.valueOf(a.optString("kind").ifBlank { "ARTIFACT" }) }.getOrDefault(ArtifactKind.ARTIFACT)
                ProjectArtifact(
                    id = a.optString("id").ifBlank { "art-${System.nanoTime()}" },
                    projectId = pId,
                    title = a.optString("title").ifBlank { "Artefak" },
                    kind = kind,
                    versionNumber = a.optLong("versionNumber", 1L).toInt(),
                    versionLabel = a.optString("versionLabel").ifBlank { "v1" },
                    sourceContainerId = a.optString("sourceContainerId").ifBlank { "CTR-01" },
                    authorName = a.optString("authorName"),
                    content = a.optString("content"),
                    spaceUrl = a.optString("spaceUrl"),
                    feedbackScore = a.optLong("feedbackScore", 0L).toInt(),
                    updatedAt = a.optString("updatedAt"),
                    updatedAtMs = a.optLong("updatedAtMs", System.currentTimeMillis())
                )
            } ?: emptyList()
            val chats = p.getAsJsonArray("chatMessages")?.mapNotNull { cEl ->
                if (!cEl.isJsonObject) return@mapNotNull null
                val c = cEl.asJsonObject
                ProjectChatMessage(
                    id = c.optString("id").ifBlank { "pm-${System.nanoTime()}" },
                    projectId = pId,
                    senderRole = c.optString("senderRole").ifBlank { "user" },
                    senderName = c.optString("senderName").ifBlank { "User" },
                    senderContainerId = c.optString("senderContainerId"),
                    displayContent = c.optString("displayContent"),
                    rawContent = c.optString("rawContent"),
                    timestamp = c.optString("timestamp"),
                    attachmentLabels = c.optStringList("attachmentLabels")
                )
            } ?: emptyList()
            ProjectWorkspace(
                id = pId,
                title = p.optString("title").ifBlank { "Project" },
                status = p.optString("status").ifBlank { "idle" },
                activeStepLabel = p.optString("activeStepLabel"),
                orchestratorContainerId = p.optString("orchestratorContainerId"),
                projectSessionUrls = p.optStringMap("projectSessionUrls"),
                projectRoleOverrides = p.optStringMap("projectRoleOverrides"),
                projectArtifacts = arts,
                chatMessages = chats,
                turnCount = p.optLong("turnCount", 0L).toInt(),
                updatedAtMs = p.optLong("updatedAtMs", System.currentTimeMillis())
            )
        } ?: emptyList()

        val skillVault = obj.getAsJsonArray("skillVault")?.mapNotNull { sEl ->
            if (!sEl.isJsonObject) return@mapNotNull null
            val s = sEl.asJsonObject
            SkillVaultItem(
                id = s.optString("id").ifBlank { "sk-${System.nanoTime()}" },
                category = s.optString("category").ifBlank { "umum" },
                title = s.optString("title").ifBlank { "Skill" },
                summary = s.optString("summary"),
                sourceContainerId = s.optString("sourceContainerId"),
                confidenceScore = runCatching { s.get("confidenceScore").asFloat }.getOrDefault(0.72f),
                version = s.optLong("version", 1L).toInt(),
                archived = s.optBoolean("archived", false),
                updatedAtMs = s.optLong("updatedAtMs", System.currentTimeMillis())
            )
        } ?: emptyList()

        val capabilityLedger = obj.getAsJsonArray("capabilityLedger")?.mapNotNull { cEl ->
            if (!cEl.isJsonObject) return@mapNotNull null
            val c = cEl.asJsonObject
            CapabilityEntry(
                id = c.optString("id").ifBlank { "cap-${System.nanoTime()}" },
                containerId = c.optString("containerId").ifBlank { "CTR-01" },
                kind = c.optString("kind").ifBlank { "CLI" },
                name = c.optString("name").ifBlank { "Tool" },
                usageNote = c.optString("usageNote"),
                verified = c.optBoolean("verified", true),
                updatedAtMs = c.optLong("updatedAtMs", System.currentTimeMillis())
            )
        } ?: emptyList()

        val obsJson = obj.getAsJsonArray("obsidianNodes") ?: cortexObj?.getAsJsonArray("obsidianNodes")
        val obsidianNodes = obsJson?.mapNotNull { nEl ->
            if (!nEl.isJsonObject) return@mapNotNull null
            val n = nEl.asJsonObject
            val body = n.optString("content")
            ObsidianMemoryNode(
                id = n.optString("id").ifBlank { "obs-${System.nanoTime()}" },
                title = n.optString("title").ifBlank { "Node Memori" },
                content = body,
                scope = n.optString("scope").ifBlank { "GLOBAL" },
                sourceContainerId = n.optString("sourceContainerId").ifBlank { "GLOBAL" },
                tags = n.optStringList("tags"),
                wikiLinks = n.optStringList("wikiLinks").ifEmpty { MuseVectorVaultEngine.extractWikiLinks(body) },
                pinned = n.optBoolean("pinned", false),
                updatedAt = n.optString("updatedAt")
            )
        } ?: emptyList()

        val notes = obj.getAsJsonArray("operatorNotes")?.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val n = el.asJsonObject
            OperatorNote(
                id = n.optString("id").ifBlank { "note-${System.nanoTime()}" },
                title = n.optString("title").ifBlank { "Catatan" },
                content = n.optString("content"),
                category = n.optString("category").ifBlank { "ide" },
                tags = n.optStringList("tags"),
                pinned = n.optBoolean("pinned", false),
                createdAt = n.optString("createdAt"),
                updatedAt = n.optString("updatedAt")
            )
        } ?: emptyList()

        val templates = obj.getAsJsonArray("promptTemplates")?.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val t = el.asJsonObject
            val title = t.optString("title")
            val content = t.optString("content")
            if (title.isBlank() || content.isBlank()) null
            else PromptTemplate(t.optString("id").ifBlank { "tpl-${System.nanoTime()}" }, title, t.optString("category").ifBlank { "Custom" }, content)
        } ?: emptyList()

        val capsules = cortexObj?.getAsJsonArray("projectCapsules")?.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val c = el.asJsonObject
            ProjectCapsule(
                id = c.optString("id").ifBlank { "cap-${System.nanoTime()}" },
                name = c.optString("name").ifBlank { "Kapsul" },
                summary = c.optString("summary"),
                architecturePatterns = c.optString("architecturePatterns"),
                workflowRules = c.optString("workflowRules"),
                lessonsLearned = c.optString("lessonsLearned"),
                updatedAt = c.optString("updatedAt")
            )
        } ?: emptyList()

        return WorkspaceSnapshot(
            version = obj.optString("version").ifBlank { "5.4" },
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
            updatedAtIso = obj.optString("updatedAtIso"),
            syncNotesToCloud = obj.optBoolean("syncNotesToCloud", false),
            layoutMode = obj.optLong("layoutMode", 1L).toInt(),
            accounts = accounts,
            projectWorkspaces = projectWorkspaces,
            skillVault = skillVault,
            capabilityLedger = capabilityLedger,
            domSelectors = obj.getAsJsonObject("domSelectors")?.let { parseDomSelectors(it) } ?: DomSelectorConfig(),
            obsidianNodes = obsidianNodes,
            sharedCortex = SharedCortexState(globalDna = cortexObj?.optString("globalDna").orEmpty(), projectCapsules = capsules),
            promptTemplates = templates.ifEmpty { MuseCortexEngine.defaultPromptTemplates() },
            operatorNotes = notes
        )
    }

    private fun parseDomSelectors(o: JsonObject): DomSelectorConfig = DomSelectorConfig(
        version = o.optLong("version", 1L).toInt(),
        chatInput = o.optString("chatInput"),
        sendButton = o.optString("sendButton"),
        stopButton = o.optString("stopButton"),
        assistantBubble = o.optString("assistantBubble"),
        thinkingExclude = o.optString("thinkingExclude"),
        artifactPanel = o.optString("artifactPanel"),
        sentinelDialog = o.optString("sentinelDialog")
    )

    private fun JsonObject.optString(key: String): String {
        val el = get(key) ?: return ""
        return if (el.isJsonPrimitive) runCatching { el.asString }.getOrDefault("") else ""
    }

    private fun JsonObject.optBoolean(key: String, defaultVal: Boolean): Boolean {
        val el = get(key) ?: return defaultVal
        return if (el.isJsonPrimitive) runCatching { el.asBoolean }.getOrDefault(defaultVal) else defaultVal
    }

    private fun JsonObject.optLong(key: String, defaultVal: Long): Long {
        val el = get(key) ?: return defaultVal
        return if (el.isJsonPrimitive) runCatching { el.asLong }.getOrDefault(defaultVal) else defaultVal
    }

    private fun JsonObject.optStringList(key: String): List<String> =
        getAsJsonArray(key)?.mapNotNull { runCatching { it.asString }.getOrNull() } ?: emptyList()

    private fun JsonObject.optStringMap(key: String): Map<String, String> {
        val o = getAsJsonObject(key) ?: return emptyMap()
        return o.entrySet().associate { it.key to runCatching { it.value.asString }.getOrDefault("") }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length || a.isEmpty()) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    companion object {
        const val DEFAULT_CLOUD_URL = "https://musehub-studio.pages.dev"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_CLOUD_URL = "cloud_base_url"
        private const val KEY_CLOUD_COOKIE = "cloud_auth_cookie"
        private const val KEY_LOCAL_PIN_SALT = "local_pin_salt"
        private const val KEY_LOCAL_PIN_HASH = "local_pin_hash"
        private const val KEY_BRIEF_DRAFT_PREFIX = "brief_draft_"
        private const val KEY_READER_FONT_SCALE = "reader_font_scale"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
