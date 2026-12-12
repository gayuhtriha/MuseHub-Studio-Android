package id.gayuh.musehub.studio

import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import id.gayuh.musehub.studio.core.MainDestination
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.MuseRustRuntime
import id.gayuh.musehub.studio.core.OperatorNote
import id.gayuh.musehub.studio.core.ProjectRunner
import id.gayuh.musehub.studio.core.ThemePreference
import id.gayuh.musehub.studio.core.WebTabRuntimeState
import id.gayuh.musehub.studio.core.WorkspaceSnapshot
import id.gayuh.musehub.studio.data.MuseRepository
import id.gayuh.musehub.studio.ui.screens.AddAccountBottomSheet
import id.gayuh.musehub.studio.ui.screens.CommandPaletteSheet
import id.gayuh.musehub.studio.ui.screens.FloatingBottomNavBar
import id.gayuh.musehub.studio.ui.screens.IntipLayarModal
import id.gayuh.musehub.studio.ui.screens.MuseDestinationRouter
import id.gayuh.musehub.studio.ui.screens.MuseNavigationDrawerOverlay
import id.gayuh.musehub.studio.ui.screens.PinUnlockGateScreen
import id.gayuh.musehub.studio.ui.screens.QuickScratchpadSheet
import id.gayuh.musehub.studio.ui.screens.TopStudioFloatingHeader
import id.gayuh.musehub.studio.ui.theme.LocalMusePalette
import id.gayuh.musehub.studio.ui.theme.MuseHubTheme
import id.gayuh.musehub.studio.ui.theme.MuseType
import id.gayuh.musehub.studio.sync.MuseHubSyncRunner
import id.gayuh.musehub.studio.webview.MuseWebProfilePool
import id.gayuh.musehub.studio.webview.WebViewPoolManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingWebFileCallback: ValueCallback<Array<Uri>>? = null
    private var onChatAttachmentsPicked: ((List<String>) -> Unit)? = null
    private var onVoiceResult: ((String) -> Unit)? = null
    private var trimMemoryBridge: ((Int) -> Unit)? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val webCb = pendingWebFileCallback
        if (webCb != null) {
            pendingWebFileCallback = null
            webCb.onReceiveValue(uris.toTypedArray())
        } else {
            val labels = uris.mapNotNull { it.lastPathSegment?.substringAfterLast('/') ?: it.toString() }
            onChatAttachmentsPicked?.invoke(labels)
        }
    }

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) onVoiceResult?.invoke(spoken)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        trimMemoryBridge?.invoke(level)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = MuseRepository(applicationContext)
        val rustRuntime = MuseRustRuntime.init(applicationContext)

        setContent {
            var themePref by remember { mutableStateOf(repository.loadThemePreference()) }
            MuseHubTheme(themePreference = themePref) {
                MuseHubStudioRoot(
                    repository = repository,
                    rustRuntime = rustRuntime,
                    themePref = themePref,
                    onChangeTheme = { next ->
                        themePref = next
                        repository.saveThemePreference(next)
                    },
                    onRegisterTrimMemory = { handler -> trimMemoryBridge = handler },
                    onLaunchWebFilePicker = { callback ->
                        pendingWebFileCallback?.onReceiveValue(null)
                        pendingWebFileCallback = callback
                        runCatching { fileChooserLauncher.launch(arrayOf("*/*")); true }
                            .getOrElse { pendingWebFileCallback = null; false }
                    },
                    onLaunchChatFilePicker = { onPicked ->
                        pendingWebFileCallback = null
                        onChatAttachmentsPicked = onPicked
                        runCatching { fileChooserLauncher.launch(arrayOf("*/*")) }
                    },
                    onLaunchVoiceInput = { onText ->
                        onVoiceResult = onText
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan brief project...")
                        }
                        runCatching { voiceLauncher.launch(intent) }
                    }
                )
            }
        }
    }
}

