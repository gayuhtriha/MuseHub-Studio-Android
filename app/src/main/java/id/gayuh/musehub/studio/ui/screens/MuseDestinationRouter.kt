package id.gayuh.musehub.studio.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import id.gayuh.musehub.studio.core.MainDestination
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.MuseRustRuntime
import id.gayuh.musehub.studio.core.MuseSkillEngine
import id.gayuh.musehub.studio.core.MuseVectorVaultEngine
import id.gayuh.musehub.studio.core.ObsidianMemoryNode
import id.gayuh.musehub.studio.core.ProjectRunner
import id.gayuh.musehub.studio.core.ProjectWorkspace
import id.gayuh.musehub.studio.core.SeatHealthInfo
import id.gayuh.musehub.studio.core.ThemePreference
import id.gayuh.musehub.studio.core.WebTabRuntimeState
import id.gayuh.musehub.studio.core.WorkspaceSnapshot
import id.gayuh.musehub.studio.data.MuseRepository
import id.gayuh.musehub.studio.webview.MuseWebProfilePool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MuseDestinationRouter(
    destination: MainDestination,
    onChangeDestination: (MainDestination) -> Unit,
    snapshot: WorkspaceSnapshot,
    onPersistSnapshot: (WorkspaceSnapshot) -> Unit,
    onReplaceLocalSnapshot: (WorkspaceSnapshot) -> Unit,
    activeProject: ProjectWorkspace?,
    onSelectProject: (String) -> Unit,
    activeAccount: MuseAccount?,
    tabStates: Map<String, WebTabRuntimeState>,
    unhealthySeats: List<SeatHealthInfo>,
    webPool: MuseWebProfilePool,
    projectRunner: ProjectRunner,
    rustRuntime: MuseRustRuntime,
    repository: MuseRepository,
    readerFontScale: Float,
    onChangeReaderFontScale: (Float) -> Unit,
    onExportMarkdown: (String, String) -> Unit,
    themePref: ThemePreference,
    onChangeTheme: (ThemePreference) -> Unit,
    cloudUrl: String,
    onChangeCloudUrl: (String) -> Unit,
    cloudConnected: Boolean,
    onChangeCloudConnected: (Boolean) -> Unit,
    cloudBusy: Boolean,
    onChangeCloudBusy: (Boolean) -> Unit,
    localPinEnabled: Boolean,
    onChangeLocalPinEnabled: (Boolean) -> Unit,
    pendingAttachmentLabels: List<String>,
    onRequestVoiceInput: () -> Unit,
    onRequestAttachFiles: () -> Unit,
    onClearAttachments: () -> Unit,
    onOpenIntipLayar: (String) -> Unit,
    onShowBanner: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    when (destination) {
        MainDestination.STUDIO -> StudioProjectScreen(
            projects = snapshot.projectWorkspaces,
            activeProject = activeProject,
            accounts = snapshot.accounts,
            tabStates = tabStates,
            unhealthySeats = unhealthySeats,
            isProjectRunning = { pid -> projectRunner.isProjectRunning(pid) },
            pendingAttachmentLabels = pendingAttachmentLabels,
            repository = repository,
            readerFontScale = readerFontScale,
            onChangeReaderFontScale = onChangeReaderFontScale,
            onExportMarkdown = onExportMarkdown,
            onSelectProject = onSelectProject,
            onCreateProject = { title ->
                val newProj = ProjectWorkspace(
                    id = "proj-${System.currentTimeMillis()}",
                    title = title,
                    orchestratorContainerId = snapshot.accounts.firstOrNull { it.isOrchestrator }?.containerId ?: ""
                )
                onPersistSnapshot(snapshot.copy(projectWorkspaces = listOf(newProj) + snapshot.projectWorkspaces))
                onSelectProject(newProj.id)
            },
            onSendBrief = { pid, brief ->
                projectRunner.sendUserBrief(pid, brief, pendingAttachmentLabels)
                onClearAttachments()
            },
            onStopProject = { pid -> projectRunner.stopProject(pid) },
            onOpenIntipLayar = onOpenIntipLayar,
            onRequestVoiceInput = onRequestVoiceInput,
            onRequestAttachFiles = onRequestAttachFiles,
            onClearAttachments = onClearAttachments,
            onFeedbackArtifact = { pid, art, positive ->
                val score = if (positive) 1 else -1
                val nextProjects = snapshot.projectWorkspaces.map { p ->
                    if (p.id != pid) p
                    else p.copy(projectArtifacts = p.projectArtifacts.map { if (it.id == art.id) it.copy(feedbackScore = score) else it })
                }
                val nextSkills = MuseSkillEngine.applyFeedbackToSkills(snapshot.skillVault, art.sourceContainerId, positive)
                onPersistSnapshot(snapshot.copy(projectWorkspaces = nextProjects, skillVault = nextSkills))
                onShowBanner(if (positive) "Feedback 👍 meningkatkan confidence skill." else "Feedback 👎 menurunkan skor skill terkait.")
            },
            onShowBanner = onShowBanner
        )

        MainDestination.ALUR -> AlurDelegationScreen(
            projects = snapshot.projectWorkspaces,
            activeProject = activeProject,
            rustRuntime = rustRuntime,
            unhealthySeats = unhealthySeats,
            onExportMarkdown = onExportMarkdown
        )

        MainDestination.OTAK_SKILL -> OtakAndSkillScreen(
            accounts = snapshot.accounts,
            activeAccount = activeAccount,
            globalDna = snapshot.sharedCortex.globalDna,
            nodes = snapshot.obsidianNodes,
            skills = snapshot.skillVault,
            capabilities = snapshot.capabilityLedger,
            onSaveGlobalDna = { dna ->
                onPersistSnapshot(snapshot.copy(sharedCortex = snapshot.sharedCortex.copy(globalDna = dna.trim())))
                onShowBanner("Global Memory disimpan.")
            },
            onCreateMemoryNode = { title, content, sc, tags, pin ->
                val ts = MuseCortexEngine.nowDateShortTimestamp()
                val srcCid = if (sc == "GLOBAL") "GLOBAL" else (activeAccount?.containerId ?: "CTR-01")
                val node = ObsidianMemoryNode(
                    id = "obs-${System.currentTimeMillis()}",
                    title = title,
                    content = MuseSkillEngine.redactSecrets(content),
                    scope = sc,
                    sourceContainerId = srcCid,
                    tags = tags,
                    wikiLinks = MuseVectorVaultEngine.extractWikiLinks(content),
                    pinned = pin,
                    updatedAt = ts
                )
                onPersistSnapshot(snapshot.copy(obsidianNodes = listOf(node) + snapshot.obsidianNodes))
                onShowBanner("Node [[${node.title}]] diindeks 128-dim.")
            },
            onTogglePinNode = { id ->
                onPersistSnapshot(snapshot.copy(obsidianNodes = snapshot.obsidianNodes.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }))
            },
            onDeleteNode = { id ->
                onPersistSnapshot(snapshot.copy(obsidianNodes = snapshot.obsidianNodes.filterNot { it.id == id }))
            },
            onInjectRagPacketToActiveBrowser = { query ->
                val target = activeAccount ?: snapshot.accounts.firstOrNull()
                if (target != null) {
                    val rag = MuseVectorVaultEngine.buildObsidianVectorRagPacket(query, target, snapshot.sharedCortex.globalDna, snapshot.obsidianNodes)
                    webPool.injectTextIntoChat(context, target.containerId, rag) { _, msg -> onShowBanner(msg) }
                    onOpenIntipLayar(target.containerId)
                }
            },
            onToggleArchiveSkill = { skillId ->
                val nextSkills = snapshot.skillVault.map { if (it.id == skillId) it.copy(archived = !it.archived) else it }
                onPersistSnapshot(snapshot.copy(skillVault = nextSkills))
            }
        )

        MainDestination.TIM_CLOUD -> TimAndCloudScreen(
            accounts = snapshot.accounts,
            cloudUrl = cloudUrl,
            cloudConnected = cloudConnected,
            cloudBusy = cloudBusy,
            themePref = themePref,
            localPinEnabled = localPinEnabled,
            onAddQuickAccount = { name, role ->
                val cid = MuseCortexEngine.nextContainerId(snapshot.accounts)
                val baseHandle = MuseCortexEngine.normalizeHandle(name)
                val uniqueHandle = if (snapshot.accounts.any { it.handle.equals(baseHandle, ignoreCase = true) }) {
                    "${baseHandle}_${cid.lowercase()}"
                } else baseHandle
                val acc = MuseAccount(
                    id = "acc-${System.currentTimeMillis()}",
                    containerId = cid,
                    name = name,
                    handle = uniqueHandle,
                    role = role,
                    isOrchestrator = snapshot.accounts.isEmpty() || role.equals("Orchestrator", ignoreCase = true)
                )
                val nextAccounts = if (acc.isOrchestrator) {
                    snapshot.accounts.map { it.copy(isOrchestrator = false) } + acc
                } else snapshot.accounts + acc
                webPool.updateAccountCapacity(nextAccounts.size)
                onPersistSnapshot(snapshot.copy(accounts = nextAccounts))
                onShowBanner("$cid ($name) ditambahkan.")
            },
            onSetOrchestrator = { cid ->
                val nextAccounts = snapshot.accounts.map { it.copy(isOrchestrator = it.containerId == cid) }
                val nextProjects = snapshot.projectWorkspaces.map { p ->
                    if (p.id == activeProject?.id) p.copy(orchestratorContainerId = cid) else p
                }
                onPersistSnapshot(snapshot.copy(accounts = nextAccounts, projectWorkspaces = nextProjects))
                onShowBanner("$cid dijadikan Lead Orchestrator.")
            },
            onOpenIntipLayar = onOpenIntipLayar,
            onDeleteAccount = { accId ->
                val target = snapshot.accounts.find { it.id == accId }
                if (target != null) webPool.removeAndDestroyContainer(target.containerId)
                val remaining = snapshot.accounts.filterNot { it.id == accId }
                onPersistSnapshot(snapshot.copy(accounts = remaining))
                onShowBanner("Kontainer dihapus.")
            },
            onChangeCloudUrl = { url -> onChangeCloudUrl(url); repository.saveCloudBaseUrl(url) },
            onVerifyCloudPin = { pin ->
                onChangeCloudBusy(true)
                scope.launch(Dispatchers.IO) {
                    val res = repository.authenticateCloudPinBlocking(cloudUrl, pin)
                    withContext(Dispatchers.Main) {
                        onChangeCloudBusy(false)
                        onChangeCloudConnected(res.ok)
                        onShowBanner(res.message)
                    }
                }
            },
            onPullCloud = {
                onChangeCloudBusy(true)
                scope.launch(Dispatchers.IO) {
                    val res = repository.pullFromCloudBlocking(snapshot)
                    withContext(Dispatchers.Main) {
                        onChangeCloudBusy(false)
                        if (res.ok && res.snapshot != null) {
                            webPool.updateDomSelectors(res.snapshot.domSelectors)
                            webPool.updateAccountCapacity(res.snapshot.accounts.size)
                            onReplaceLocalSnapshot(res.snapshot)
                        }
                        onShowBanner(res.message)
                    }
                }
            },
            onPushCloud = {
                onChangeCloudBusy(true)
                scope.launch(Dispatchers.IO) {
                    val res = repository.pushToCloudBlocking(snapshot)
                    withContext(Dispatchers.Main) {
                        onChangeCloudBusy(false)
                        onShowBanner(res.message)
                    }
                }
            },
            onChangeTheme = onChangeTheme,
            onToggleLocalPin = { newPin ->
                if (newPin == null) {
                    repository.removeLocalPin()
                    onChangeLocalPinEnabled(false)
                    onShowBanner("PIN lokal dihapus.")
                } else if (repository.setupOrUpdateLocalPin(newPin)) {
                    onChangeLocalPinEnabled(true)
                    onShowBanner("PIN lokal disimpan.")
                }
            }
        )
    }
}
