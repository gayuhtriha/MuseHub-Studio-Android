package id.gayuh.musehub.studio.webview

import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import id.gayuh.musehub.studio.core.MuseRustRuntime
import org.json.JSONArray
import org.json.JSONObject
import uniffi.musehub_core.SqliteWorker
import uniffi.musehub_core.SwarmAction
import uniffi.musehub_core.SwarmEngine
import uniffi.musehub_core.htmlFragmentToMarkdown

data class SelectorConfigDto(
    val promptInputSelectors: List<String>,
    val sendButtonSelectors: List<String>,
    val stopButtonSelectors: List<String>,
    val assistantBubbleSelectors: List<String>,
    val expandButtonTexts: List<String>
)

/**
 * Thin Kotlin Driver: 0 ms Z-Index Deck untuk CTR-01..CTR-05.
 * Seluruh selector dibaca dinamis dari Rust/SQLite dan seluruh perintah datang dari SwarmEngine.
 */
class WebViewPoolManager(
    private val context: Context,
    private val deckContainer: FrameLayout
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pool = linkedMapOf<String, WebView>()
    private var activeCode: String = "CTR-01"
    private var cachedSelectors: SelectorConfigDto? = null

    fun loadSelectorsFromRust(sqliteWorker: SqliteWorker, swarmEngine: SwarmEngine): SelectorConfigDto {
        val cfg = runCatching { sqliteWorker.loadSelectorConfig() }
            .getOrElse { swarmEngine.getSelectorConfig() }
        swarmEngine.updateSelectorConfig(cfg)
        return MuseRustRuntime.toSelectorDto(cfg).also { cachedSelectors = it }
    }

    fun ensureContainer(code: String, startUrl: String): WebView {
        pool[code]?.let { return it }
        val wv = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            visibility = if (code == activeCode) View.VISIBLE else View.INVISIBLE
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
        return wv
    }

    /** Perpindahan 0 ms tanpa reload halaman. */
    fun switchTo(code: String) {
        activeCode = code
        mainHandler.post {
            pool.forEach { (id, view) ->
                val isTarget = (id == code)
                view.visibility = if (isTarget) View.VISIBLE else View.INVISIBLE
                if (isTarget) {
                    view.bringToFront()
                    view.onResume()
                }
            }
        }
    }

    /** Injeksi prompt Base64 aman dengan jitter dari Rust Core. */
    fun injectBase64Prompt(
        code: String,
        payloadBase64: String,
        jitterMs: Long,
        selectors: SelectorConfigDto
    ) {
        val wv = pool[code] ?: return
        val cfgJson = JSONObject().apply {
            put("inputs", JSONArray(selectors.promptInputSelectors))
            put("sends", JSONArray(selectors.sendButtonSelectors))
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

        mainHandler.postDelayed({ wv.evaluateJavascript(js, null) }, jitterMs.coerceIn(0, 3000))
    }

    /** Klik tombol Stop untuk Emergency Stop berbasis epoch dari Rust. */
    fun pressStopButton(code: String, selectors: SelectorConfigDto) {
        val wv = pool[code] ?: return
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

    /** Ekstraksi DOM aman terhadap Trusted Types (tanpa menulis innerHTML mentah). */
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
                  return clone.innerText || clone.textContent || '';
                }
              }
              return '';
            })($bubbleArr);
        """.trimIndent()
        mainHandler.post {
            wv.evaluateJavascript(js) { raw ->
                val unquoted = if (raw != null && raw.length >= 2 && raw.startsWith("\"")) {
                    JSONObject("{\"v\":$raw}").optString("v", "")
                } else {
                    ""
                }
                onResult(unquoted)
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
        val markdown = htmlFragmentToMarkdown(rawHtmlOrText)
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
        notifyRustMemoryPressure(isLow)
        if (isLow) {
            mainHandler.post {
                pool.forEach { (id, view) ->
                    if (id != activeCode) view.onPause()
                }
            }
        }
    }
}
