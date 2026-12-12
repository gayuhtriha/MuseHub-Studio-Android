package id.gayuh.musehub.studio.webview

import id.gayuh.musehub.studio.core.DomSelectorConfig
import org.json.JSONObject

object MuseDomScripts {

    const val VISIBILITY_SHIM_JS = """
        (function() {
          try {
            Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
            Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
          } catch (e) {}
        })();
    """

    const val HOOK_PUSH_STATE_JS = """
        (function() {
          if (window.__mhUrlHooked) return "OK";
          window.__mhUrlHooked = true;
          window.__mhLastUrl = location.href;
          var origPush = history.pushState;
          history.pushState = function() {
            var r = origPush.apply(this, arguments);
            window.__mhLastUrl = location.href;
            return r;
          };
          return "OK";
        })();
    """

    const val CLICK_NEW_CHAT_JS = """
        (function() {
          var btn = document.querySelector("a[href='/'], button[aria-label*='New' i], button[data-testid*='new-chat' i]");
          if (btn) { btn.click(); return "CLICKED"; }
          return "NONE";
        })();
    """

    const val CLICK_SENTINEL_APPROVE_JS = """
        (function() {
          var btns = document.querySelectorAll("button");
          for (var i = 0; i < btns.length; i++) {
            var t = (btns[i].innerText || "").toLowerCase();
            if (t.includes("allow") || t.includes("approve") || t.includes("setujui") || t.includes("continue") || t.includes("izinkan")) {
              btns[i].click();
              return "APPROVED";
            }
          }
          return "NONE";
        })();
    """

    fun buildAbortStopJs(cfg: DomSelectorConfig): String {
        val stopSel = JSONObject.quote(cfg.stopButton)
        return """
        (function() {
          var custom = $stopSel;
          var btn = (custom && document.querySelector(custom)) ||
                    document.querySelector("button[aria-label*='Stop' i], button[aria-label*='Hentikan' i], button[data-testid*='stop' i]");
          if (btn) { btn.click(); return "STOPPED"; }
          var iconRect = document.querySelector("button svg rect");
          if (iconRect && iconRect.closest("button")) { iconRect.closest("button").click(); return "STOPPED"; }
          return "NONE";
        })();
        """.trimIndent()
    }

    fun buildSendGuardJs(cfg: DomSelectorConfig): String {
        val customInput = JSONObject.quote(cfg.chatInput)
        val customSend = JSONObject.quote(cfg.sendButton)
        val customStop = JSONObject.quote(cfg.stopButton)
        return """
        (function() {
          var stopSel = $customStop;
          var stopBtn = (stopSel && document.querySelector(stopSel)) ||
                        document.querySelector("button[aria-label*='Stop' i], button[data-testid*='stop' i]");
          if (stopBtn) return "GENERATING";
          var customIn = $customInput;
          var el = (customIn && document.querySelector(customIn)) ||
                   document.querySelector("textarea:not([readonly]):not([disabled])") ||
                   document.querySelector("[contenteditable='true']") ||
                   document.querySelector("div[role='textbox']");
          var val = el ? ((el.value !== undefined ? el.value : el.textContent) || "").trim() : "";
          if (val.length > 0) {
            var customBtn = $customSend;
            var btn = (customBtn && document.querySelector(customBtn)) ||
                      document.querySelector("button[type='submit']:not([disabled])") ||
                      document.querySelector("button[aria-label*='Send' i]:not([disabled])") ||
                      document.querySelector("button[aria-label*='Kirim' i]:not([disabled])");
            if (btn) { btn.click(); return "RETRIED_SEND"; }
          }
          return "IDLE_OK";
        })();
        """.trimIndent()
    }

    fun buildInjectScript(escapedJson: String, autoSubmit: Boolean, cfg: DomSelectorConfig): String {
        val customInput = JSONObject.quote(cfg.chatInput)
        val customSend = JSONObject.quote(cfg.sendButton)
        return """
        (function() {
          try {
            var txt = $escapedJson;
            var customIn = $customInput;
            var el = (customIn && document.querySelector(customIn)) ||
                     document.querySelector("textarea:not([readonly]):not([disabled])") ||
                     document.querySelector("[contenteditable='true']") ||
                     document.querySelector("div[role='textbox']");
            if (!el) return "NO_INPUT";
            el.focus();
            if (el.tagName === "TEXTAREA" || el.tagName === "INPUT") {
              var proto = el.tagName === "TEXTAREA" ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
              var desc = Object.getOwnPropertyDescriptor(proto, "value");
              if (desc && desc.set) desc.set.call(el, txt); else el.value = txt;
              el.dispatchEvent(new Event("input", { bubbles: true }));
              el.dispatchEvent(new Event("change", { bubbles: true }));
            } else {
              el.textContent = txt;
              el.dispatchEvent(new InputEvent("input", { bubbles: true, data: txt }));
            }
            if (${if (autoSubmit) "true" else "false"}) {
              var customBtn = $customSend;
              var btn = (customBtn && document.querySelector(customBtn)) ||
                        document.querySelector("button[type='submit']:not([disabled])") ||
                        document.querySelector("button[aria-label*='Send' i]:not([disabled])") ||
                        document.querySelector("button[aria-label*='Kirim' i]:not([disabled])");
              if (btn) { btn.click(); return "SUBMITTED"; }
              el.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true }));
              return "OK";
            }
            return "OK";
          } catch (e) { return "ERR"; }
        })();
        """.trimIndent()
    }

