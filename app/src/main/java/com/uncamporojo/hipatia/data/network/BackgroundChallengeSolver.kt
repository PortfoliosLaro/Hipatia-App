package com.uncamporojo.hipatia.data.network

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.uncamporojo.hipatia.data.catalog.ChallengeHtmlCache
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONTokener
import java.lang.ref.WeakReference
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

/**
 * Resuelve retos Cloudflare / DDoS-Guard en segundo plano con un [WebView] oculto
 * adjunto como vista `INVISIBLE` a la Activity anfitriona (equivalente a `HeadlessInAppWebView`),
 * replicando `WebviewChallengeSolver` de OpenLibExtended.
 *
 * Al estar adjunto al árbol de vistas con tamaño real pero invisible (`View.INVISIBLE`), Chromium
 * mantiene un viewport real y ejecuta los temporizadores JS / `requestAnimationFrame` sin mostrar
 * nada al usuario. Si falla, expira, detecta error de carga/DNS o [enabled] es `false`, devuelve
 * `null` para que el llamador recurra al diálogo visible (`VisibleChallengeSolverDialog`).
 */
object BackgroundChallengeSolver {

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0 Safari/537.36"
    private const val PREFS_NAME = "hipatia_challenge_solver"
    private const val KEY_ENABLED = "background_verification"
    const val MIN_USABLE_HTML_LENGTH = 1000
    private const val BLANK_TIMEOUT_MS = 15_000L

    private val titleChallengeMarkers = listOf(
        "ddos-guard",
        "just a moment",
        "attention required",
        "checking your browser"
    )

    private val bodyChallengeMarkers = listOf(
        "ddos-guard/js-challenge",
        "check.ddos-guard.net",
        "ddg-l10n-title",
        "cf-turnstile",
        "challenge-platform",
        "cf-browser-verification"
    )

    private val loadErrorMarkers = listOf(
        "err_name_not_resolved",
        "err_connection",
        "err_internet_disconnected",
        "err_address_unreachable",
        "dns_probe_finished",
        "this site can't be reached",
        "can't reach this page",
        "server not found"
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var hostActivityRef: WeakReference<Activity>? = null

    @Volatile
    private var activeSolveJob: Job? = null

    private val solveMutex = Mutex()

    @Volatile
    var enabled: Boolean = true
        private set

    fun init(context: Context) {
        val app = context.applicationContext ?: context
        appContext = app
        enabled = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)
    }

    fun attachHostActivity(activity: Activity) {
        hostActivityRef = WeakReference(activity)
    }

    fun detachHostActivity(activity: Activity) {
        if (hostActivityRef?.get() === activity) {
            hostActivityRef = null
            activeSolveJob?.cancel()
            activeSolveJob = null
        }
    }

    fun setEnabled(value: Boolean) {
        enabled = value
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
    }

    fun isUsableHtml(html: String?): Boolean =
        html != null && html.length >= MIN_USABLE_HTML_LENGTH

    /**
     * Carga [url] en segundo plano hasta superar el reto. Devuelve el HTML resultante (y lo guarda en
     * [ChallengeHtmlCache], sincronizando cookies con [HipatiaHttpClient]) o `null` si no se resolvió.
     */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun solve(url: String, timeoutMs: Long = 45_000L): String? = solveMutex.withLock {
        if (!LibrarySanitizer.isSafeHttpsUrl(url)) return@withLock null
        val activity = hostActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
        val context = activity ?: appContext ?: return@withLock null
        if (!enabled) return@withLock null

        activeSolveJob = coroutineContext[Job]
        return@withLock try {
            withContext(Dispatchers.Main) {
                val hostRoot = activity?.findViewById<ViewGroup>(android.R.id.content)
                val webView = runCatching { WebView(context) }.getOrNull() ?: return@withContext null
                try {
                    webView.visibility = View.INVISIBLE
                    webView.isFocusable = false
                    webView.isFocusableInTouchMode = false
                    webView.isClickable = false

                    if (hostRoot != null) {
                        hostRoot.addView(
                            webView,
                            0,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }

                    @Suppress("DEPRECATION")
                    webView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        allowFileAccessFromFileURLs = false
                        allowUniversalAccessFromFileURLs = false
                        setGeolocationEnabled(false)
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            safeBrowsingEnabled = true
                        }
                        userAgentString = USER_AGENT
                    }
                    CookieManager.getInstance().apply {
                        setAcceptCookie(true)
                        setAcceptThirdPartyCookies(webView, true)
                    }
                    webView.webChromeClient = WebChromeClient()
                    webView.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val reqUrl = request?.url?.toString().orEmpty()
                            return !LibrarySanitizer.isSafeHttpsUrl(reqUrl)
                        }

                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                            if (!finishedUrl.isNullOrBlank()) {
                                syncCookies(finishedUrl)
                            }
                        }
                    }
                    webView.loadUrl(url)

