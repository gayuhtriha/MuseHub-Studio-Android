package id.gayuh.musehub.studio.webview

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import id.gayuh.musehub.studio.core.MuseRustRuntime
import org.json.JSONArray
import org.json.JSONObject
import uniffi.musehub_core.SqliteWorker
import uniffi.musehub_core.SwarmAction
import uniffi.musehub_core.SwarmEngine
import uniffi.musehub_core.htmlFragmentToMarkdown
import java.util.concurrent.ConcurrentHashMap

data class SelectorConfigDto(
    val promptInputSelectors: List<String>,
    val sendButtonSelectors: List<String>,
    val stopButtonSelectors: List<String>,
    val assistantBubbleSelectors: List<String>,
    val expandButtonTexts: List<String>
)

/**
 * Thin Kotlin Driver: 0 ms Z-Index Deck untuk CTR-01..CTR-05.
 * Mendukung persistent window attachment, PageVisibility anti-throttle, staggered pre-warming,
 * guard pengiriman (~2 detik), ekstraksi innerHTML->Markdown, dan seat health monitoring.
 */
class WebViewPoolManager(
    private val context: Context,
    private val deckContainer: FrameLayout
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pool = linkedMapOf<String, WebView>()
    private val inFlightCodes = ConcurrentHashMap.newKeySet<String>()
    private val lastDomGrowthMs = ConcurrentHashMap<String, Long>()
    private val lastDomDigest = ConcurrentHashMap<String, Int>()
    private var activeCode: String = "CTR-01"
    private var cachedSelectors: SelectorConfigDto? = null
    @Volatile
    private var isLowMemoryMode: Boolean = false

    fun loadSelectorsFromRust(sqliteWorker: SqliteWorker, swarmEngine: SwarmEngine): SelectorConfigDto {
        val cfg = runCatching { sqliteWorker.loadSelectorConfig() }
            .getOrElse { swarmEngine.getSelectorConfig() }
        swarmEngine.updateSelectorConfig(cfg)
        return MuseRustRuntime.toSelectorDto(cfg).also { cachedSelectors = it }
    }

    fun markInFlight(code: String, active: Boolean) {
        if (active) {
            inFlightCodes.add(code)
            lastDomGrowthMs[code] = System.currentTimeMillis()
            mainHandler.post {
                pool[code]?.let { wv ->
                    wv.onResume()
                    wv.resumeTimers()
                }
            }
        } else {
            inFlightCodes.remove(code)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureContainer(code: String, startUrl: String, onInitialLoaded: (() -> Unit)? = null): WebView {
        pool[code]?.let { return it }
        var loadedNotified = false
        val wv = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            visibility = if (code == activeCode) View.VISIBLE else View.INVISIBLE
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    view?.evaluateJavascript(VISIBILITY_SHIM_JS, null)
                    val lowerUrl = url.orEmpty().lowercase()
                    if (lowerUrl.contains("accounts.google.") || lowerUrl.contains("/login") || lowerUrl.contains("auth.meta.com")) {
                        MuseRustRuntime.activeInstance()?.reportSeatUnhealthy(code, "Redirect ke halaman login/auth")
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    view?.evaluateJavascript(VISIBILITY_SHIM_JS, null)
                    if (!loadedNotified) {
                        loadedNotified = true
                        onInitialLoaded?.invoke()
                    }
                }
            }
            loadUrl(startUrl)
        }
        pool[code] = wv
        deckContainer.addView(
            wv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        resizeAllToMatchParent()
        return wv
    }

    /** Pastikan container & seluruh WebView selalu MATCH_PARENT saat viewport IME/layar berubah. */
    fun resizeAllToMatchParent() {
        mainHandler.post {
            deckContainer.requestLayout()
            pool.values.forEach { wv ->
                val lp = wv.layoutParams
                if (lp == null || lp.width != FrameLayout.LayoutParams.MATCH_PARENT || lp.height != FrameLayout.LayoutParams.MATCH_PARENT) {
                    wv.layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                wv.requestLayout()
            }
        }
    }

    /**
     * Staggered Pre-Warming CTR-01..CTR-05 saat cold start (jeda 1.7 detik per seat).
     * Menunda pre-warming kontainer menganggur jika RAM perangkat rendah.
     */
    fun startStaggeredPreWarming(accounts: List<Pair<String, String>>) {
        val primary = accounts.firstOrNull() ?: return
        ensureContainer(primary.first, primary.second) {
            val remaining = accounts.drop(1)
            remaining.forEachIndexed { idx, (code, url) ->
                mainHandler.postDelayed({
                    if (!isLowMemoryMode) {
                        ensureContainer(code, url)
                    }
                }, (idx + 1) * 1700L)
            }
        }
    }

    /** Perpindahan 0 ms tanpa reload halaman dan tanpa onPause pada worker aktif. */
    fun switchTo(code: String) {
        activeCode = code
        mainHandler.post {
            pool.forEach { (id, view) ->
                val isTarget = (id == code)
                view.visibility = if (isTarget) View.VISIBLE else View.INVISIBLE
                if (isTarget) {
                    view.bringToFront()
                    view.onResume()
                    view.resumeTimers()
                }
            }
            resizeAllToMatchParent()
        }
    }

    /** Injeksi prompt Base64 aman dengan jitter dari Rust Core + Guard "Still sending" ~2 detik. */
    fun injectBase64Prompt(
        code: String,
        payloadBase64: String,
        jitterMs: Long,
        selectors: SelectorConfigDto
    ) {
        val wv = pool[code] ?: return
        markInFlight(code, true)
        val cfgJson = JSONObject().apply {
            put("inputs", JSONArray(selectors.promptInputSelectors))
            put("sends", JSONArray(selectors.sendButtonSelectors))
            put("stops", JSONArray(selectors.stopButtonSelectors))
        }.toString()

        val js = """
            (function(b64, cfg) {
              function findFirst(list) {
                for (var i = 0; i < list.length; i++) {
                  var el = document.querySelector(list[i]);
                  if (el) return el;
                }
                return null;
              }
              var bytes = Uint8Array.from(atob(b64), function(c) { return c.charCodeAt(0); });
              var text = new TextDecoder('utf-8').decode(bytes);
              var input = findFirst(cfg.inputs);
              if (!input) return 'NO_INPUT';
              input.focus();
              if ('value' in input) {
                input.value = text;
              } else {
                input.textContent = text;
              }
              input.dispatchEvent(new Event('input', { bubbles: true }));
              var btn = findFirst(cfg.sends);
              if (btn) btn.click();
              return 'OK';
            })(${JSONObject.quote(payloadBase64)}, $cfgJson);
        """.trimIndent()

        val guardJs = """
            (function(cfg) {
              function findFirst(list) {
                for (var i = 0; i < list.length; i++) {
                  var el = document.querySelector(list[i]);
                  if (el) return el;
                }
                return null;
              }
              var stopBtn = findFirst(cfg.stops);
              if (stopBtn) return 'GENERATING';
              var input = findFirst(cfg.inputs);
              var val = input ? (('value' in input ? input.value : input.textContent) || '').trim() : '';
              if (val.length > 0) {
                var btn = findFirst(cfg.sends);
                if (btn && !btn.disabled) { btn.click(); return 'RETRIED_SEND'; }
              }
              return 'IDLE_OK';
            })($cfgJson);
        """.trimIndent()

        val delay = jitterMs.coerceIn(0, 3000)
        mainHandler.postDelayed({
            wv.onResume()
            wv.resumeTimers()
            wv.evaluateJavascript(js, null)
            mainHandler.postDelayed({
                wv.evaluateJavascript(guardJs, null)
            }, 2000L)
        }, delay)
    }

    /** Klik tombol Stop untuk Emergency Stop berbasis epoch dari Rust. */
    fun pressStopButton(code: String, selectors: SelectorConfigDto) {
        val wv = pool[code] ?: return
        markInFlight(code, false)
        val stopArr = JSONArray(selectors.stopButtonSelectors).toString()
        val js = """
            (function(list) {
              for (var i = 0; i < list.length; i++) {
                var btn = document.querySelector(list[i]);
                if (btn) { btn.click(); return 'STOPPED'; }
              }
              return 'NOT_FOUND';
            })($stopArr);
        """.trimIndent()
        mainHandler.post { wv.evaluateJavascript(js, null) }
    }

    /** Hentikan paksa seluruh generasi muse.ai di semua WebView aktif. */
    fun abortAllGenerations(selectors: SelectorConfigDto) {
        val stopArr = JSONArray(selectors.stopButtonSelectors).toString()
        val js = """
            (function(list) {
              for (var i = 0; i < list.length; i++) {
                var btn = document.querySelector(list[i]);
                if (btn) btn.click();
              }
              var iconStop = document.querySelector('button svg rect, button[aria-label*="Stop"], button[aria-label*="Hentikan"]');
              if (iconStop && iconStop.closest('button')) iconStop.closest('button').click();
              return 'ABORTED';
            })($stopArr);
        """.trimIndent()
        mainHandler.post {
            pool.forEach { (code, wv) ->
                inFlightCodes.remove(code)
                wv.evaluateJavascript(js, null)
            }
        }
    }

    /**
     * Ekstraksi DOM aman via innerHTML (bebas bug cloneNode.innerText) -> Rust htmlFragmentToMarkdown.
     * Sekaligus memantau rate-limit & heartbeat growth > 75 detik saat in_flight.
     */
    fun extractLatestAssistantText(
        code: String,
        selectors: SelectorConfigDto,
        onResult: (String) -> Unit
    ) {
        val wv = pool[code] ?: return
        val bubbleArr = JSONArray(selectors.assistantBubbleSelectors).toString()
        val js = """
            (function(list) {
              for (var i = 0; i < list.length; i++) {
                var nodes = document.querySelectorAll(list[i]);
                if (nodes && nodes.length > 0) {
                  var clone = nodes[nodes.length - 1].cloneNode(true);
                  clone.querySelectorAll('script,style').forEach(function(n) { n.remove(); });
                  return clone.innerHTML || '';
                }
              }
              return '';
            })($bubbleArr);
        """.trimIndent()
        mainHandler.post {
            wv.evaluateJavascript(js) { raw ->
                val rawHtml = if (raw != null && raw.length >= 2 && raw.startsWith("\"")) {
                    JSONObject("{\"v\":$raw}").optString("v", "")
                } else {
                    ""
                }
                val md = htmlFragmentToMarkdown(rawHtml)
                checkSeatHealth(code, md)
                onResult(md)
            }
        }
    }

    private fun checkSeatHealth(code: String, content: String) {
        val lower = content.lowercase()
        if (lower.contains("rate limit") || lower.contains("too many requests") || lower.contains("quota exceeded")) {
            MuseRustRuntime.activeInstance()?.reportSeatUnhealthy(code, "Rate-limit muse.ai terdeteksi")
            return
        }
        val hash = content.hashCode()
        val now = System.currentTimeMillis()
        if (lastDomDigest[code] != hash) {
            lastDomDigest[code] = hash
            lastDomGrowthMs[code] = now
            MuseRustRuntime.activeInstance()?.markSeatHealthy(code)
        } else if (inFlightCodes.contains(code)) {
            val last = lastDomGrowthMs[code] ?: now
            if (now - last > 75_000L) {
                MuseRustRuntime.activeInstance()?.reportSeatUnhealthy(code, "Timeout heartbeat DOM > 75 detik")
            }
        }
    }

    /** Teruskan output DOM ke SwarmEngine.processTurnOutput() dan eksekusi seluruh SwarmAction. */
    fun handleDomOutput(
        swarmEngine: SwarmEngine,
        taskEpoch: ULong,
        code: String,
        batchId: String,
        rawHtmlOrText: String,
        onWakeOrchestrator: (String, String) -> Unit = { _, _ -> },
        onEscalate: (String, String) -> Unit = { _, _ -> }
    ): List<SwarmAction> {
        markInFlight(code, false)
        val markdown = htmlFragmentToMarkdown(rawHtmlOrText)
        checkSeatHealth(code, markdown)
        val actions = swarmEngine.processTurnOutput(
            taskEpoch = taskEpoch,
            source = MuseRustRuntime.toRustContainerId(code),
            batchId = batchId,
            rawMarkdown = markdown
        )
        val selectors = cachedSelectors ?: MuseRustRuntime.toSelectorDto(swarmEngine.getSelectorConfig())
        actions.forEach { action ->
            executeSwarmAction(action, selectors, onWakeOrchestrator, onEscalate)
        }
        return actions
    }

    fun executeSwarmAction(
        action: SwarmAction,
        selectors: SelectorConfigDto,
        onWakeOrchestrator: (String, String) -> Unit = { _, _ -> },
        onEscalate: (String, String) -> Unit = { _, _ -> }
    ) {
        when (action) {
            is SwarmAction.InjectBase64Prompt -> {
                val d = action.v1
                injectBase64Prompt(MuseRustRuntime.toCode(d.target), d.payloadBase64, d.jitterMs.toLong(), selectors)
            }
            is SwarmAction.PressStopButton -> pressStopButton(MuseRustRuntime.toCode(action.target), selectors)
            is SwarmAction.RequestProofRetry -> {
                injectBase64Prompt(MuseRustRuntime.toCode(action.target), action.promptBase64, 400L, selectors)
            }
            is SwarmAction.WakeOrchestrator -> onWakeOrchestrator(action.batchId, action.reportMarkdown)
            is SwarmAction.EscalateAllWorkersExhausted -> onEscalate(action.batchId, action.reason)
            SwarmAction.NoOp -> Unit
        }
    }

    fun onTrimMemory(level: Int, notifyRustMemoryPressure: (Boolean) -> Unit) {
        val isLow = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        isLowMemoryMode = isLow
        notifyRustMemoryPressure(isLow)
        if (isLow) {
            mainHandler.post {
                pool.forEach { (id, view) ->
                    // Jangan pernah onPause() pada kontainer yang berstatus in_flight di SwarmEngine
                    if (id != activeCode && !inFlightCodes.contains(id)) {
                        view.onPause()
                    }
                }
            }
        }
    }

    companion object {
        private const val VISIBILITY_SHIM_JS = """
            (function(){
              try {
                Object.defineProperty(document, 'visibilityState', { get: function(){ return 'visible'; }, configurable: true });
                Object.defineProperty(document, 'hidden', { get: function(){ return false; }, configurable: true });
              } catch(e) {}
            })();
        """
    }
}
