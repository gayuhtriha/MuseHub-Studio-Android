package id.gayuh.musehub.studio.webview

import id.gayuh.musehub.studio.core.TurnLeaseToken
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

data class ScheduledTurnResult(
    val ok: Boolean,
    val text: String,
    val lockedThreadUrl: String = "",
    val spaceUrls: List<String> = emptyList(),
    val artifactBlocks: List<Pair<String, String>> = emptyList(),
    val sentinelDetected: Boolean = false,
    val quotaExhausted: Boolean = false,
    val threadNotFoundOrSwitched: Boolean = false
)

class ContainerTurnScheduler {

    private val mutexByContainer = ConcurrentHashMap<String, Mutex>()

    suspend fun <T> withContainerLease(
        lease: TurnLeaseToken,
        timeoutMs: Long = DEFAULT_TURN_TIMEOUT_MS,
        block: suspend (TurnLeaseToken) -> T
    ): T {
        val mutex = mutexByContainer.getOrPut(lease.containerId) { Mutex() }
        return mutex.withLock {
            withTimeout(timeoutMs) {
                block(lease)
            }
        }
    }

    companion object {
        const val DEFAULT_TURN_TIMEOUT_MS = 180_000L
    }
}
