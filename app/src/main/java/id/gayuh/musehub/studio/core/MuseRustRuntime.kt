package id.gayuh.musehub.studio.core

import android.content.Context
import android.os.PowerManager
import id.gayuh.musehub.studio.webview.MuseWebProfilePool
import id.gayuh.musehub.studio.webview.SelectorConfigDto
import id.gayuh.musehub.studio.webview.WebViewPoolManager
import kotlinx.coroutines.Job
import uniffi.musehub_core.ProjectDelegationGraph
import uniffi.musehub_core.ProjectSummary
import uniffi.musehub_core.SqliteWorker
import uniffi.musehub_core.SwarmAction
import uniffi.musehub_core.SwarmEngine
import uniffi.musehub_shared.ContainerId
import uniffi.musehub_shared.DomSelectorConfig as RustDomSelectorConfig
import uniffi.musehub_shared.SyncMutation
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPOutputStream

data class SeatHealthInfo(
    val seatId: String,
    val healthy: Boolean = true,
    val reason: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Single Source of Truth bridge untuk Rust Core (SwarmEngine + SqliteWorker) <-> Thin Kotlin Shell.
 */
class MuseRustRuntime private constructor(appContext: Context) {

    private val ctx = appContext.applicationContext
    val swarmEngine: SwarmEngine = SwarmEngine()
    val sqliteWorker: SqliteWorker = SqliteWorker.open(
        File(ctx.filesDir, "musehub_rust_core.db").absolutePath
    )

    private val clientSeq = AtomicLong(System.currentTimeMillis())
    private val activeTaskCounter = AtomicInteger(0)
    private val trackedJobs = ConcurrentHashMap<String, Job>()
    private val seatHealthMap = ConcurrentHashMap<String, SeatHealthInfo>()

    @Volatile
    var isEmergencyStopped: Boolean = false
        private set

    @Volatile
    var isLowMemory: Boolean = false
        private set

    private var wakeLock: PowerManager.WakeLock? = null
    private var webPoolRef: WeakReference<MuseWebProfilePool>? = null
    private var poolManagerRef: WeakReference<WebViewPoolManager>? = null
    private var onSeatUnhealthyListener: ((String, String) -> Unit)? = null

    init {
        runCatching {
            val savedCfg = sqliteWorker.loadSelectorConfig()
            swarmEngine.updateSelectorConfig(savedCfg)
        }
    }

    fun attachDrivers(webPool: MuseWebProfilePool, poolManager: WebViewPoolManager? = null) {
        webPoolRef = WeakReference(webPool)
        if (poolManager != null) {
            poolManagerRef = WeakReference(poolManager)
        }
    }

    fun setSeatUnhealthyListener(listener: (String, String) -> Unit) {
        onSeatUnhealthyListener = listener
    }

    fun registerJob(key: String, job: Job) {
        isEmergencyStopped = false
        trackedJobs[key] = job
    }

    fun unregisterJob(key: String) {
        trackedJobs.remove(key)
    }

    fun clearEmergencyStop() {
        isEmergencyStopped = false
    }

    @Synchronized
    fun acquireSmartWakeLock() {
        val count = activeTaskCounter.incrementAndGet()
        if (count == 1) {
            runCatching {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
                if (wakeLock == null) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MuseHub::SwarmLock").apply {
                        setReferenceCounted(false)
                    }
                }
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire(15 * 60 * 1000L) // Timeout pengaman 15 menit
                }
            }
        }
    }

    @Synchronized
    fun releaseSmartWakeLock(force: Boolean = false) {
        val remaining = if (force) {
            activeTaskCounter.set(0)
            0
        } else {
            activeTaskCounter.decrementAndGet().coerceAtLeast(0)
        }
        if (remaining == 0) {
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock?.release()
            }
        }
    }

    fun reportSeatUnhealthy(seatId: String, reason: String) {
        seatHealthMap[seatId] = SeatHealthInfo(seatId, healthy = false, reason = reason)
        onSeatUnhealthyListener?.invoke(seatId, reason)
    }

    fun markSeatHealthy(seatId: String) {
        seatHealthMap[seatId] = SeatHealthInfo(seatId, healthy = true, reason = "")
    }

    fun getUnhealthySeats(): List<SeatHealthInfo> = seatHealthMap.values.filter { !it.healthy }

    fun currentSelectorConfig(): RustDomSelectorConfig = swarmEngine.getSelectorConfig()

    fun currentSelectorDto(): SelectorConfigDto = toSelectorDto(currentSelectorConfig())

    fun syncSelectorConfigFromKotlin(cfg: DomSelectorConfig) {
        val rustCfg = toRustSelectorConfig(cfg)
        swarmEngine.updateSelectorConfig(rustCfg)
        runCatching { sqliteWorker.saveSelectorConfig(rustCfg) }
    }

    fun onTrimMemory(level: Int, isLow: Boolean) {
        isLowMemory = isLow
        swarmEngine.onMemoryPressure(isLow)
        webPoolRef?.get()?.onTrimMemory(level)
        poolManagerRef?.get()?.onTrimMemory(level) { _ -> }
    }

    fun recordDelegation(
        projectId: String,
        projectTitle: String,
        fromSeat: String,
        toSeat: String,
        roleLabel: String,
        taskTag: String,
        briefPreview: String,
        status: String,
        durationMs: Long
    ) {
        runCatching {
            sqliteWorker.recordDelegationEvent(
                projectId = projectId,
                projectTitle = projectTitle,
                fromSeat = fromSeat,
                toSeat = toSeat,
                roleLabel = roleLabel,
                taskTag = taskTag,
                briefPreview = briefPreview,
                status = status,
                durationMs = durationMs.coerceAtLeast(0L).toULong()
            )
        }
    }

    fun listProjects(): List<ProjectSummary> =
        runCatching { sqliteWorker.listProjects() }.getOrDefault(emptyList())

    fun getProjectDelegationGraph(projectId: String): ProjectDelegationGraph? =
        runCatching { sqliteWorker.getProjectDelegationGraph(projectId) }.getOrNull()

    fun enqueueWorkspaceMutation(entityKey: String, payloadJson: String) {
        runCatching {
            val baos = ByteArrayOutputStream()
            GZIPOutputStream(baos).use { gz -> gz.write(payloadJson.toByteArray(Charsets.UTF_8)) }
            val gzBytes = baos.toByteArray()
            val b64 = Base64.getEncoder().encodeToString(gzBytes)
            val sha = MessageDigest.getInstance("SHA-256")
                .digest(payloadJson.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            val seq = clientSeq.incrementAndGet()
            sqliteWorker.enqueueMutation(
                SyncMutation(
                    opId = "op-$entityKey-$seq",
                    entityKey = entityKey,
                    clientSeq = seq.toULong(),
                    payloadGzipB64 = b64,
                    isTombstone = false,
                    sha256Hex = sha
                )
            )
        }
    }

    fun emergencyStopAll(): List<SwarmAction> {
        isEmergencyStopped = true
        trackedJobs.values.forEach { runCatching { it.cancel() } }
        trackedJobs.clear()

        val actions = swarmEngine.emergencyStop()
        val selectors = currentSelectorDto()
        val wp = webPoolRef?.get()
        val pm = poolManagerRef?.get()

        actions.forEach { action ->
            if (action is SwarmAction.PressStopButton) {
                val code = toCode(action.target)
                wp?.pressStopButton(code)
                pm?.pressStopButton(code, selectors)
            }
        }
        pm?.abortAllGenerations(selectors)
        wp?.abortAllGenerations()
        listOf("CTR-01", "CTR-02", "CTR-03", "CTR-04", "CTR-05").forEach { code ->
            wp?.pressStopButton(code)
        }
        releaseSmartWakeLock(force = true)
        return actions
    }

    fun dispatchSwarmActions(
        actions: List<SwarmAction>,
        onInjectPrompt: (code: String, payloadBase64: String, jitterMs: Long) -> Unit = { code, b64, jitter ->
            val sel = currentSelectorDto()
            poolManagerRef?.get()?.injectBase64Prompt(code, b64, jitter, sel)
            webPoolRef?.get()?.injectBase64Prompt(code, b64, jitter)
        },
        onPressStop: (code: String) -> Unit = { code ->
            val sel = currentSelectorDto()
            poolManagerRef?.get()?.pressStopButton(code, sel)
            webPoolRef?.get()?.pressStopButton(code)
        },
        onRequestProofRetry: (code: String, promptBase64: String) -> Unit = { code, b64 ->
            val sel = currentSelectorDto()
            poolManagerRef?.get()?.injectBase64Prompt(code, b64, 400L, sel)
            webPoolRef?.get()?.injectBase64Prompt(code, b64, 400L)
        },
        onWakeOrchestrator: (batchId: String, reportMarkdown: String) -> Unit = { _, _ -> },
        onEscalateExhausted: (batchId: String, reason: String) -> Unit = { _, _ -> }
    ) {
        actions.forEach { action ->
            when (action) {
                is SwarmAction.InjectBase64Prompt -> {
                    val d = action.v1
                    onInjectPrompt(toCode(d.target), d.payloadBase64, d.jitterMs.toLong())
                }
                is SwarmAction.PressStopButton -> onPressStop(toCode(action.target))
                is SwarmAction.RequestProofRetry -> onRequestProofRetry(toCode(action.target), action.promptBase64)
                is SwarmAction.WakeOrchestrator -> onWakeOrchestrator(action.batchId, action.reportMarkdown)
                is SwarmAction.EscalateAllWorkersExhausted -> onEscalateExhausted(action.batchId, action.reason)
                SwarmAction.NoOp -> Unit
            }
        }
    }

    companion object {
        @Volatile
        private var instance: MuseRustRuntime? = null

        fun init(context: Context): MuseRustRuntime {
            return instance ?: synchronized(this) {
                instance ?: MuseRustRuntime(context.applicationContext).also { instance = it }
            }
        }

        fun activeInstance(): MuseRustRuntime? = instance

        fun toRustContainerId(code: String): ContainerId = when (code.trim().uppercase()) {
            "CTR-01" -> ContainerId.CTR01
            "CTR-02" -> ContainerId.CTR02
            "CTR-03" -> ContainerId.CTR03
            "CTR-04" -> ContainerId.CTR04
            "CTR-05" -> ContainerId.CTR05
            else -> ContainerId.UNKNOWN
        }

        fun toCode(id: ContainerId): String = when (id) {
            ContainerId.CTR01 -> "CTR-01"
            ContainerId.CTR02 -> "CTR-02"
            ContainerId.CTR03 -> "CTR-03"
            ContainerId.CTR04 -> "CTR-04"
            ContainerId.CTR05 -> "CTR-05"
            ContainerId.UNKNOWN -> "CTR-01"
        }

        private fun splitCsv(raw: String, fallback: List<String>): List<String> =
            raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { fallback }

        fun toRustSelectorConfig(cfg: DomSelectorConfig): RustDomSelectorConfig {
            val defaults = RustDomSelectorConfig(
                schemaVersion = 1u,
                promptInputSelectors = listOf("textarea[placeholder*='Message']", "div[contenteditable='true'][role='textbox']", "textarea"),
                sendButtonSelectors = listOf("button[aria-label*='Send']", "button[type='submit']"),
                stopButtonSelectors = listOf("button[aria-label*='Stop']", "button[data-testid*='stop']"),
                assistantBubbleSelectors = listOf("[data-role='assistant']", ".prose"),
                expandButtonTexts = listOf("Show more", "Expand")
            )
            return RustDomSelectorConfig(
                schemaVersion = cfg.version.toUInt(),
                promptInputSelectors = splitCsv(cfg.chatInput, defaults.promptInputSelectors),
                sendButtonSelectors = splitCsv(cfg.sendButton, defaults.sendButtonSelectors),
                stopButtonSelectors = splitCsv(cfg.stopButton, defaults.stopButtonSelectors),
                assistantBubbleSelectors = splitCsv(cfg.assistantBubble, defaults.assistantBubbleSelectors),
                expandButtonTexts = defaults.expandButtonTexts
            )
        }

        fun toKotlinSelectorConfig(cfg: RustDomSelectorConfig): DomSelectorConfig = DomSelectorConfig(
            version = cfg.schemaVersion.toInt(),
            chatInput = cfg.promptInputSelectors.joinToString(", "),
            sendButton = cfg.sendButtonSelectors.joinToString(", "),
            stopButton = cfg.stopButtonSelectors.joinToString(", "),
            assistantBubble = cfg.assistantBubbleSelectors.joinToString(", ")
        )

        fun toSelectorDto(cfg: RustDomSelectorConfig): SelectorConfigDto = SelectorConfigDto(
            promptInputSelectors = cfg.promptInputSelectors,
            sendButtonSelectors = cfg.sendButtonSelectors,
            stopButtonSelectors = cfg.stopButtonSelectors,
            assistantBubbleSelectors = cfg.assistantBubbleSelectors,
            expandButtonTexts = cfg.expandButtonTexts
        )
    }
}
