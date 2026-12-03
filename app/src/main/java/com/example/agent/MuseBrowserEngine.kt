package com.example.agent

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Live WebView controller that extracts interactive DOM maps, renders visual Set-of-Mark badges,
 * captures scaled screenshots for multimodal AI planning, and executes real web maneuvers.
 */
class MuseBrowserEngine {

    companion object {
        private const val TAG = "MuseBrowserEngine"
        const val HOME_URL = "https://duckduckgo.com"

        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Safari/537.36"
    }

    private var webView: WebView? = null

    private val _currentUrl = MutableStateFlow(HOME_URL)
    val currentUrl: StateFlow<String> = _currentUrl.asStateFlow()

    private val _pageTitle = MutableStateFlow("Muse Browser")
    val pageTitle: StateFlow<String> = _pageTitle.asStateFlow()

    private val _loadProgress = MutableStateFlow(0)
    val loadProgress: StateFlow<Int> = _loadProgress.asStateFlow()

    private val _isLoadingPage = MutableStateFlow(false)
    val isLoadingPage: StateFlow<Boolean> = _isLoadingPage.asStateFlow()

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _isDesktopMode = MutableStateFlow(false)
    val isDesktopMode: StateFlow<Boolean> = _isDesktopMode.asStateFlow()

    @SuppressLint("SetJavaScriptEnabled")
    fun attachWebView(wv: WebView) {
        if (webView === wv) return
        webView = wv

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(wv, true)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            // The agent only browses the web: never expose local files/content providers.
            allowFileAccess = false
            allowContentAccess = false
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = if (_isDesktopMode.value) DESKTOP_UA else MOBILE_UA
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                return !(url.startsWith("http://") || url.startsWith("https://"))
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                _isLoadingPage.value = true
                if (!url.isNullOrBlank()) {
                    _currentUrl.value = url
                }
                _canGoBack.value = view?.canGoBack() == true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                _isLoadingPage.value = false
                if (!url.isNullOrBlank()) {
                    _currentUrl.value = url
                }
                _pageTitle.value = view?.title.orEmpty().ifBlank { url.orEmpty() }
                _canGoBack.value = view?.canGoBack() == true
                CookieManager.getInstance().flush()
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                _loadProgress.value = newProgress
                _isLoadingPage.value = newProgress in 1..99
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    _pageTitle.value = title
                }
            }
        }

        if (wv.url.isNullOrBlank()) {
            wv.loadUrl(_currentUrl.value)
        }
    }

    fun detachWebView(wv: WebView) {
        if (webView === wv) {
            webView = null
        }
    }

    suspend fun navigate(rawInput: String) = withContext(Dispatchers.Main) {
        val target = normalizeUrlOrSearch(rawInput)
        _currentUrl.value = target
        webView?.loadUrl(target)
    }

    suspend fun reload() = withContext(Dispatchers.Main) {
        webView?.reload()
    }

    suspend fun goBack(): Boolean = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext false
        if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    suspend fun toggleDesktopMode() = withContext(Dispatchers.Main) {
        val next = !_isDesktopMode.value
        _isDesktopMode.value = next
        webView?.let { wv ->
            wv.settings.userAgentString = if (next) DESKTOP_UA else MOBILE_UA
            wv.reload()
        }
    }

    suspend fun clearAllCookies() = withContext(Dispatchers.Main) {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
    }

    suspend fun waitForPageSettle(maxWaitMs: Long = 5_500L) {
        val start = System.currentTimeMillis()
        // Brief initial grace period for redirects to start
        delay(600L)
        while (System.currentTimeMillis() - start < maxWaitMs) {
            if (!_isLoadingPage.value && _loadProgress.value >= 95) {
                delay(450L)
                return
            }
            delay(250L)
        }
    }

    suspend fun clearVisualMarkers() = withContext(Dispatchers.Main) {
        evalJs(
            """
            (function() {
                var root = document.getElementById('__muse_overlay_root');
                if (root) root.remove();
                return 'ok';
            })();
            """.trimIndent()
        )
    }

    suspend fun captureScreenshot(): Bitmap? = withContext(Dispatchers.Main) {
        val wv = webView ?: return@withContext null
        if (wv.width <= 0 || wv.height <= 0) return@withContext null
        return@withContext try {
            val scale = (720f / wv.width.toFloat()).coerceAtMost(1f)
            val targetW = (wv.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (wv.height * scale).roundToInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            wv.draw(canvas)
            bmp
        } catch (e: Exception) {
            Log.w(TAG, "Screenshot capture skipped: ${e.message}")
            null
        }
    }

    suspend fun captureDomSnapshot(showMarkers: Boolean = true): PageSnapshot =
        withContext(Dispatchers.Main) {
            val wv = webView
            val fallbackUrl = _currentUrl.value
            if (wv == null) {
                return@withContext PageSnapshot(
                    url = fallbackUrl,
                    title = _pageTitle.value,
                    pageText = "",
                    elements = emptyList(),
                    scrollY = 0,
                    scrollHeight = 0,
                    viewportHeight = 0,
                    hasPasswordField = false,
                    hasCaptchaHint = false
                )
            }

            val script = """
                (function() {
                    try {
                        var oldRoot = document.getElementById('__muse_overlay_root');
                        if (oldRoot) oldRoot.remove();

                        var showBadges = ${if (showMarkers) "true" else "false"};
                        var overlay = null;
                        if (showBadges && document.body) {
                            overlay = document.createElement('div');
                            overlay.id = '__muse_overlay_root';
                            overlay.style.cssText = 'position:fixed;top:0;left:0;width:100%;height:100%;pointer-events:none;z-index:2147483647;';
                            document.body.appendChild(overlay);
                        }

                        var selector = 'a[href], button, input, textarea, select, [role="button"], [role="link"], [role="textbox"], [role="tab"], [role="menuitem"], [contenteditable="true"], summary';
                        var nodes = Array.prototype.slice.call(document.querySelectorAll(selector));
                        var items = [];
                        var idCounter = 1;
                        var hasPassword = false;
                        var vw = window.innerWidth || 360;
                        var vh = window.innerHeight || 640;

                        for (var i = 0; i < nodes.length && items.length < 70; i++) {
                            var el = nodes[i];
                            if (el.disabled || el.type === 'hidden') continue;
                            var style = window.getComputedStyle(el);
                            if (style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity || '1') < 0.05) continue;
                            var rect = el.getBoundingClientRect();
                            if (rect.width < 8 || rect.height < 8) continue;
                            if (rect.bottom < -120 || rect.top > vh + 240) continue;

                            var tag = (el.tagName || '').toLowerCase();
                            var type = (el.getAttribute('type') || '').toLowerCase();
                            var role = (el.getAttribute('role') || '').toLowerCase();
                            var aria = (el.getAttribute('aria-label') || '').trim();
                            var placeholder = (el.getAttribute('placeholder') || '').trim();
                            var nameAttr = (el.getAttribute('name') || el.id || '').trim();
                            var rawText = (el.innerText || el.textContent || el.value || '').replace(/\s+/g, ' ').trim();
                            if (rawText.length > 90) rawText = rawText.substring(0, 90);
                            var label = aria || rawText || placeholder || nameAttr;
                            if (!label && tag !== 'input' && tag !== 'textarea' && tag !== 'select') continue;

                            var isPwd = (type === 'password');
                            if (isPwd) hasPassword = true;

                            var val = '';
                            if (tag === 'input' || tag === 'textarea' || tag === 'select') {
                                val = isPwd ? (el.value ? '••••••' : '') : String(el.value || '').substring(0, 60);
                            }

                            var assignedId = idCounter++;
                            el.setAttribute('data-muse-id', String(assignedId));

                            if (overlay && rect.top >= 0 && rect.top <= vh && rect.left >= 0 && rect.left <= vw) {
                                var badge = document.createElement('div');
                                badge.textContent = '#' + assignedId;
                                badge.style.cssText = 'position:fixed;left:' + Math.max(2, Math.min(vw - 30, rect.left)) + 'px;top:' + Math.max(2, Math.min(vh - 18, rect.top)) + 'px;background:rgba(124,108,255,0.92);color:#fff;font:bold 10px monospace;padding:1px 4px;border-radius:4px;border:1px solid #2EE6D6;box-shadow:0 1px 4px rgba(0,0,0,0.45);';
                                overlay.appendChild(badge);
                            }

                            items.push({
                                id: assignedId,
                                tag: tag,
                                type: type,
                                role: role,
                                label: label,
                                placeholder: placeholder,
                                name: nameAttr,
                                value: val,
                                href: tag === 'a' ? String(el.getAttribute('href') || '').substring(0, 120) : '',
                                isPassword: isPwd
                            });
                        }

                        var bodyText = (document.body ? (document.body.innerText || '') : '').replace(/\s+/g, ' ').trim();
                        if (bodyText.length > 3200) bodyText = bodyText.substring(0, 3200);
                        var lowerText = bodyText.toLowerCase();
                        var hasCaptcha = !!(
                            document.querySelector('iframe[src*="recaptcha"], iframe[src*="hcaptcha"], iframe[src*="turnstile"], .g-recaptcha, .h-captcha') ||
                            lowerText.indexOf('verify you are human') !== -1 ||
                            lowerText.indexOf('i am not a robot') !== -1
                        );

                        return JSON.stringify({
                            url: location.href,
                            title: document.title || '',
                            pageText: bodyText,
                            elements: items,
                            scrollY: Math.round(window.scrollY || 0),
                            scrollHeight: Math.round((document.documentElement && document.documentElement.scrollHeight) || 0),
                            viewportHeight: Math.round(vh),
                            hasPasswordField: hasPassword,
                            hasCaptchaHint: hasCaptcha
                        });
                    } catch (err) {
                        return JSON.stringify({
                            url: location.href || '',
                            title: document.title || '',
                            pageText: '',
                            elements: [],
                            scrollY: 0,
                            scrollHeight: 0,
                            viewportHeight: 0,
                            hasPasswordField: false,
                            hasCaptchaHint: false,
                            error: String(err)
                        });
                    }
                })();
            """.trimIndent()

            val rawJson = evalJs(script)
            parseSnapshot(rawJson, wv.url ?: fallbackUrl, wv.title ?: _pageTitle.value)
        }

    suspend fun clickElement(elementId: Int): String = withContext(Dispatchers.Main) {
        val script = """
            (function() {
                var el = document.querySelector('[data-muse-id="$elementId"]');
                if (!el) return 'Element #$elementId not found';
                el.scrollIntoView({behavior: 'smooth', block: 'center'});
                var prevOutline = el.style.outline;
                el.style.outline = '3px solid #2EE6D6';
                setTimeout(function() { el.style.outline = prevOutline; }, 900);
                try { el.focus(); } catch(e) {}
                ['pointerdown', 'mousedown', 'mouseup', 'click'].forEach(function(evt) {
                    el.dispatchEvent(new MouseEvent(evt, {bubbles: true, cancelable: true, view: window}));
                });
                if (typeof el.click === 'function') {
                    try { el.click(); } catch(e) {}
                }
                return 'Clicked #' + $elementId;
            })();
        """.trimIndent()
        evalJs(script)
    }

    suspend fun typeIntoElement(elementId: Int, text: String, submit: Boolean): String =
        withContext(Dispatchers.Main) {
            val quoted = JSONObject.quote(text)
            val script = """
                (function() {
                    var el = document.querySelector('[data-muse-id="$elementId"]');
                    if (!el) return 'Element #$elementId not found';
                    el.scrollIntoView({behavior: 'smooth', block: 'center'});
                    var prevOutline = el.style.outline;
                    el.style.outline = '3px solid #7C6CFF';
                    setTimeout(function() { el.style.outline = prevOutline; }, 900);
                    el.focus();
                    var val = $quoted;
                    var tag = (el.tagName || '').toLowerCase();
                    if (tag === 'input' || tag === 'textarea') {
                        var proto = tag === 'textarea' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
                        var setter = Object.getOwnPropertyDescriptor(proto, 'value');
                        if (setter && setter.set) {
                            setter.set.call(el, val);
                        } else {
                            el.value = val;
                        }
                    } else if (el.isContentEditable) {
                        el.textContent = val;
                    }
                    el.dispatchEvent(new Event('input', {bubbles: true}));
                    el.dispatchEvent(new Event('change', {bubbles: true}));
                    if (${if (submit) "true" else "false"}) {
                        el.dispatchEvent(new KeyboardEvent('keydown', {key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true}));
                        el.dispatchEvent(new KeyboardEvent('keyup', {key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true}));
                        if (el.form) {
                            if (typeof el.form.requestSubmit === 'function') {
                                el.form.requestSubmit();
                            } else {
                                el.form.submit();
                            }
                        }
                    }
                    return 'Typed into #' + $elementId;
                })();
            """.trimIndent()
            evalJs(script)
        }

    /**
     * Injects decrypted credentials directly into the local WebView DOM.
     * Password values never leave local memory and are never logged.
     */
    suspend fun fillLoginCredentials(
        usernameElementId: Int,
        passwordElementId: Int,
        submitElementId: Int,
        username: String,
        password: String
    ): String = withContext(Dispatchers.Main) {
        val quotedUser = JSONObject.quote(username)
        val quotedPass = JSONObject.quote(password)
        val script = """
            (function() {
                function setNative(el, val) {
                    if (!el) return false;
                    el.scrollIntoView({behavior: 'smooth', block: 'center'});
                    el.focus();
                    var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                    if (setter && setter.set) {
                        setter.set.call(el, val);
                    } else {
                        el.value = val;
                    }
                    el.dispatchEvent(new Event('input', {bubbles: true}));
                    el.dispatchEvent(new Event('change', {bubbles: true}));
                    return true;
                }
                var results = [];
                var uEl = $usernameElementId > 0 ? document.querySelector('[data-muse-id="$usernameElementId"]') : null;
                if (!uEl && $usernameElementId <= 0) {
                    uEl = document.querySelector('input[type="email"], input[name*="user" i], input[name*="email" i], input[name*="login" i], input[autocomplete="username"]');
                }
                if (uEl && setNative(uEl, $quotedUser)) results.push('username');

                var pEl = $passwordElementId > 0 ? document.querySelector('[data-muse-id="$passwordElementId"]') : null;
                if (!pEl) {
                    pEl = document.querySelector('input[type="password"]');
                }
                if (pEl && setNative(pEl, $quotedPass)) results.push('password');

                var sEl = $submitElementId > 0 ? document.querySelector('[data-muse-id="$submitElementId"]') : null;
                if (sEl) {
                    sEl.click();
                    results.push('submitted_btn');
                } else if (pEl && pEl.form) {
                    if (typeof pEl.form.requestSubmit === 'function') {
                        pEl.form.requestSubmit();
                    } else {
                        pEl.form.submit();
                    }
                    results.push('submitted_form');
                }
                return results.length > 0 ? 'Filled: ' + results.join(', ') : 'No login inputs matched';
            })();
        """.trimIndent()
        val outcome = evalJs(script)
        CookieManager.getInstance().flush()
        outcome
    }

    suspend fun scrollPage(direction: String): String = withContext(Dispatchers.Main) {
        val delta = if (direction.equals("UP", ignoreCase = true)) -520 else 520
        evalJs(
            """
            (function() {
                window.scrollBy({top: $delta, behavior: 'smooth'});
                return 'Scrolled ' + ($delta > 0 ? 'down' : 'up');
            })();
            """.trimIndent()
        )
    }

    private suspend fun evalJs(script: String): String {
        val wv = webView ?: return ""
        return suspendCancellableCoroutine { cont ->
            wv.evaluateJavascript(script) { raw ->
                if (!cont.isActive) return@evaluateJavascript
                val unescaped = decodeJsString(raw)
                cont.resume(unescaped)
            }
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return try {
            // evaluateJavascript returns a JSON-encoded string literal
            JSONArray("[$raw]").getString(0)
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    private fun parseSnapshot(
        jsonStr: String,
        fallbackUrl: String,
        fallbackTitle: String
    ): PageSnapshot {
        if (jsonStr.isBlank()) {
            return PageSnapshot(
                url = fallbackUrl,
                title = fallbackTitle,
                pageText = "",
                elements = emptyList(),
                scrollY = 0,
                scrollHeight = 0,
                viewportHeight = 0,
                hasPasswordField = false,
                hasCaptchaHint = false
            )
        }
        return try {
            val obj = JSONObject(jsonStr)
            val arr = obj.optJSONArray("elements") ?: JSONArray()
            val list = buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    add(
                        DomElementInfo(
                            id = item.optInt("id"),
                            tag = item.optString("tag"),
                            type = item.optString("type"),
                            role = item.optString("role"),
                            label = item.optString("label"),
                            placeholder = item.optString("placeholder"),
                            name = item.optString("name"),
                            value = item.optString("value"),
                            href = item.optString("href"),
                            isPassword = item.optBoolean("isPassword", false)
                        )
                    )
                }
            }
            PageSnapshot(
                url = obj.optString("url", fallbackUrl).ifBlank { fallbackUrl },
                title = obj.optString("title", fallbackTitle),
                pageText = obj.optString("pageText", ""),
                elements = list,
                scrollY = obj.optInt("scrollY", 0),
                scrollHeight = obj.optInt("scrollHeight", 0),
                viewportHeight = obj.optInt("viewportHeight", 0),
                hasPasswordField = obj.optBoolean("hasPasswordField", false),
                hasCaptchaHint = obj.optBoolean("hasCaptchaHint", false)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse DOM snapshot", e)
            PageSnapshot(
                url = fallbackUrl,
                title = fallbackTitle,
                pageText = "",
                elements = emptyList(),
                scrollY = 0,
                scrollHeight = 0,
                viewportHeight = 0,
                hasPasswordField = false,
                hasCaptchaHint = false
            )
        }
    }

    private fun normalizeUrlOrSearch(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return HOME_URL
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (!trimmed.contains(" ") && trimmed.contains(".")) return "https://$trimmed"
        val encoded = android.net.Uri.encode(trimmed)
        return "https://duckduckgo.com/?q=$encoded"
    }
}