                    withTimeoutOrNull(timeoutMs) {
                        var shortSinceMs: Long? = null
                        while (true) {
                            delay(1_000)
                            if (evaluate(webView, "document.readyState") != "complete") continue
                            val title = evaluate(webView, "document.title")
                            val snippet = evaluate(webView, "document.body ? document.body.innerHTML.slice(0, 3000) : ''")
                            val now = System.currentTimeMillis()
                            if (title.isEmpty() && snippet.isEmpty()) {
                                shortSinceMs = shortSinceMs ?: now
                                if (now - shortSinceMs >= BLANK_TIMEOUT_MS) return@withTimeoutOrNull null
                                continue
                            }
                            if (looksLikeLoadError(title, snippet)) return@withTimeoutOrNull null
                            if (isChallenge(title, snippet)) {
                                shortSinceMs = null
                                continue
                            }

                            // Margen para que el contenido XHR termine de renderizarse en el DOM.
                            delay(2_000)
                            val html = evaluate(webView, "document.documentElement.outerHTML")
                            val settledTitle = evaluate(webView, "document.title")
                            if (isChallenge(settledTitle, html.take(4000))) {
                                shortSinceMs = null
                                continue
                            }
                            if (!isUsableHtml(html)) {
                                shortSinceMs = shortSinceMs ?: System.currentTimeMillis()
                                if (System.currentTimeMillis() - shortSinceMs >= BLANK_TIMEOUT_MS) {
                                    return@withTimeoutOrNull null
                                }
                                continue
                            }

                            val finalUrl = webView.url?.trim().orEmpty().ifBlank { url }
                            syncCookies(url)
                            if (finalUrl != url) syncCookies(finalUrl)
                            ChallengeHtmlCache.store(url, html)
                            if (finalUrl != url) ChallengeHtmlCache.store(finalUrl, html)
                            return@withTimeoutOrNull html
                        }
                        @Suppress("UNREACHABLE_CODE")
                        null
                    }
                } finally {
                    webView.stopLoading()
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    webView.destroy()
                }
            }
        } finally {
            activeSolveJob = null
        }
    }

    private fun looksLikeLoadError(title: String, bodySnippet: String): Boolean {
        val text = "${title.lowercase(Locale.ROOT)} ${bodySnippet.lowercase(Locale.ROOT)}"
        return loadErrorMarkers.any { text.contains(it) }
    }

    private fun isChallenge(title: String, body: String): Boolean {
        val t = title.lowercase(Locale.ROOT)
        val b = body.lowercase(Locale.ROOT)
        return titleChallengeMarkers.any { t.contains(it) } ||
            bodyChallengeMarkers.any { b.contains(it) } ||
            b.contains("diamwall")
    }

    private suspend fun evaluate(webView: WebView, script: String): String =
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript(script) { raw ->
                if (!cont.isActive) return@evaluateJavascript
                val value = if (raw.isNullOrBlank() || raw == "null") "" else {
                    runCatching { JSONTokener(raw).nextValue()?.toString().orEmpty() }.getOrDefault("")
                }
                cont.resume(value)
            }
        }

    private fun syncCookies(url: String) {
        val httpUrl = url.toHttpUrlOrNull() ?: return
        val manager = CookieManager.getInstance()
        runCatching { manager.flush() }
        val rawHeaders = listOfNotNull(
            runCatching { manager.getCookie("${httpUrl.scheme}://${httpUrl.host}/") }.getOrNull(),
            runCatching { manager.getCookie(url) }.getOrNull()
        ).filter { it.isNotBlank() }
        if (rawHeaders.isNotEmpty()) {
            HipatiaHttpClient.syncWebViewCookies(url, rawHeaders)
        }
    }
}
