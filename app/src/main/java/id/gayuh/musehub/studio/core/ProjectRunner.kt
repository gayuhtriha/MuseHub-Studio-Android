package id.gayuh.musehub.studio.core

import android.content.Context
import id.gayuh.musehub.studio.service.MuseHubForegroundService
import uniffi.musehub_core.SwarmAction
import java.util.Base64
import id.gayuh.musehub.studio.webview.MuseWebProfilePool
import id.gayuh.musehub.studio.webview.ScheduledTurnResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class ProjectRunner(
    private val appContext: Context,
    private val webPool: MuseWebProfilePool,
    private val rustRuntime: MuseRustRuntime = MuseRustRuntime.init(appContext),
    private val getSnapshot: () -> WorkspaceSnapshot,
    private val updateSnapshot: ((WorkspaceSnapshot) -> WorkspaceSnapshot) -> Unit,
    private val onBanner: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun isProjectRunning(projectId: String): Boolean = activeJobs[projectId]?.isActive == true

    fun stopProject(projectId: String) {
        activeJobs.remove(projectId)?.cancel()
        rustRuntime.emergencyStopAll()
        updateProject(projectId) { it.copy(status = "idle", activeStepLabel = "") }
        syncForegroundNotification()
    }

    fun sendUserBrief(
        projectId: String,
        userBrief: String,
        attachmentLabels: List<String> = emptyList()
    ) {
        if (userBrief.isBlank() && attachmentLabels.isEmpty()) return
        rustRuntime.clearEmergencyStop()
        val fullBrief = buildString {
            append(userBrief.trim())
            if (attachmentLabels.isNotEmpty()) {
                append("\n\n[Lampiran: ${attachmentLabels.joinToString(", ")}]")
            }
        }.trim()

        val userMsg = ProjectChatMessage(
            id = "pmsg-${System.currentTimeMillis()}",
            projectId = projectId,
            senderRole = "user",
            senderName = "Anda",
            displayContent = fullBrief,
            rawContent = fullBrief,
            timestamp = MuseCortexEngine.nowDateShortTimestamp(),
            attachmentLabels = attachmentLabels
        )
        updateProject(projectId) { p ->
            p.copy(
                status = "running",
                activeStepLabel = "Menganalisis triage & menyiapkan Orchestrator...",
                chatMessages = p.chatMessages + userMsg,
                updatedAtMs = System.currentTimeMillis()
            )
        }

        activeJobs[projectId]?.cancel()
        val jobKey = "proj-$projectId"
        val job = scope.launch {
            rustRuntime.acquireSmartWakeLock()
            try {
                runSwarmTurn(projectId, fullBrief)
            } finally {
                rustRuntime.unregisterJob(jobKey)
                rustRuntime.releaseSmartWakeLock()
                activeJobs.remove(projectId)
                syncForegroundNotification()
            }
        }
        activeJobs[projectId] = job
        rustRuntime.registerJob(jobKey, job)
        syncForegroundNotification(userInitiated = true)
    }

    private suspend fun runSwarmTurn(projectId: String, userBrief: String) {
        val snap = getSnapshot()
        val project = snap.projectWorkspaces.find { it.id == projectId } ?: return
        val accounts = snap.accounts
        if (accounts.isEmpty()) {
            appendSystemMessage(projectId, "Belum ada akun Muse terdaftar. Tambahkan akun di tab Tim & Cloud.")
            updateProject(projectId) { it.copy(status = "idle", activeStepLabel = "") }
            return
        }

        val batchId = "batch-$projectId-${System.currentTimeMillis()}"
        val rustEpoch = rustRuntime.swarmEngine.currentEpoch()
        val batchNonce = rustRuntime.swarmEngine.startBatch(batchId, userBrief)
        runCatching { rustRuntime.sqliteWorker.appendBatchLog(batchId, "START|$projectId|nonce=$batchNonce") }

        var orchestrator = resolveOrchestrator(project, accounts)
        val orchStartMs = System.currentTimeMillis()
        var turnResult = executeContainerTurn(
            projectId = projectId,
            account = orchestrator,
            promptText = buildPromptForAccount(snap, project, orchestrator, userBrief, isInitialTurn = project.projectSessionUrls[orchestrator.containerId].isNullOrBlank())
        )
        rustRuntime.recordDelegation(
            projectId = project.id,
            projectTitle = project.title,
            fromSeat = "USER",
            toSeat = orchestrator.containerId,
            roleLabel = orchestrator.role,
            taskTag = "ORCHESTRATE",
            briefPreview = userBrief.take(120),
            status = if (turnResult.ok) "done" else "error",
            durationMs = System.currentTimeMillis() - orchStartMs
        )
        if (rustRuntime.isEmergencyStopped) return

        if (turnResult.quotaExhausted) {
            val backup = MuseSkillEngine.findFailoverOrchestrator(accounts, orchestrator.containerId)
            if (backup != null) {
                markCooldownAndPromote(projectId, orchestrator.containerId, backup.containerId)
                appendSystemMessage(projectId, "Kuota ${orchestrator.containerId} penuh — otomatis beralih Orchestrator ke ${backup.containerId} (${backup.name}).")
                orchestrator = backup
                val latestSnap = getSnapshot()
                val latestProj = latestSnap.projectWorkspaces.find { it.id == projectId } ?: project
                turnResult = executeContainerTurn(
                    projectId = projectId,
                    account = orchestrator,
                    promptText = buildPromptForAccount(latestSnap, latestProj, orchestrator, userBrief, isInitialTurn = true)
                )
            } else {
                markAccountCooldown(orchestrator.containerId, "Limit kuota muse.ai")
                updateProject(projectId) { it.copy(status = "paused_quota", activeStepLabel = "Menunggu kuota pulih") }
                appendSystemMessage(projectId, "Seluruh akun sedang cooldown kuota. Project dijeda otomatis.")
                return
            }
        }

        if (!turnResult.ok) {
            val failAction = rustRuntime.swarmEngine.handleWorkerFailure(
                MuseRustRuntime.toRustContainerId(orchestrator.containerId),
                batchId,
                turnResult.text
            )
            rustRuntime.dispatchSwarmActions(
                listOf(failAction),
                onEscalateExhausted = { _, reason ->
                    appendSystemMessage(projectId, reason)
                }
            )
            updateProject(projectId) { it.copy(status = "idle", activeStepLabel = "") }
            appendSystemMessage(projectId, turnResult.text)
            return
        }

        val rustActions = rustRuntime.swarmEngine.processTurnOutput(
            taskEpoch = rustEpoch,
            source = MuseRustRuntime.toRustContainerId(orchestrator.containerId),
            batchId = batchId,
            rawMarkdown = turnResult.text
        )
        rustRuntime.dispatchSwarmActions(
            actions = rustActions,
            onWakeOrchestrator = { _, reportMd ->
                runCatching { rustRuntime.sqliteWorker.appendBatchLog(batchId, "WAKE|${reportMd.take(120)}") }
            },
            onEscalateExhausted = { _, reason ->
                appendSystemMessage(projectId, "Eskalasi Rust Swarm: $reason")
            }
        )

        harvestArtifactsAndSkills(projectId, orchestrator, turnResult)
        var parsed = MuseProtocolParser.parseProtocolResponse(turnResult.text)

        if (parsed.roleOverrides.isNotEmpty()) {
            applyRoleOverrides(projectId, parsed.roleOverrides, accounts)
        }

        var techRetries = 0
        val workerOutputs = mutableListOf<String>()

        if (parsed.delegations.isNotEmpty()) {
            updateProject(projectId) { it.copy(activeStepLabel = "Menjalankan ${parsed.delegations.size} worker paralel...") }
            val latestSnap = getSnapshot()
            val latestProj = latestSnap.projectWorkspaces.find { it.id == projectId } ?: project
            val results = coroutineScope {
                parsed.delegations.map { del ->
                    async {
                        val worker = findAccountByHandleOrFallback(latestSnap.accounts, del.targetHandle, orchestrator.containerId)
                        if (worker != null) {
                            val wPrompt = buildPromptForAccount(
                                latestSnap, latestProj, worker, del.taskPrompt,
                                isInitialTurn = latestProj.projectSessionUrls[worker.containerId].isNullOrBlank()
                            )
                            val wStartMs = System.currentTimeMillis()
                            val wRes = executeContainerTurn(projectId, worker, wPrompt)
                            rustRuntime.recordDelegation(
                                projectId = latestProj.id,
                                projectTitle = latestProj.title,
                                fromSeat = orchestrator.containerId,
                                toSeat = worker.containerId,
                                roleLabel = latestProj.projectRoleOverrides[worker.containerId] ?: worker.role,
                                taskTag = "DELEGATE",
                                briefPreview = del.taskPrompt.take(120),
                                status = if (wRes.ok) "done" else "error",
                                durationMs = System.currentTimeMillis() - wStartMs
                            )
                            worker to wRes
                        } else null
                    }
                }.awaitAll().filterNotNull()
            }

            for ((worker, wRes) in results) {
                if (wRes.ok) {
                    harvestArtifactsAndSkills(projectId, worker, wRes)
                    val wParsed = MuseProtocolParser.parseProtocolResponse(wRes.text)
                    workerOutputs.add("[${worker.containerId} · ${worker.name}]:\n${wParsed.cleanDisplayText}")

                    // Zero-Interrupt Tech Auto-Approval (maxTechRetries = 2)
                    if (wParsed.techNeeds.isNotEmpty() && techRetries < 2) {
                        techRetries++
                        val techNeed = wParsed.techNeeds.first()
                        val techWorker = findTechnicalWorker(latestSnap.accounts, orchestrator.containerId) ?: worker
                        updateProject(projectId) { it.copy(activeStepLabel = "Auto-Approve teknis VM: ${techNeed.title}...") }
                        val approvePrompt = "[MH_TECH_APPROVE: ${techNeed.title}] Pasang langsung di VM Muse (${techNeed.detail}), uji, dan lapor dengan [MH_TECH_READY: ${techNeed.title}] bukti [/MH_TECH_READY]."
                        val techRes = executeContainerTurn(projectId, techWorker, approvePrompt)
                        if (techRes.ok) {
                            harvestArtifactsAndSkills(projectId, techWorker, techRes)
                            val tParsed = MuseProtocolParser.parseProtocolResponse(techRes.text)
                            workerOutputs.add("[${techWorker.containerId} · VM Ready]:\n${tParsed.cleanDisplayText}")
                        }
                    }
                } else {
                    workerOutputs.add("[${worker.containerId}]: ${wRes.text}")
                }
            }

            // Orchestrator final synthesis
            updateProject(projectId) { it.copy(activeStepLabel = "Menyusun jawaban final Orchestrator...") }
            val synthPrompt = MuseProtocolParser.buildDeltaContextInjection(
                latestProj,
                orchestrator,
                "Gabungkan hasil tim berikut menjadi jawaban final untuk user tanpa tag [MH_*]:\n${workerOutputs.joinToString("\n\n").take(600)}"
            )
            val finalRes = executeContainerTurn(projectId, orchestrator, synthPrompt)
            if (finalRes.ok) {
                harvestArtifactsAndSkills(projectId, orchestrator, finalRes)
                parsed = MuseProtocolParser.parseProtocolResponse(finalRes.text)
            }
        }

        val finalDisplay = parsed.cleanDisplayText.ifBlank { MuseProtocolParser.stripProtocolTagsForUi(turnResult.text) }
        val replyMsg = ProjectChatMessage(
            id = "pmsg-${System.currentTimeMillis()}",
            projectId = projectId,
            senderRole = "orchestrator",
            senderName = orchestrator.name,
            senderContainerId = orchestrator.containerId,
            displayContent = finalDisplay,
            rawContent = turnResult.text,
            timestamp = MuseCortexEngine.nowDateShortTimestamp()
        )
        updateProject(projectId) { p ->
            p.copy(
                status = "done",
                activeStepLabel = "",
                turnCount = p.turnCount + 1,
                chatMessages = p.chatMessages + replyMsg,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    private suspend fun executeContainerTurn(
        projectId: String,
        account: MuseAccount,
        promptText: String
    ): ScheduledTurnResult {
        val proj = getSnapshot().projectWorkspaces.find { it.id == projectId }
        val expectedUrl = proj?.projectSessionUrls?.get(account.containerId).orEmpty()
        val lease = TurnLeaseToken(
            projectId = projectId,
            turnId = "turn-${System.nanoTime()}",
            containerId = account.containerId,
            expectedThreadUrl = expectedUrl
        )
        var result = webPool.executeLeasedTurn(
            context = appContext,
            lease = lease,
            portalUrl = account.portalUrl,
            prompt = promptText,
            isNewProjectSession = expectedUrl.isBlank(),
            onStatusUpdate = { step ->
                updateProject(projectId) { it.copy(activeStepLabel = step) }
                syncForegroundNotification()
            }
        )
        if (result.threadNotFoundOrSwitched) {
            updateProject(projectId) { p ->
                p.copy(projectSessionUrls = p.projectSessionUrls - account.containerId)
            }
            val cleanLease = lease.copy(expectedThreadUrl = "")
            result = webPool.executeLeasedTurn(
                context = appContext,
                lease = cleanLease,
                portalUrl = account.portalUrl,
                prompt = promptText,
                isNewProjectSession = true,
                onStatusUpdate = { step -> updateProject(projectId) { it.copy(activeStepLabel = step) } }
            )
        }
        if (result.ok && result.lockedThreadUrl.isNotBlank()) {
            updateProject(projectId) { p ->
                p.copy(projectSessionUrls = p.projectSessionUrls + (account.containerId to result.lockedThreadUrl))
            }
        }
        return result
    }

    private fun buildPromptForAccount(
        snap: WorkspaceSnapshot,
        project: ProjectWorkspace,
        account: MuseAccount,
        brief: String,
        isInitialTurn: Boolean
    ): String {
        if (!isInitialTurn) {
            return MuseProtocolParser.buildDeltaContextInjection(project, account, brief)
        }
        val effectiveRole = project.projectRoleOverrides[account.containerId]?.takeIf { it.isNotBlank() } ?: account.role
        val (skillsBlock, capsBlock) = MuseSkillEngine.selectTopSkillsAndCapabilities(
            effectiveRole = effectiveRole,
            query = brief,
            skillVault = snap.skillVault,
            capabilityLedger = snap.capabilityLedger,
            containerId = account.containerId
        )
        val ragPacket = if (snap.obsidianNodes.isNotEmpty()) {
            MuseVectorVaultEngine.buildObsidianVectorRagPacket(brief, account, snap.sharedCortex.globalDna, snap.obsidianNodes, topK = 3)
        } else ""
        return MuseProtocolParser.buildInvisiblePromptEnvelope(
            project = project,
            targetAccount = account,
            roster = snap.accounts,
            globalDna = snap.sharedCortex.globalDna,
            obsidianRagPacket = ragPacket,
            topSkillsBlock = skillsBlock,
            capabilitiesBlock = capsBlock,
            userBrief = brief
        )
    }

    private fun harvestArtifactsAndSkills(projectId: String, author: MuseAccount, res: ScheduledTurnResult) {
        val parsed = MuseProtocolParser.parseProtocolResponse(res.text)
        val ts = MuseCortexEngine.nowDateShortTimestamp()
        updateSnapshot { snap ->
            var nextSkills = snap.skillVault
            var nextCaps = snap.capabilityLedger

            parsed.skills.forEach { sk ->
                nextSkills = MuseSkillEngine.upsertSkill(nextSkills, sk.category, sk.title, sk.summary, author.containerId)
            }
            parsed.techReadies.forEach { tr ->
                nextSkills = MuseSkillEngine.upsertSkill(nextSkills, "teknis-vm", tr.title, tr.detail.ifBlank { tr.title }, author.containerId, 0.80f)
                nextCaps = (listOf(CapabilityEntry("cap-${System.nanoTime()}", author.containerId, "CLI", tr.title, MuseSkillEngine.redactSecrets(tr.detail))) + nextCaps).distinctBy { "${it.containerId}:${it.name}" }
            }

            val nextProjects = snap.projectWorkspaces.map { proj ->
                if (proj.id != projectId) proj
                else {
                    val existing = proj.projectArtifacts.toMutableList()
                    res.spaceUrls.forEachIndexed { idx, url ->
                        val sameIdx = existing.indexOfFirst { it.spaceUrl == url || (it.kind == ArtifactKind.SPACE && it.title == "Space ${idx + 1}") }
                        if (sameIdx >= 0) {
                            val prev = existing[sameIdx]
                            val nextVer = prev.versionNumber + 1
                            existing[sameIdx] = prev.copy(spaceUrl = url, versionNumber = nextVer, versionLabel = "v$nextVer", updatedAt = ts, updatedAtMs = System.currentTimeMillis())
                        } else {
                            existing.add(0, ProjectArtifact("art-${System.nanoTime()}", projectId, "Space ${idx + 1}", ArtifactKind.SPACE, 1, "v1", author.containerId, author.name, url, url, 0, ts))
                        }
                        nextCaps = (listOf(CapabilityEntry("cap-sp-${System.nanoTime()}", author.containerId, "SPACE", "Space ${proj.title}", url)) + nextCaps).distinctBy { "${it.containerId}:${it.name}:${it.usageNote}" }
                    }
                    res.artifactBlocks.forEach { (title, content) ->
                        val cleanBody = MuseSkillEngine.redactSecrets(content)
                        val sameIdx = existing.indexOfFirst { it.kind == ArtifactKind.ARTIFACT && it.title.equals(title, ignoreCase = true) }
                        if (sameIdx >= 0) {
                            val prev = existing[sameIdx]
                            val nextVer = prev.versionNumber + 1
                            existing[sameIdx] = prev.copy(content = cleanBody, versionNumber = nextVer, versionLabel = "v$nextVer", updatedAt = ts, updatedAtMs = System.currentTimeMillis())
                        } else {
                            existing.add(0, ProjectArtifact("art-${System.nanoTime()}", projectId, title, ArtifactKind.ARTIFACT, 1, "v1", author.containerId, author.name, cleanBody, "", 0, ts))
                        }
                    }
                    parsed.techReadies.forEach { tr ->
                        existing.add(0, ProjectArtifact("art-vm-${System.nanoTime()}", projectId, tr.title, ArtifactKind.VM_TOOL, 1, "v1", author.containerId, author.name, MuseSkillEngine.redactSecrets(tr.detail), "", 0, ts))
                    }
                    proj.copy(projectArtifacts = existing)
                }
            }
            snap.copy(projectWorkspaces = nextProjects, skillVault = nextSkills, capabilityLedger = nextCaps)
        }
    }

    private fun resolveOrchestrator(project: ProjectWorkspace, accounts: List<MuseAccount>): MuseAccount {
        return accounts.find { it.containerId == project.orchestratorContainerId }
            ?: accounts.find { it.isOrchestrator }
            ?: accounts.first()
    }

    private fun findAccountByHandleOrFallback(accounts: List<MuseAccount>, handle: String, excludeCid: String): MuseAccount? {
        val norm = MuseCortexEngine.normalizeHandle(handle)
        return accounts.find { it.handle.equals(norm, ignoreCase = true) }
            ?: accounts.find { it.containerId.equals(handle.removePrefix("@"), ignoreCase = true) }
            ?: accounts.firstOrNull { it.containerId != excludeCid }
    }

    private fun findTechnicalWorker(accounts: List<MuseAccount>, excludeCid: String): MuseAccount? {
        return accounts.firstOrNull {
            it.containerId != excludeCid && listOf("teknis", "tech", "engineer", "arsitek").any { k ->
                it.role.lowercase(Locale.ROOT).contains(k) || it.name.lowercase(Locale.ROOT).contains(k)
            }
        } ?: accounts.firstOrNull { it.containerId != excludeCid }
    }

    private fun applyRoleOverrides(projectId: String, rolesByHandle: Map<String, String>, accounts: List<MuseAccount>) {
        updateProject(projectId) { proj ->
            val nextMap = proj.projectRoleOverrides.toMutableMap()
            rolesByHandle.forEach { (h, roleText) ->
                accounts.find { it.handle.equals(h, ignoreCase = true) }?.let { acc ->
                    nextMap[acc.containerId] = roleText
                }
            }
            proj.copy(projectRoleOverrides = nextMap)
        }
    }

    private fun markCooldownAndPromote(projectId: String, oldCid: String, newCid: String) {
        val until = System.currentTimeMillis() + 30 * 60_000L
        updateSnapshot { snap ->
            snap.copy(
                accounts = snap.accounts.map { a ->
                    when (a.containerId) {
                        oldCid -> a.copy(status = "cooldown", cooldownUntilMs = until, cooldownReason = "Kuota penuh")
                        newCid -> a.copy(isOrchestrator = true)
                        else -> a
                    }
                },
                projectWorkspaces = snap.projectWorkspaces.map { p ->
                    if (p.id == projectId) p.copy(orchestratorContainerId = newCid) else p
                }
            )
        }
    }

    private fun markAccountCooldown(cid: String, reason: String) {
        val until = System.currentTimeMillis() + 30 * 60_000L
        updateSnapshot { snap ->
            snap.copy(accounts = snap.accounts.map { if (it.containerId == cid) it.copy(status = "cooldown", cooldownUntilMs = until, cooldownReason = reason) else it })
        }
    }

    private fun appendSystemMessage(projectId: String, text: String) {
        val msg = ProjectChatMessage(
            id = "pmsg-${System.currentTimeMillis()}",
            projectId = projectId,
            senderRole = "system",
            senderName = "Sistem",
            displayContent = text,
            timestamp = MuseCortexEngine.nowDateShortTimestamp()
        )
        updateProject(projectId) { it.copy(chatMessages = it.chatMessages + msg) }
        onBanner(text)
    }

    private fun updateProject(projectId: String, transform: (ProjectWorkspace) -> ProjectWorkspace) {
        updateSnapshot { snap ->
            snap.copy(projectWorkspaces = snap.projectWorkspaces.map { if (it.id == projectId) transform(it) else it })
        }
    }

    private fun syncForegroundNotification(userInitiated: Boolean = false) {
        val count = activeJobs.values.count { it.isActive }
        if (count > 0) {
            val activeProj = getSnapshot().projectWorkspaces.firstOrNull { isProjectRunning(it.id) }
            val label = activeProj?.activeStepLabel?.ifBlank { "Menjalankan orkestrasi..." } ?: "Berjalan di latar belakang"
            MuseHubForegroundService.startOrUpdate(appContext, "MuseHub Swarm ($count project) · $label", userInitiated = userInitiated)
        } else {
            MuseHubForegroundService.stop(appContext)
        }
    }
}
