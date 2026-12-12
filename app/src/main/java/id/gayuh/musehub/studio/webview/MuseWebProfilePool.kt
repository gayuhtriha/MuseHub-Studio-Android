package id.gayuh.musehub.studio.webview

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import id.gayuh.musehub.studio.core.DomSelectorConfig
import id.gayuh.musehub.studio.core.MuseAccount
import id.gayuh.musehub.studio.core.MuseCortexEngine
import id.gayuh.musehub.studio.core.MuseRustRuntime
import id.gayuh.musehub.studio.core.TurnLeaseToken
import id.gayuh.musehub.studio.core.WebTabRuntimeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import uniffi.musehub_core.htmlFragmentToMarkdown
import kotlin.coroutines.resume

class MuseWebProfilePool(
    private val onStateChanged: (WebTabRuntimeState) -> Unit,
    private val onRequestFileChooser: (ValueCallback<Array<Uri>>) -> Boolean,
    private val onExternalIntentUrl: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pool = LinkedHashMap<String, WebView>(8, 0.75f, true)
    private val states = HashMap<String, WebTabRuntimeState>()
    private val activeWorkerIds = HashSet<String>()
    private val initialLoadedCallbacks = HashMap<String, (() -> Unit)>()
    private var maxLiveWebViews: Int = 6
    private var domSelectors: DomSelectorConfig = DomSelectorConfig()
    @Volatile
    private var preWarmStarted: Boolean = false
    val turnScheduler = ContainerTurnScheduler()

    fun updateAccountCapacity(totalAccounts: Int) {
        maxLiveWebViews = if (totalAccounts <= 6) 6 else 6
    }

    fun updateDomSelectors(cfg: DomSelectorConfig) {
        domSelectors = cfg
    }

    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            val victimId = pool.keys.firstOrNull { it !in activeWorkerIds }
            if (victimId != null) removeAndDestroyContainer(victimId)
        }
    }

    fun isMultiProfileSupported(): Boolean = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }.getOrDefault(false)

    fun getTabState(containerId: String, fallbackUrl: String = "https://muse.ai/"): WebTabRuntimeState {
        return states[containerId] ?: WebTabRuntimeState(containerId = containerId, currentUrl = fallbackUrl)
    }

    /**
     * Pasang seluruh WebView ke persistent host saat Intip Layar tertutup agar tetap ter-attach ke Window,
     * tidak masuk mode idle/throttle, dan tetap mempertahankan ukuran MATCH_PARENT.
     */
    fun attachActiveWorkersToHiddenHost(hiddenHost: ViewGroup, visibleContainerId: String?) {
        pool.forEach { (cid, wv) ->
            if (cid != visibleContainerId) {
                if (wv.parent !== hiddenHost) {
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    hiddenHost.addView(
                        wv,
                        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    )
                }
                wv.visibility = View.VISIBLE
                wv.requestLayout()
            }
        }
        hiddenHost.requestLayout()
    }

    fun resizeAllToMatchParent() {
        mainHandler.post {
            pool.values.forEach { wv ->
                val lp = wv.layoutParams
                if (lp == null || lp.width != ViewGroup.LayoutParams.MATCH_PARENT || lp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                    wv.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                wv.requestLayout()
            }
        }
    }

    /**
     * Staggered Pre-Warming CTR-01..CTR-05 saat cold start (jeda 1.7 detik per kontainer).
     * Menunda pre-warming kontainer menganggur jika RAM perangkat rendah.
     */
    fun startStaggeredPreWarming(context: Context, accounts: List<MuseAccount>) {
        if (preWarmStarted || accounts.isEmpty()) return
        preWarmStarted = true
        val ordered = accounts.sortedBy { it.containerId }
        val primary = ordered.first()
        mainHandler.post {
            val triggerRemaining = {
                ordered.drop(1).forEachIndexed { idx, acc ->
                    mainHandler.postDelayed({
                        val lowMem = MuseRustRuntime.activeInstance()?.isLowMemory == true
                        if (!lowMem && !pool.containsKey(acc.containerId)) {
                            obtainWebView(context, acc.containerId, acc.portalUrl, detachFromParent = false)
                        }
                    }, (idx + 1) * 1700L)
                }
            }
            if (pool.containsKey(primary.containerId) && states[primary.containerId]?.isLoading == false) {
                triggerRemaining()
            } else {
                initialLoadedCallbacks[primary.containerId] = triggerRemaining
                obtainWebView(context, primary.containerId, primary.portalUrl, detachFromParent = false)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
    fun obtainWebView(
        context: Context,
        containerId: String,
        initialUrl: String,
        detachFromParent: Boolean = true
    ): WebView {
        val existing = pool[containerId]
        if (existing != null) {
            if (detachFromParent) (existing.parent as? ViewGroup)?.removeView(existing)
            existing.onResume()
            existing.resumeTimers()
            return existing
        }
        evictOldestIfNeeded(protectedId = containerId)

        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            isLongClickable = true
            setOnLongClickListener(null)
        }
        val profileName = MuseCortexEngine.toWebViewProfileName(containerId)
        var activeCookieManager: CookieManager = CookieManager.getInstance()
        if (isMultiProfileSupported()) {
            runCatching {
                val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
                WebViewCompat.setProfile(webView, profileName)
                activeCookieManager = profile.cookieManager
            }
        }
        runCatching {
            activeCookieManager.setAcceptCookie(true)
            activeCookieManager.setAcceptThirdPartyCookies(webView, true)
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            loadsImagesAutomatically = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = MuseCortexEngine.cleanChromeMobileUserAgent(userAgentString)
        }

        val startUrl = MuseCortexEngine.resolveOmniboxUrl(initialUrl)
        updateState(containerId) { it.copy(currentUrl = startUrl, isLoading = true, progress = 12) }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url ?: return false
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (scheme == "https" || scheme == "http") return false
                if (scheme == "mailto" || scheme == "tel" || scheme == "intent") {
                    onExternalIntentUrl(uri.toString())
                    return true
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                view.evaluateJavascript(MuseDomScripts.VISIBILITY_SHIM_JS, null)
                val lowerUrl = url.orEmpty().lowercase()
                if (lowerUrl.contains("accounts.google.") || lowerUrl.contains("/login") || lowerUrl.contains("auth.meta.com")) {
                    MuseRustRuntime.activeInstance()?.reportSeatUnhealthy(containerId, "Redirect ke halaman login/auth")
                }
                updateState(containerId) {
                    it.copy(
                        currentUrl = url ?: it.currentUrl,
                        isLoading = true,
                        progress = 18,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward()
                    )
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                view.evaluateJavascript(MuseDomScripts.VISIBILITY_SHIM_JS, null)
                runCatching { activeCookieManager.flush() }
                val lowerUrl = url.orEmpty().lowercase()
                if (!lowerUrl.contains("accounts.google.") && !lowerUrl.contains("/login") && !lowerUrl.contains("auth.meta.com")) {
                    MuseRustRuntime.activeInstance()?.markSeatHealthy(containerId)
                }
                updateState(containerId) {
                    it.copy(
                        currentUrl = url ?: view.url ?: it.currentUrl,
                        pageTitle = view.title?.takeIf { t -> t.isNotBlank() } ?: it.pageTitle,
                        isLoading = false,
                        progress = 100,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward()
                    )
                }
                initialLoadedCallbacks.remove(containerId)?.invoke()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                updateState(containerId) {
                    it.copy(
                        currentUrl = url ?: view.url ?: it.currentUrl,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward()
                    )
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                updateState(containerId) {
                    it.copy(
                        progress = newProgress.coerceIn(5, 100),
                        isLoading = newProgress < 100,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward()
                    )
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) updateState(containerId) { it.copy(pageTitle = title) }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean = filePathCallback != null && onRequestFileChooser(filePathCallback)

            @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val popup = WebView(view.context)
                if (isMultiProfileSupported()) runCatching { WebViewCompat.setProfile(popup, profileName) }
                popup.settings.javaScriptEnabled = true
                popup.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(subView: WebView, request: WebResourceRequest): Boolean {
                        request.url?.let { targetUri ->
                            val s = targetUri.scheme?.lowercase().orEmpty()
                            if (s == "https" || s == "http") view.loadUrl(targetUri.toString())
                            else onExternalIntentUrl(targetUri.toString())
                        }
                        subView.destroy()
                        return true
                    }
                }
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }
        }

        webView.setDownloadListener { url, _, _, _, _ -> if (!url.isNullOrBlank()) onExternalIntentUrl(url) }
        pool[containerId] = webView
        webView.loadUrl(startUrl)
        return webView
    }

    fun navigate(containerId: String, rawInputUrl: String) {
        val resolved = MuseCortexEngine.resolveOmniboxUrl(rawInputUrl)
        updateState(containerId) { it.copy(currentUrl = resolved) }
        pool[containerId]?.loadUrl(resolved)
    }

    fun reload(containerId: String) = pool[containerId]?.reload()

    fun goBack(containerId: String): Boolean {
        val wv = pool[containerId] ?: return false
        return if (wv.canGoBack()) { wv.goBack(); true } else false
    }

    fun triggerSentinelQuickApprove(containerId: String, onDone: (Boolean) -> Unit) {
        val wv = pool[containerId] ?: return onDone(false)
        wv.evaluateJavascript(MuseDomScripts.CLICK_SENTINEL_APPROVE_JS) { raw ->
            val res = decodeJsString(raw)
            val approved = res == "APPROVED"
            if (approved) updateState(containerId) { it.copy(sentinelDetected = false, sentinelLabel = "") }
            onDone(approved)
        }
    }

    suspend fun executeLeasedTurn(
        context: Context,
        lease: TurnLeaseToken,
        portalUrl: String,
        prompt: String,
        isNewProjectSession: Boolean,
        onStatusUpdate: (String) -> Unit
    ): ScheduledTurnResult = turnScheduler.withContainerLease(lease) {
        withContext(Dispatchers.Main) {
            activeWorkerIds.add(lease.containerId)
            try {
                val targetUrl = lease.expectedThreadUrl.ifBlank { portalUrl }
                val wv = obtainWebView(context, lease.containerId, targetUrl, detachFromParent = false)
                wv.onResume()
                wv.resumeTimers()
                wv.evaluateJavascript(MuseDomScripts.VISIBILITY_SHIM_JS, null)

                if (lease.expectedThreadUrl.isNotBlank() && wv.url != lease.expectedThreadUrl) {
                    wv.loadUrl(lease.expectedThreadUrl)
                    delay(1200)
                } else if (isNewProjectSession) {
                    val newChatClicked = evalJsSuspend(wv, MuseDomScripts.CLICK_NEW_CHAT_JS)
                    if (newChatClicked == "CLICKED") delay(900)
                    else if (!wv.url.orEmpty().trimEnd('/').equals(portalUrl.trimEnd('/'), ignoreCase = true)) {
                        wv.loadUrl(portalUrl)
                        delay(1200)
                    }
                }

                var loadWait = 0
                while (states[lease.containerId]?.isLoading == true && loadWait < 10) {
                    onStatusUpdate("Memuat kontainer ${lease.containerId}...")
                    delay(800)
                    loadWait++
                }

                val preCheck = parseScraperJson(evalJsSuspend(wv, MuseDomScripts.buildDualZoneScraperJs(domSelectors)))
                if (preCheck.threadNotFoundOr404 && lease.expectedThreadUrl.isNotBlank()) {
                    wv.loadUrl(portalUrl)
                    delay(1400)
                    return@withContext ScheduledTurnResult(
                        ok = false,
                        text = "Thread /c/... tidak ditemukan (kemungkinan akun login berubah), membuka New Chat bersih.",
                        threadNotFoundOrSwitched = true
                    )
                }

                val baselineText = preCheck.cleanText
                evalJsSuspend(wv, MuseDomScripts.HOOK_PUSH_STATE_JS)
                onStatusUpdate("Mengirim instruksi ke ${lease.containerId}...")

                val escapedPrompt = JSONObject.quote(prompt)
                val injectRes = evalJsSuspend(wv, MuseDomScripts.buildInjectScript(escapedPrompt, autoSubmit = true, domSelectors))
                if (injectRes != "SUBMITTED" && injectRes != "OK") {
                    val sentinelNow = preCheck.sentinelLabel.isNotBlank()
                    updateState(lease.containerId) {
                        it.copy(sentinelDetected = sentinelNow, sentinelLabel = preCheck.sentinelLabel)
                    }
                    return@withContext ScheduledTurnResult(
                        ok = false,
                        text = "Input chat ${lease.containerId} belum siap (periksa login atau dialog Sentinel di Intip Layar).",
                        sentinelDetected = sentinelNow
                    )
                }

                if (injectRes == "OK") {
                    delay(500)
                    evalJsSuspend(wv, MuseDomScripts.buildClickSendFallbackJs(domSelectors))
                }

                // Guard Pengiriman: cek ~2 detik setelah kirim apakah masih tertahan di input
                delay(2000)
                evalJsSuspend(wv, MuseDomScripts.buildSendGuardJs(domSelectors))

                var lastCandidate = ""
                var stableStartMs = 0L
                var lastGrowthMs = System.currentTimeMillis()
                val promptPrefix = prompt.take(40).trim()
                val deadlineMs = System.currentTimeMillis() + 170_000L

                while (System.currentTimeMillis() < deadlineMs) {
                    if (MuseRustRuntime.activeInstance()?.isEmergencyStopped == true) {
                        evalJsSuspend(wv, MuseDomScripts.buildAbortStopJs(domSelectors))
                        return@withContext ScheduledTurnResult(false, "Dihentikan lewat Emergency Stop.")
                    }
                    delay(850)
                    wv.evaluateJavascript(MuseDomScripts.VISIBILITY_SHIM_JS, null)
                    val probe = parseScraperJson(evalJsSuspend(wv, MuseDomScripts.buildDualZoneScraperJs(domSelectors)))
                    if (probe.sentinelLabel.isNotBlank()) {
                        updateState(lease.containerId) { it.copy(sentinelDetected = true, sentinelLabel = probe.sentinelLabel) }
                        onStatusUpdate("Sentinel terdeteksi di ${lease.containerId} — ketuk Intip Layar")
                    } else if (states[lease.containerId]?.sentinelDetected == true) {
                        updateState(lease.containerId) { it.copy(sentinelDetected = false, sentinelLabel = "") }
                    }

                    if (probe.quotaExhausted) {
                        MuseRustRuntime.activeInstance()?.reportSeatUnhealthy(lease.containerId, "Rate-limit / kuota muse.ai")
                        return@withContext ScheduledTurnResult(
                            ok = false,
                            text = "Kuota/cooldown terdeteksi pada ${lease.containerId}.",
                            quotaExhausted = true
                        )
                    }

                    val candidate = probe.cleanText
                    val isNewReply = candidate.length >= 16 &&
                        candidate != baselineText &&
                        (promptPrefix.isEmpty() || !candidate.startsWith(promptPrefix))

                    if (isNewReply) {
                        if (candidate.length > lastCandidate.length) {
                            lastGrowthMs = System.currentTimeMillis()
                            MuseRustRuntime.activeInstance()?.markSeatHealthy(lease.containerId)
                        }
                        if (candidate == lastCandidate && !probe.isBusy) {
                            if (stableStartMs == 0L) stableStartMs = System.currentTimeMillis()
                            if (System.currentTimeMillis() - stableStartMs >= 2500L) {
                                val capturedUrl = probe.pushedUrl.ifBlank { wv.url.orEmpty() }
                                val lockedUrl = if (capturedUrl.contains("/c/")) capturedUrl else lease.expectedThreadUrl
                                return@withContext ScheduledTurnResult(
                                    ok = true,
                                    text = candidate,
                                    lockedThreadUrl = lockedUrl,
                                    spaceUrls = probe.spaceUrls,
                                    artifactBlocks = probe.artifactBlocks
                                )
                            }
                        } else {
                            lastCandidate = candidate
                            stableStartMs = if (!probe.isBusy) System.currentTimeMillis() else 0L
                        }
                    } else if (System.currentTimeMillis() - lastGrowthMs > 75_000L) {
                        MuseRustRuntime.activeInstance()?.reportSeatUnhealthy(lease.containerId, "Timeout heartbeat DOM > 75 detik")
                        return@withContext ScheduledTurnResult(
                            ok = false,
                            text = "Seat ${lease.containerId} tidak merespons > 75 detik (perlu perhatian atau reroute)."
                        )
                    }
                    onStatusUpdate(
                        if (probe.isBusy) "${lease.containerId} sedang bekerja di VM..."
                        else "Menstabilkan output ${lease.containerId}..."
                    )
                }

                if (lastCandidate.isNotBlank()) {
                    val capturedUrl = wv.url.orEmpty()
                    ScheduledTurnResult(
                        ok = true,
                        text = lastCandidate,
                        lockedThreadUrl = if (capturedUrl.contains("/c/")) capturedUrl else lease.expectedThreadUrl
                    )
                } else {
                    ScheduledTurnResult(false, "Timeout 180 detik menunggu respons ${lease.containerId}.")
                }
            } finally {
                activeWorkerIds.remove(lease.containerId)
            }
        }
    }

    fun injectTextIntoChat(context: Context, containerId: String, text: String, onResult: (Boolean, String) -> Unit) {
        copyToClipboard(context, "MuseHub ($containerId)", text)
        val wv = pool[containerId] ?: return onResult(false, "Paket disalin ke clipboard — buka Intip Layar $containerId.")
        val js = MuseDomScripts.buildInjectScript(JSONObject.quote(text), autoSubmit = false, domSelectors)
        wv.evaluateJavascript(js) { rawEval ->
            val clean = decodeJsString(rawEval)
            if (clean == "OK" || clean == "SUBMITTED") onResult(true, "Konteks terisi ke chat $containerId.")
            else onResult(false, "Disalin ke clipboard — ketuk Tempel di $containerId.")
        }
    }

    fun pullLatestOutputFromChat(containerId: String, onResult: (Boolean, String) -> Unit) {
        val wv = pool[containerId] ?: return onResult(false, "Tab $containerId belum dimuat.")
        wv.evaluateJavascript(MuseDomScripts.buildDualZoneScraperJs(domSelectors)) { rawEval ->
            val probe = parseScraperJson(decodeJsString(rawEval))
            if (probe.cleanText.length >= 12) onResult(true, probe.cleanText)
            else onResult(false, "Belum ada teks respons yang terdeteksi di $containerId.")
        }
    }

    @SuppressLint("RequiresFeature")
    fun clearContainerProfileData(containerId: String, onDone: (String) -> Unit) {
        val profileName = MuseCortexEngine.toWebViewProfileName(containerId)
        val wv = pool[containerId]
        wv?.clearCache(true); wv?.clearHistory()
        if (isMultiProfileSupported()) {
            runCatching {
                val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
                profile.webStorage.deleteAllData()
                profile.cookieManager.removeAllCookies {
                    profile.cookieManager.flush()
                    wv?.loadUrl("https://muse.ai/")
                    onDone("Sesi $containerId dibersihkan.")
                }
                return
            }
        }
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            wv?.loadUrl("https://muse.ai/")
            onDone("Sesi cookie direset.")
        }
    }

    fun removeAndDestroyContainer(containerId: String) {
        val wv = pool.remove(containerId) ?: return
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
    }

    fun destroyAll() = pool.keys.toList().forEach { removeAndDestroyContainer(it) }

    fun pressStopButton(containerId: String) {
        val wv = pool[containerId] ?: return
        val js = MuseDomScripts.buildAbortStopJs(domSelectors)
        wv.post { wv.evaluateJavascript(js, null) }
    }

    fun abortAllGenerations() {
        val js = MuseDomScripts.buildAbortStopJs(domSelectors)
        mainHandler.post {
            pool.values.forEach { wv -> wv.evaluateJavascript(js, null) }
        }
    }

    fun injectBase64Prompt(containerId: String, payloadBase64: String, jitterMs: Long = 0L) {
        val wv = pool[containerId] ?: return
        val text = runCatching {
            String(android.util.Base64.decode(payloadBase64, android.util.Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault("")
        if (text.isBlank()) return
        val js = MuseDomScripts.buildInjectScript(JSONObject.quote(text), true, domSelectors)
        wv.postDelayed({
            wv.onResume()
            wv.resumeTimers()
            wv.evaluateJavascript(js, null)
            wv.postDelayed({
                wv.evaluateJavascript(MuseDomScripts.buildSendGuardJs(domSelectors), null)
            }, 2000L)
        }, jitterMs.coerceIn(0L, 3000L))
    }

    private suspend fun evalJsSuspend(wv: WebView, script: String): String =
        suspendCancellableCoroutine { cont ->
            wv.evaluateJavascript(script) { raw -> if (cont.isActive) cont.resume(decodeJsString(raw)) }
        }

    private fun evictOldestIfNeeded(protectedId: String) {
        while (pool.size >= maxLiveWebViews) {
            val victimId = pool.keys.firstOrNull { it != protectedId && it !in activeWorkerIds } ?: break
            removeAndDestroyContainer(victimId)
        }
    }

    private fun updateState(containerId: String, transform: (WebTabRuntimeState) -> WebTabRuntimeState) {
        val prev = states[containerId] ?: WebTabRuntimeState(containerId = containerId)
        val next = transform(prev)
        states[containerId] = next
        onStateChanged(next)
    }

    private fun decodeJsString(rawEval: String?): String {
        if (rawEval.isNullOrBlank() || rawEval == "null") return ""
        return runCatching { JSONTokener(rawEval).nextValue()?.toString().orEmpty() }.getOrDefault(rawEval.trim('"'))
    }

    private data class DualZoneProbe(
        val cleanText: String = "",
        val isBusy: Boolean = false,
        val spaceUrls: List<String> = emptyList(),
        val artifactBlocks: List<Pair<String, String>> = emptyList(),
        val sentinelLabel: String = "",
        val quotaExhausted: Boolean = false,
        val threadNotFoundOr404: Boolean = false,
        val pushedUrl: String = ""
    )

    private fun parseScraperJson(rawJson: String): DualZoneProbe {
        if (rawJson.isBlank()) return DualZoneProbe()
        return runCatching {
            val o = JSONObject(rawJson)
            val rawHtml = o.optString("rawHtml")
            val fallbackText = o.optString("cleanText")
            val markdown = if (rawHtml.isNotBlank()) {
                runCatching { htmlFragmentToMarkdown(rawHtml) }.getOrDefault(fallbackText).ifBlank { fallbackText }
            } else {
                fallbackText
            }
            val spaces = mutableListOf<String>()
            val arrS = o.optJSONArray("spaceUrls")
            if (arrS != null) for (i in 0 until arrS.length()) spaces.add(arrS.optString(i))
            val arts = mutableListOf<Pair<String, String>>()
            val arrA = o.optJSONArray("artifacts")
            if (arrA != null) {
                for (i in 0 until arrA.length()) {
                    val item = arrA.optJSONObject(i) ?: continue
                    val t = item.optString("title").ifBlank { "Artifact ${i + 1}" }
                    val c = item.optString("content")
                    if (c.isNotBlank()) arts.add(t to c)
                }
            }
            DualZoneProbe(
                cleanText = markdown,
                isBusy = o.optBoolean("isBusy", false),
                spaceUrls = spaces.filter { it.isNotBlank() }.distinct(),
                artifactBlocks = arts,
                sentinelLabel = o.optString("sentinelLabel"),
                quotaExhausted = o.optBoolean("quotaExhausted", false),
                threadNotFoundOr404 = o.optBoolean("notFound", false),
                pushedUrl = o.optString("pushedUrl")
            )
        }.getOrDefault(DualZoneProbe())
    }

    companion object {
        fun copyToClipboard(context: Context, label: String, text: String) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        }

        fun openInSystemExternalBrowser(context: Context, url: String) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        }
    }
}