@Composable
private fun MuseHubStudioRoot(
    repository: MuseRepository,
    rustRuntime: MuseRustRuntime,
    themePref: ThemePreference,
    onChangeTheme: (ThemePreference) -> Unit,
    onRegisterTrimMemory: ((Int) -> Unit) -> Unit,
    onLaunchWebFilePicker: (ValueCallback<Array<Uri>>) -> Boolean,
    onLaunchChatFilePicker: ((List<String>) -> Unit) -> Unit,
    onLaunchVoiceInput: ((String) -> Unit) -> Unit
) {
    val palette = LocalMusePalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf(repository.loadWorkspace()) }
    var destination by remember { mutableStateOf(MainDestination.STUDIO) }
    var activeProjectId by remember { mutableStateOf(snapshot.projectWorkspaces.firstOrNull()?.id.orEmpty()) }
    var activeAccountId by remember { mutableStateOf(snapshot.accounts.firstOrNull()?.id.orEmpty()) }
    var intipLayarContainerId by remember { mutableStateOf<String?>(null) }

    var localPinEnabled by remember { mutableStateOf(repository.isLocalPinEnabled()) }
    var unlocked by remember { mutableStateOf(!localPinEnabled) }
    var cloudUrl by remember { mutableStateOf(repository.loadCloudBaseUrl()) }
    var cloudConnected by remember { mutableStateOf(repository.loadCloudAuthCookie().isNotBlank()) }
    var cloudBusy by remember { mutableStateOf(false) }

    var drawerOpen by remember { mutableStateOf(false) }
    var commandPaletteOpen by remember { mutableStateOf(false) }
    var quickScratchpadOpen by remember { mutableStateOf(false) }
    var showAddAccountSheet by remember { mutableStateOf(false) }
    var confirmResetPending by remember { mutableStateOf(false) }
    var bannerMessage by remember { mutableStateOf<String?>(null) }
    val pendingAttachments = remember { mutableStateListOf<String>() }
    val tabStates = remember { mutableStateMapOf<String, WebTabRuntimeState>() }

    fun showBanner(msg: String) {
        bannerMessage = msg
        scope.launch { delay(3800); if (bannerMessage == msg) bannerMessage = null }
    }

    val syncRunner = remember(cloudUrl) {
        MuseHubSyncRunner(
            endpointUrl = "${cloudUrl.trimEnd('/')}/api/muse/workspace-sync",
            userId = snapshot.accounts.firstOrNull()?.id ?: "default",
            authTokenProvider = { repository.loadCloudAuthCookie() }
        )
    }

    fun persist(next: WorkspaceSnapshot) {
        snapshot = next
        repository.saveWorkspace(next)
        rustRuntime.syncSelectorConfigFromKotlin(next.domSelectors)
        rustRuntime.enqueueWorkspaceMutation("workspace", repository.exportWorkspaceJson(next))
        if (repository.loadCloudAuthCookie().isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                repository.pushToCloudBlocking(next)
                syncRunner.syncPendingOutbox(rustRuntime.sqliteWorker, rustRuntime.swarmEngine)
            }
        }
    }

    val webPool = remember {
        MuseWebProfilePool(
            onStateChanged = { st -> tabStates[st.containerId] = st },
            onRequestFileChooser = { cb -> onLaunchWebFilePicker(cb) },
            onExternalIntentUrl = { extUrl -> MuseWebProfilePool.openInSystemExternalBrowser(context, extUrl) }
        ).apply {
            val rustSelectors = MuseRustRuntime.toKotlinSelectorConfig(rustRuntime.currentSelectorConfig())
            updateDomSelectors(rustSelectors)
            updateAccountCapacity(snapshot.accounts.size)
        }
    }

    val poolManager = remember {
        WebViewPoolManager(context.applicationContext, FrameLayout(context.applicationContext)).apply {
            loadSelectorsFromRust(rustRuntime.sqliteWorker, rustRuntime.swarmEngine)
        }
    }

    LaunchedEffect(Unit) {
        rustRuntime.attachDrivers(webPool, poolManager)
        onRegisterTrimMemory { level ->
            val isLow = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
            rustRuntime.onTrimMemory(level, isLow)
        }
    }

    val projectRunner = remember {
        ProjectRunner(
            appContext = context.applicationContext,
            webPool = webPool,
            rustRuntime = rustRuntime,
            getSnapshot = { snapshot },
            updateSnapshot = { transform ->
                scope.launch(Dispatchers.Main) {
                    persist(transform(snapshot))
                }
            },
            onBanner = { msg -> scope.launch(Dispatchers.Main) { showBanner(msg) } }
        )
    }

    DisposableEffect(Unit) { onDispose { webPool.destroyAll() } }

    val activeProject = snapshot.projectWorkspaces.find { it.id == activeProjectId }
        ?: snapshot.projectWorkspaces.firstOrNull()
    val activeAccount = snapshot.accounts.find { it.id == activeAccountId }
        ?: snapshot.accounts.firstOrNull()

    BackHandler(enabled = intipLayarContainerId != null) { intipLayarContainerId = null }
    BackHandler(enabled = drawerOpen) { drawerOpen = false }

    if (!unlocked) {
        PinUnlockGateScreen(
            onVerifyPin = { entered ->
                if (repository.verifyLocalPin(entered)) { unlocked = true; true } else false
            }
        )
        return
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottomInset = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val isKeyboardVisible = imeBottomInset > (navBottomInset + 48.dp)

    Box(modifier = Modifier.fillMaxSize().background(palette.canvas)) {
        // 1dp transparent Keep-Alive Host so active worker WebViews stay attached without calling onPause()
        AndroidView(
            modifier = Modifier.size(1.dp).alpha(0f),
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(1, 1)
                }
            },
            update = { host ->
                webPool.attachActiveWorkersToHiddenHost(host, intipLayarContainerId)
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInset, bottom = if (isKeyboardVisible) imeBottomInset else 0.dp)
        ) {
            TopStudioFloatingHeader(
                destination = destination,
                isDark = palette.isDark,
                onOpenDrawer = { drawerOpen = true },
                onToggleLightDark = { onChangeTheme(if (palette.isDark) ThemePreference.LIGHT else ThemePreference.DARK) },
                onOpenSecuritySettings = { destination = MainDestination.TIM_CLOUD },
                onRequestAddAccount = { showAddAccountSheet = true }
            )

            if (bannerMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accentSoft)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(bannerMessage.orEmpty(), style = MuseType.Meta, color = palette.inkPrimary)
                }
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                MuseDestinationRouter(
                    destination = destination,
                    onChangeDestination = { destination = it },
                    snapshot = snapshot,
                    onPersistSnapshot = { persist(it) },
                    onReplaceLocalSnapshot = {
                        snapshot = it
                        repository.saveWorkspace(it)
                    },
                    activeProject = activeProject,
                    onSelectProject = { activeProjectId = it },
                    activeAccount = activeAccount,
                    tabStates = tabStates,
                    webPool = webPool,
                    projectRunner = projectRunner,
                    repository = repository,
                    themePref = themePref,
                    onChangeTheme = onChangeTheme,
                    cloudUrl = cloudUrl,
                    onChangeCloudUrl = { cloudUrl = it },
                    cloudConnected = cloudConnected,
                    onChangeCloudConnected = { cloudConnected = it },
                    cloudBusy = cloudBusy,
                    onChangeCloudBusy = { cloudBusy = it },
                    localPinEnabled = localPinEnabled,
                    onChangeLocalPinEnabled = { localPinEnabled = it },
                    pendingAttachmentLabels = pendingAttachments,
                    onRequestVoiceInput = {
                        onLaunchVoiceInput { spoken ->
                            activeProject?.let { proj -> projectRunner.sendUserBrief(proj.id, spoken, pendingAttachments.toList()) }
                            pendingAttachments.clear()
                        }
                    },
                    onRequestAttachFiles = {
                        onLaunchChatFilePicker { labels -> pendingAttachments.addAll(labels) }
                    },
                    onClearAttachments = { pendingAttachments.clear() },
                    onOpenIntipLayar = { cid -> intipLayarContainerId = cid },
                    onShowBanner = { showBanner(it) }
                )
            }
        }

        if (!isKeyboardVisible && intipLayarContainerId == null) {
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                FloatingBottomNavBar(
                    destination = destination,
                    bottomInset = navBottomInset,
                    onSelectDestination = { destination = it }
                )
            }
        }

        if (intipLayarContainerId != null) {
            Box(modifier = Modifier.fillMaxSize().padding(top = topInset, bottom = navBottomInset)) {
                IntipLayarModal(
                    accounts = snapshot.accounts,
                    selectedContainerId = intipLayarContainerId ?: "CTR-01",
                    tabStates = tabStates,
                    webPool = webPool,
                    onSelectContainer = { cid -> intipLayarContainerId = cid },
                    onClose = { intipLayarContainerId = null },
                    onShowBanner = { showBanner(it) }
                )
            }
        }

        if (drawerOpen) {
            MuseNavigationDrawerOverlay(
                snapshot = snapshot,
                activeDestination = destination,
                activeAccountId = activeAccount?.id.orEmpty(),
                isDark = palette.isDark,
                pinActive = localPinEnabled,
                confirmResetPending = confirmResetPending,
                onDismiss = { drawerOpen = false; confirmResetPending = false },
                onSelectDestination = { destination = it },
                onSelectAccountAndOpenBrowser = { id ->
                    activeAccountId = id
                    val cid = snapshot.accounts.find { it.id == id }?.containerId ?: "CTR-01"
                    intipLayarContainerId = cid
                },
                onOpenCommandPalette = { commandPaletteOpen = true },
                onOpenQuickScratchpad = { quickScratchpadOpen = true },
                onRequestAddAccount = { showAddAccountSheet = true },
                onSetTheme = onChangeTheme,
                onRequestWorkspaceReset = {
                    if (!confirmResetPending) confirmResetPending = true
                    else {
                        webPool.destroyAll()
                        persist(repository.migrateNonDestructive(WorkspaceSnapshot()))
                        confirmResetPending = false
                        drawerOpen = false
                        showBanner("Workspace direset bersih.")
                    }
                }
            )
        }

        if (commandPaletteOpen) {
            CommandPaletteSheet(
                snapshot = snapshot,
                onDismiss = { commandPaletteOpen = false },
                onJumpDestination = { destination = it },
                onJumpAccount = { id ->
                    activeAccountId = id
                    val cid = snapshot.accounts.find { it.id == id }?.containerId ?: "CTR-01"
                    intipLayarContainerId = cid
                }
            )
        }

        if (quickScratchpadOpen) {
            QuickScratchpadSheet(
                notes = snapshot.operatorNotes,
                onDismiss = { quickScratchpadOpen = false },
                onQuickSaveNote = { title, body ->
                    val ts = MuseCortexEngine.nowDateShortTimestamp()
                    val note = OperatorNote(
                        id = "note-${System.currentTimeMillis()}",
                        title = title,
                        content = body,
                        category = "cepat",
                        createdAt = ts,
                        updatedAt = ts
                    )
                    persist(snapshot.copy(operatorNotes = listOf(note) + snapshot.operatorNotes))
                    showBanner("Catatan cepat tersimpan.")
                },
                onOpenFullNotes = { destination = MainDestination.OTAK_SKILL }
            )
        }

        if (showAddAccountSheet) {
            val suggestedCid = MuseCortexEngine.nextContainerId(snapshot.accounts)
            AddAccountBottomSheet(
                suggestedContainerId = suggestedCid,
                onDismiss = { showAddAccountSheet = false },
                onConfirmAdd = { name, role, persona ->
                    val acc = MuseAccount(
                        id = "acc-${System.currentTimeMillis()}",
                        containerId = suggestedCid,
                        name = name,
                        handle = MuseCortexEngine.normalizeHandle(name),
                        role = role,
                        isOrchestrator = snapshot.accounts.isEmpty(),
                        systemPrompt = persona
                    )
                    val nextAccounts = snapshot.accounts + acc
                    webPool.updateAccountCapacity(nextAccounts.size)
                    persist(snapshot.copy(accounts = nextAccounts))
                    activeAccountId = acc.id
                    showAddAccountSheet = false
                    showBanner("$suggestedCid ($name) ditambahkan.")
                }
            )
        }
    }
}