    fun buildClickSendFallbackJs(cfg: DomSelectorConfig): String {
        val customSend = JSONObject.quote(cfg.sendButton)
        return """
        (function() {
          var customBtn = $customSend;
          var btn = (customBtn && document.querySelector(customBtn)) ||
                    document.querySelector("button[type='submit']:not([disabled])") ||
                    document.querySelector("button[aria-label*='Send' i]:not([disabled])") ||
                    document.querySelector("button[aria-label*='Kirim' i]:not([disabled])");
          if (btn) { btn.click(); return "CLICKED"; }
          return "NONE";
        })();
        """.trimIndent()
    }

    fun buildDualZoneScraperJs(cfg: DomSelectorConfig): String {
        val bubbleSel = JSONObject.quote(cfg.assistantBubble)
        val excludeSel = JSONObject.quote(cfg.thinkingExclude)
        val stopSel = JSONObject.quote(cfg.stopButton)
        val sendSel = JSONObject.quote(cfg.sendButton)
        val artSel = JSONObject.quote(cfg.artifactPanel)
        val sentSel = JSONObject.quote(cfg.sentinelDialog)
        return """
        (function() {
          try {
            var bodyTxt = (document.body && document.body.innerText || "").toLowerCase();
            var notFound = bodyTxt.includes("404") && (bodyTxt.includes("not found") || bodyTxt.includes("tidak ditemukan"));
            var quota = bodyTxt.includes("rate limit") || bodyTxt.includes("too many requests") || bodyTxt.includes("quota exceeded") || bodyTxt.includes("limit reached") || bodyTxt.includes("terlalu banyak permintaan");
            var sentCustom = $sentSel;
            var sentinelEl = (sentCustom && document.querySelector(sentCustom)) ||
                             document.querySelector("[class*='sentinel' i], [data-testid*='sentinel' i], iframe[src*='captcha'], [class*='captcha' i]");
            var sentinelLabel = sentinelEl ? "Persetujuan Muse Sentinel / Verifikasi terdeteksi" : "";
            var stopCustom = $stopSel;
            var stopBtn = (stopCustom && document.querySelector(stopCustom)) ||
                          document.querySelector("button[aria-label*='Stop' i], button[data-testid*='stop' i]");
            var sendCustom = $sendSel;
            var sendBtn = (sendCustom && document.querySelector(sendCustom)) ||
                          document.querySelector("button[type='submit']:not([disabled]), button[aria-label*='Send' i]:not([disabled])");
            var vmBusy = Boolean(document.querySelector("[class*='executing' i], [class*='running-vm' i], [data-state='running']"));
            var isBusy = Boolean(stopBtn) || vmBusy || (!sendBtn && Boolean(document.querySelector("[class*='streaming' i]")));

            var bSel = $bubbleSel || "[data-message-author-role='assistant'], .prose, article, [class*='markdown'], [class*='assistant'], [class*='response']";
            var exSel = $excludeSel || "[class*='thinking' i], [class*='reasoning' i], [class*='subagent' i], [class*='tool-call' i], [class*='tool_trace' i], [data-testid*='thinking' i], [data-testid*='tool' i], details";
            var nodes = document.querySelectorAll(bSel);
            var cleanText = "";
            var rawHtml = "";
            for (var i = nodes.length - 1; i >= 0; i--) {
              var clone = nodes[i].cloneNode(true);
              clone.querySelectorAll(exSel).forEach(function(n) { n.remove(); });
              clone.querySelectorAll("script,style").forEach(function(n) { n.remove(); });
              var html = (clone.innerHTML || "").trim();
              var t = (clone.textContent || "").trim();
              if (t.length >= 16) {
                rawHtml = html.slice(-24000);
                cleanText = t.slice(-7500);
                break;
              }
            }

            var spaceUrls = [];
            var artCustom = $artSel;
            document.querySelectorAll((artCustom ? artCustom + "," : "") + "iframe[src*='preview.muse.ai'], iframe[src*='spaces'], a[href*='preview.muse.ai'], a[href*='/spaces/']").forEach(function(el) {
              var u = el.getAttribute("src") || el.getAttribute("href") || "";
              if (u && spaceUrls.indexOf(u) === -1) spaceUrls.push(u);
            });
            var artifacts = [];
            document.querySelectorAll("[class*='artifact' i] pre, [data-testid*='artifact' i]").forEach(function(el, idx) {
              var c = (el.innerText || el.textContent || "").trim();
              if (c.length >= 24) artifacts.push({ title: "Artifact " + (idx + 1), content: c.slice(0, 6000) });
            });

            return JSON.stringify({
              rawHtml: rawHtml,
              cleanText: cleanText,
              isBusy: isBusy,
              spaceUrls: spaceUrls,
              artifacts: artifacts,
              sentinelLabel: sentinelLabel,
              quotaExhausted: quota,
              notFound: notFound,
              pushedUrl: window.__mhLastUrl || location.href
            });
          } catch (e) { return "{}"; }
        })();
        """.trimIndent()
    }
}
