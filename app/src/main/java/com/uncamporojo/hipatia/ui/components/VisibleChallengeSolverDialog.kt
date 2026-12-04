package com.uncamporojo.hipatia.ui.components

import android.annotation.SuppressLint
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.uncamporojo.hipatia.data.catalog.ChallengeHtmlCache
import com.uncamporojo.hipatia.data.catalog.MirrorService
import com.uncamporojo.hipatia.data.catalog.SlumCatalogueManager
import com.uncamporojo.hipatia.data.local.LocalBookStorageManager
import com.uncamporojo.hipatia.data.network.BackgroundChallengeSolver
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.Locale
import kotlin.coroutines.resume

private const val CHALLENGE_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0 Safari/537.36"

/**
 * Diálogo modal visible para que el usuario complete manualmente verificaciones anti-bot
 * (Cloudflare, DDoS-Guard o DiamWall) cuando un proveedor web bloquea las peticiones directas.
 *
 * No ejecuta scripts de bypass ni utiliza vistas ocultas: muestra la página real en un [WebView],
 * supervisa el estado del documento hasta que desaparecen los marcadores de reto, guarda el HTML
 * en [ChallengeHtmlCache] (o captura descargas binarias vía `DownloadListener`) y sincroniza las
 * cookies de sesión con [HipatiaHttpClient].
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VisibleChallengeSolverDialog(
    url: String,
    providerName: String,
    fallbackUrls: List<String> = emptyList(),
    requireExplicitLogin: Boolean = false,
    onSolved: (htmlCaptured: String) -> Unit,
    onBinaryDownloaded: ((downloadedFile: File, extensionHint: String?) -> Unit)? = null,
    onZLibrarySessionCaptured: ((userId: String, userKey: String, originUrl: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val latestOnSolved by rememberUpdatedState(onSolved)
    val latestOnBinaryDownloaded by rememberUpdatedState(onBinaryDownloaded)
    val latestOnZLibCaptured by rememberUpdatedState(onZLibrarySessionCaptured)

    val candidateUrls = remember(url, fallbackUrls) {
        (listOf(url) + fallbackUrls)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    var candidateIndex by remember(url, fallbackUrls) { mutableIntStateOf(0) }
    val activeUrl = candidateUrls.getOrElse(candidateIndex) { url }

    val hostLabel = remember(activeUrl, providerName) {
        runCatching { URI(activeUrl).host.orEmpty() }
            .getOrDefault("")
            .removePrefix("www.")
            .ifBlank { providerName }
    }

    var pageProgress by remember(url) { mutableIntStateOf(10) }
    var isPageLoaded by remember(activeUrl) { mutableStateOf(false) }
    var isHandlingDownload by remember(url) { mutableStateOf(false) }
    var isSolved by remember(url) { mutableStateOf(false) }
    var dnsOrLoadError by remember(activeUrl) { mutableStateOf<String?>(null) }
    var statusMessage by remember(url, requireExplicitLogin) {
        mutableStateOf(
            if (requireExplicitLogin) {
                "Inicia sesión en $providerName para vincular tu cuenta…"
            } else {
                "Cargando verificación de $providerName…"
            }
        )
    }

    fun advanceMirrorOrShowError(reason: String, fallbackStatus: String) {
        SlumCatalogueManager.recordMirrorFailure(activeUrl)
        if (candidateIndex + 1 < candidateUrls.size) {
            candidateIndex += 1
            statusMessage = "Espejo no disponible. Probando espejo alternativo…"
        } else {
            dnsOrLoadError = reason
            statusMessage = fallbackStatus
        }
    }
    var webViewRef by remember(url) { mutableStateOf<WebView?>(null) }
    var notifiedZLibCookiePair by remember(url) { mutableStateOf<Pair<String, String>?>(null) }

    fun tryCaptureZLibCookies(targetUrl: String, documentCookieFallback: String? = null): Boolean {
        if (!isAuthorizedZLibCaptureUrl(targetUrl, candidateUrls)) return false
        val urlsToInspect = (listOf(targetUrl, activeUrl) + candidateUrls + ZLIB_SSO_DOMAINS).distinct()
        val pair = extractZLibCredentialsFromCookieManager(urlsToInspect)
            ?: documentCookieFallback?.let(::parseZLibCredentialsFromCookieHeader)
            ?: return false
        if (notifiedZLibCookiePair != pair) {
            notifiedZLibCookiePair = pair
            latestOnZLibCaptured?.invoke(pair.first, pair.second, targetUrl)
        }
        return true
    }

    DisposableEffect(url) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    LaunchedEffect(activeUrl, webViewRef) {
        val webView = webViewRef ?: return@LaunchedEffect
        if (LibrarySanitizer.isSafeHttpsUrl(activeUrl) && webView.url != activeUrl) {
            dnsOrLoadError = null
            isPageLoaded = false
            webView.loadUrl(activeUrl)
        }
    }

    LaunchedEffect(activeUrl, webViewRef, isPageLoaded) {
        if (webViewRef == null || isPageLoaded || isSolved || dnsOrLoadError != null) return@LaunchedEffect
        if (candidateIndex + 1 >= candidateUrls.size) return@LaunchedEffect
        delay(12_000L)
        if (!isPageLoaded && !isSolved && dnsOrLoadError == null && candidateIndex + 1 < candidateUrls.size) {
            advanceMirrorOrShowError(
                reason = "Tiempo de espera agotado al conectar con $hostLabel.",
                fallbackStatus = "El espejo no respondió a tiempo"
            )
        }
    }

    LaunchedEffect(url, webViewRef, requireExplicitLogin) {
        val webView = webViewRef ?: return@LaunchedEffect
        while (isActive && !isSolved) {
            delay(1500)
            if (isSolved || isHandlingDownload || dnsOrLoadError != null) continue

            val currentLoadedUrl = webView.url?.trim().orEmpty().ifBlank { activeUrl }
            var hasZLibSession = tryCaptureZLibCookies(currentLoadedUrl)
            if (requireExplicitLogin) {
                if (!hasZLibSession) {
                    val docCookies = evaluateJsString(webView, "document.cookie")
                    hasZLibSession = tryCaptureZLibCookies(currentLoadedUrl, docCookies)
                }
                if (hasZLibSession) {
                    syncWebViewCookiesToHttpClient(currentLoadedUrl)
                    if (activeUrl != currentLoadedUrl) {
                        syncWebViewCookiesToHttpClient(activeUrl)
                    }
                    isSolved = true
                    latestOnSolved("")
                } else {
                    statusMessage = "Completa el inicio de sesión en $hostLabel…"
                }
                continue
            }

            val readyState = evaluateJsString(webView, "document.readyState")
            if (readyState != "complete") continue

            val title = evaluateJsString(webView, "document.title")
            val bodySnippet = evaluateJsString(
                webView,
                "document.body ? document.body.innerHTML.slice(0, 3000) : ''"
            )

            if (title.isEmpty() && bodySnippet.isEmpty()) continue
            if (isChallengePageActive(title = title, bodySnippet = bodySnippet)) {
                statusMessage = "Completa la verificación en pantalla para continuar…"
                continue
            }

            // Si el usuario está rellenando un formulario de acceso sin modo explícito, tampoco cerramos antes de tiempo.
            val lowerUrl = currentLoadedUrl.lowercase(Locale.ROOT)
            if (lowerUrl.contains("/login") || lowerUrl.contains("/registration")) {
                statusMessage = "Inicia sesión para continuar…"
                continue
            }

            // Esperar un margen breve para que el contenido XHR termine de renderizarse en el DOM.
            statusMessage = "Verificación superada. Capturando resultados…"
            delay(1600)
            if (isSolved || isHandlingDownload) continue

            val settledTitle = evaluateJsString(webView, "document.title")
            val settledSnippet = evaluateJsString(
                webView,
                "document.body ? document.body.innerHTML.slice(0, 3000) : ''"
            )
            if (isChallengePageActive(title = settledTitle, bodySnippet = settledSnippet)) {
                continue
            }

            val html = evaluateJsString(webView, "document.documentElement.outerHTML")
            if (BackgroundChallengeSolver.isUsableHtml(html) &&
                !isChallengePageActive(title = settledTitle, bodySnippet = html.take(4000))
            ) {
                val finalUrl = webView.url?.trim().orEmpty().ifBlank { activeUrl }
                tryCaptureZLibCookies(finalUrl)
                syncWebViewCookiesToHttpClient(url)
                if (activeUrl != url) syncWebViewCookiesToHttpClient(activeUrl)
                if (finalUrl != url) syncWebViewCookiesToHttpClient(finalUrl)
                ChallengeHtmlCache.store(url, html)
                if (activeUrl != url) ChallengeHtmlCache.store(activeUrl, html)
                if (finalUrl != url) ChallengeHtmlCache.store(finalUrl, html)
                isSolved = true
                latestOnSolved(html)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Verificando acceso · $hostLabel",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (candidateUrls.size > 1) {
                        TextButton(
                            onClick = {
                                dnsOrLoadError = null
                                candidateIndex = (candidateIndex + 1) % candidateUrls.size
                                statusMessage = "Probando otro espejo…"
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Otro espejo")
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cerrar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isHandlingDownload || pageProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { if (isHandlingDownload) 0.85f else pageProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { viewContext ->
                            WebView(viewContext).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                @Suppress("DEPRECATION")
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    allowFileAccessFromFileURLs = false
                                    allowUniversalAccessFromFileURLs = false
                                    setGeolocationEnabled(false)
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                        safeBrowsingEnabled = true
                                    }
                                    userAgentString = CHALLENGE_USER_AGENT
                                }
                                val webViewInstance = this
                                CookieManager.getInstance().apply {
                                    setAcceptCookie(true)
                                    setAcceptThirdPartyCookies(webViewInstance, true)
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        pageProgress = newProgress.coerceIn(0, 100)
                                        if (newProgress >= 80) {
                                            isPageLoaded = true
                                        }
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val reqUrl = request?.url?.toString().orEmpty()
                                        return !LibrarySanitizer.isSafeHttpsUrl(reqUrl)
                                    }

                                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                                        pageProgress = 100
                                        isPageLoaded = true
                                        if (!finishedUrl.isNullOrBlank()) {
                                            syncWebViewCookiesToHttpClient(finishedUrl)
                                            tryCaptureZLibCookies(finishedUrl)
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame != true) return
                                        if (error?.errorCode == null) return
                                        val desc = error.description?.toString().orEmpty()
                                        advanceMirrorOrShowError(
                                            reason = "No se pudo resolver o conectar con $hostLabel ($desc).",
                                            fallbackStatus = "DNS del operador bloqueó el acceso web directo"
                                        )
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?
                                    ) {
                                        if (request?.isForMainFrame != true) return
                                        val statusCode = errorResponse?.statusCode ?: return
                                        if (statusCode == 404 || (statusCode in 500..599 && statusCode != 503)) {
                                            advanceMirrorOrShowError(
                                                reason = "El espejo $hostLabel devolvió un error HTTP $statusCode.",
                                                fallbackStatus = "Espejo no disponible (HTTP $statusCode)"
                                            )
                                        }
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?
                                    ) {
                                        handler?.cancel()
                                        advanceMirrorOrShowError(
                                            reason = "Error de certificado SSL en $hostLabel.",
                                            fallbackStatus = "Error SSL en el espejo"
                                        )
                                    }
                                }
                                setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
                                    if (isSolved || isHandlingDownload) return@setDownloadListener
                                    isHandlingDownload = true
                                    statusMessage = "Descargando fichero verificado…"
                                    coroutineScope.launch {
                                        val downloaded = withContext(Dispatchers.IO) {
                                            downloadBinaryFromWebViewListener(
                                                cacheDir = context.cacheDir,
                                                downloadUrl = downloadUrl,
                                                refererUrl = url,
                                                userAgent = userAgent,
                                                contentDisposition = contentDisposition,
                                                mimeType = mimetype
                                            )
                                        }
                                        if (downloaded != null && !isSolved) {
                                            syncWebViewCookiesToHttpClient(url)
                                            syncWebViewCookiesToHttpClient(downloadUrl)
                                            isSolved = true
                                            val callback = latestOnBinaryDownloaded
                                            if (callback != null) {
                                                callback(downloaded.first, downloaded.second)
                                            } else {
                                                latestOnSolved("")
                                            }
                                        } else {
                                            isHandlingDownload = false
                                            statusMessage = "La descarga no devolvió un EPUB o PDF válido."
                                        }
                                    }
                                }
                                if (LibrarySanitizer.isSafeHttpsUrl(activeUrl)) {
                                    loadUrl(activeUrl)
                                } else {
                                    dnsOrLoadError = "URL de verificación no segura bloqueada."
                                }
                                webViewRef = this
                            }
                        }
                    )

                    dnsOrLoadError?.let { loadErr ->
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = loadErr,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "El navegador integrado de Android usa el DNS del sistema. Si tu operador bloquea el dominio, activa DNS privado (dns.quad9.net o 1.1.1.1) en Ajustes de Android o prueba otro espejo de $providerName.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (candidateUrls.size > 1) {
                                        Button(
                                            onClick = {
                                                dnsOrLoadError = null
                                                candidateIndex = (candidateIndex + 1) % candidateUrls.size
                                            }
                                        ) {
                                            Text("Probar otro espejo")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            dnsOrLoadError = null
                                            webViewRef?.loadUrl(activeUrl)
                                        }
                                    ) {
                                        Text("Reintentar")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun evaluateJsString(webView: WebView, script: String): String {
    return suspendCancellableCoroutine { continuation ->
        webView.evaluateJavascript(script) { raw ->
            if (!continuation.isActive) return@evaluateJavascript
            continuation.resume(decodeEvaluatedJsString(raw))
        }
    }
}

private fun decodeEvaluatedJsString(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return ""
    return runCatching {
        when (val parsed = JSONTokener(raw).nextValue()) {
            is String -> parsed
            else -> parsed?.toString().orEmpty()
        }
    }.getOrDefault("")
}

private fun isChallengePageActive(title: String, bodySnippet: String): Boolean {
    val combinedHtml = "<html><head><title>$title</title></head><body>$bodySnippet</body></html>"
    if (HipatiaHttpClient.isCloudflareOrDdosBlock(403, null, combinedHtml)) return true
    if (HipatiaHttpClient.isAntiBotResponse(503, combinedHtml)) return true

    val lower = "$title $bodySnippet".lowercase(Locale.ROOT)
    return lower.contains("diamwall") ||
        lower.contains("c_token") ||
        lower.contains("checking your browser") ||
        lower.contains("just a moment") ||
        lower.contains("ddos-guard") ||
        lower.contains("attention required")
}

private val ZLIB_SSO_DOMAINS: List<String> = listOf(
    "https://singlelogin.re/",
    "https://singlelogin.se/",
    "https://singlelogin.rs/",
    "https://1lib.sk/",
    "https://z-lib.id/",
    "https://z-library.rs/",
    "https://z-library.se/"
)

private fun isAuthorizedZLibCaptureUrl(targetUrl: String, candidateUrls: List<String>): Boolean {
    if (!LibrarySanitizer.isSafeHttpsUrl(targetUrl)) return false
    if (candidateUrls.any { LibrarySanitizer.isSameRegistrableDomain(it, targetUrl) }) {
        return true
    }
    val enabledFallback = SlumCatalogueManager.filterEnabledUrls(
        MirrorService.ZLIBRARY,
        SlumCatalogueManager.ZLIBRARY_EAPI_FALLBACK
    )
    val enabledInstances = SlumCatalogueManager.instances(MirrorService.ZLIBRARY)
        .filter { it.enabled }
        .map { it.url }
    val knownMirrors = enabledFallback +
        SlumCatalogueManager.enabledUrls(MirrorService.ZLIBRARY) +
        enabledInstances +
        ZLIB_SSO_DOMAINS
    return knownMirrors.any { LibrarySanitizer.isSameRegistrableDomain(it, targetUrl) }
}

private fun syncWebViewCookiesToHttpClient(url: String) {
    val httpUrl = url.toHttpUrlOrNull() ?: return
    val cookieManager = CookieManager.getInstance()
    val originUrl = "${httpUrl.scheme}://${httpUrl.host}/"
    val rawHeaders = listOfNotNull(
        runCatching { cookieManager.getCookie(originUrl) }.getOrNull(),
        runCatching { cookieManager.getCookie(url) }.getOrNull()
    ).filter { it.isNotBlank() }
    if (rawHeaders.isNotEmpty()) {
        HipatiaHttpClient.syncWebViewCookies(url, rawHeaders)
    }
}

private fun parseZLibCredentialsFromCookieHeader(rawCookieHeader: String): Pair<String, String>? {
    if (rawCookieHeader.isBlank()) return null
    var userId = ""
    var userKey = ""
    for (pair in rawCookieHeader.split(';')) {
        val idx = pair.indexOf('=')
        if (idx <= 0) continue
        val name = pair.substring(0, idx).trim().lowercase(Locale.ROOT)
        val value = pair.substring(idx + 1).trim()
        when (name) {
            "remix_userid" -> if (value.isNotEmpty()) userId = value
            "remix_userkey" -> if (value.isNotEmpty()) userKey = value
        }
    }
    return if (userId.isNotEmpty() && userKey.isNotEmpty()) userId to userKey else null
}

private fun extractZLibCredentialsFromCookieManager(urls: List<String>): Pair<String, String>? {
    val cookieManager = CookieManager.getInstance()
    runCatching { cookieManager.flush() }
    val headers = mutableListOf<String>()
    for (candidate in urls) {
        val httpUrl = candidate.toHttpUrlOrNull() ?: continue
        val originUrl = "${httpUrl.scheme}://${httpUrl.host}/"
        runCatching { cookieManager.getCookie(candidate) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let(headers::add)
        runCatching { cookieManager.getCookie(originUrl) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let(headers::add)
    }
    return parseZLibCredentialsFromCookieHeader(headers.joinToString("; "))
}

private fun downloadBinaryFromWebViewListener(
    cacheDir: File,
    downloadUrl: String,
    refererUrl: String,
    userAgent: String?,
    contentDisposition: String?,
    mimeType: String?
): Pair<File, String?>? {
    if (!LibrarySanitizer.isSafeHttpsUrl(downloadUrl)) {
        return null
    }
    val tempFile = File(cacheDir, "hipatia_challenge_dl_${System.currentTimeMillis()}.bin")
    var succeeded = false
    return try {
        val sameOriginWithReferer = LibrarySanitizer.isSameRegistrableDomain(downloadUrl, refererUrl)
        val cookieHeader = runCatching {
            val manager = CookieManager.getInstance()
            manager.getCookie(downloadUrl)
                ?: if (sameOriginWithReferer) manager.getCookie(refererUrl) else null
        }.getOrNull().orEmpty()

        val headers = buildMap {
            if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader)
            if (sameOriginWithReferer && refererUrl.isNotBlank()) put("Referer", refererUrl)
            if (!userAgent.isNullOrBlank()) put("User-Agent", userAgent)
        }

        HipatiaHttpClient.executeBinaryStream(
            url = downloadUrl,
            connectTimeoutMs = 10_000,
            readTimeoutMs = 30_000,
            extraHeaders = headers
        ).use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            var totalBytes = 0L
            val header = ByteArray(5)
            var headerLen = 0

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        if (headerLen < header.size) {
                            val toCopy = minOf(header.size - headerLen, read)
                            System.arraycopy(buffer, 0, header, headerLen, toCopy)
                            headerLen += toCopy
                        }
                        totalBytes += read
                        if (totalBytes > 48_000_000L) {
                            return null
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes < 5_000L || !LocalBookStorageManager.isValidEpubOrPdfHeader(header, headerLen)) {
                return null
            }

            val isPdfMagic = headerLen >= 5 &&
                header[0] == 0x25.toByte() &&
                header[1] == 0x50.toByte() &&
                header[2] == 0x44.toByte() &&
                header[3] == 0x46.toByte() &&
                header[4] == 0x2D.toByte()
            if (!isPdfMagic && !LocalBookStorageManager.isValidEpubArchive(tempFile)) {
                return null
            }
            val hint = when {
                isPdfMagic -> "PDF"
                mimeType?.contains("pdf", ignoreCase = true) == true -> "PDF"
                contentDisposition?.contains(".pdf", ignoreCase = true) == true -> "PDF"
                else -> "EPUB"
            }
            succeeded = true
            tempFile to hint
        }
    } catch (_: Exception) {
        null
    } finally {
        if (!succeeded && tempFile.exists()) {
            runCatching { tempFile.delete() }
        }
    }
}
