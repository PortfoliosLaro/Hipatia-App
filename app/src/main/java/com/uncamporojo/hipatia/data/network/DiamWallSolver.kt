package com.uncamporojo.hipatia.data.network

import com.uncamporojo.hipatia.data.catalog.MirrorService
import com.uncamporojo.hipatia.data.catalog.SlumCatalogueManager
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * Resuelve en Kotlin puro (sin WebView) la puerta anti-bot DiamWall (HTTP 307/503) de Z-Library.
 *
 * Replica el comportamiento exacto de `DiamWallSolver` y `_followDiamWallRedirect` / `_passDiamWall`
 * de OpenLibExtended:
 * - Detecta bloqueos definitivos (`517` o `"Access Denied | DiamWall"`).
 * - Sigue redirecciones 307 al mismo origen conservando cookies (`__diamwall`, `dwid`) y query params.
 * - Extrae la semilla hexadecimal de 40 caracteres (`'([0-9a-fA-F]{40})'\s*,\s*'c_token='`).
 * - Calcula `n1 = int(seed[0], 16)` e incrementa `i` hasta que `SHA1(seed + i)` tenga
 *   `digest[n1] == 0xB0` y `digest[n1 + 1] == 0x0B`.
 * - Almacena las cookies `c_token = "$seed$i"` y `c_time` en [HipatiaHttpClient] y reintenta.
 */
object DiamWallSolver {

    const val MAX_ITERATIONS = 5_000_000
    private const val COOKIE_TTL_MS = 60L * 60L * 1000L

    private val seedPattern = Regex(
        """'([0-9a-fA-F]{40})'\s*,\s*'c_token='""",
        RegexOption.IGNORE_CASE
    )

    private val blockMarkers = listOf(
        "access denied | diamwall",
        "unusual traffic from your computer network"
    )

    fun looksLikeChallenge(statusCode: Int, html: String): Boolean {
        if (statusCode == 503) return true
        val lower = html.lowercase(Locale.ROOT)
        return lower.contains("checking your browser") &&
            seedPattern.containsMatchIn(lower) &&
            lower.contains("c_token=")
    }

    fun looksLikeBlock(statusCode: Int, html: String): Boolean {
        if (statusCode == 517) return true
        val lower = html.lowercase(Locale.ROOT)
        return blockMarkers.any { lower.contains(it) }
    }

    fun extractSeed(html: String): String? = seedPattern.find(html)?.groupValues?.get(1)

    /**
     * Resuelve el PoW de DiamWall de forma síncrona.
     * Devuelve `Pair(c_token, c_time)` o `null` si no hay semilla válida o se agota [MAX_ITERATIONS].
     */
    fun solveSync(html: String): Pair<String, String>? {
        val seed = extractSeed(html) ?: return null
        val n1 = seed[0].digitToIntOrNull(16) ?: return null
        if (n1 < 0 || n1 + 1 >= 20) return null

        val digest = MessageDigest.getInstance("SHA-1")
        val seedBytes = seed.toByteArray(StandardCharsets.UTF_8)
        val startNs = System.nanoTime()

        for (i in 0..MAX_ITERATIONS) {
            digest.reset()
            digest.update(seedBytes)
            digest.update(i.toString().toByteArray(StandardCharsets.UTF_8))
            val bytes = digest.digest()
            if (bytes[n1] == 0xB0.toByte() && bytes[n1 + 1] == 0x0B.toByte()) {
                val elapsedSeconds = (System.nanoTime() - startNs) / 1_000_000_000.0
                val cToken = "$seed$i"
                val cTime = String.format(Locale.US, "%.3f", elapsedSeconds)
                return cToken to cTime
            }
        }
        return null
    }

    /**
     * Resuelve el reto contenido en [challengeHtml] y guarda las cookies `c_token` y `c_time` para [url].
     * Devuelve la cabecera `Cookie` lista para reenviar o `null` si no se pudo resolver.
     */
    fun solveAndStoreCookies(url: String, challengeHtml: String): String? {
        val httpUrl = url.toHttpUrlOrNull() ?: return null
        val (cToken, cTime) = solveSync(challengeHtml) ?: return null
        val expires = System.currentTimeMillis() + COOKIE_TTL_MS

        fun buildCookie(name: String, value: String) = Cookie.Builder()
            .name(name)
            .value(value)
            .hostOnlyDomain(httpUrl.host)
            .path("/")
            .expiresAt(expires)
            .secure()
            .build()

        HipatiaHttpClient.saveCookiesForUrl(
            url,
            listOf(buildCookie("c_token", cToken), buildCookie("c_time", cTime))
        )
        return "c_token=$cToken; c_time=$cTime"
    }

    /**
     * Ejecuta GET siguiendo manualmente redirecciones 301/302/307/308 HTTPS (hasta 4 saltos)
     * para evitar bucles en OkHttp cuando DiamWall redirige a la misma URL con `__diamwall`
     * o entre subdominios (`z-lib.gl` -> `es.z-lib.gl`), conservando la query original si falta.
     * Devuelve `Pair(finalUrl, response)`.
     */
    fun executeWithDiamWallRedirect(
        url: String,
        connectTimeoutMs: Int = 5000,
        readTimeoutMs: Int = 12_000,
        maxChars: Int = 450_000,
        extraHeaders: Map<String, String> = emptyMap()
    ): Pair<String, HttpFetchResult> {
        var currentUrl = url
        var response = HipatiaHttpClient.executeGet(
            url = currentUrl,
            connectTimeoutMs = connectTimeoutMs,
            readTimeoutMs = readTimeoutMs,
            maxChars = maxChars,
            extraHeaders = extraHeaders,
            followRedirects = false
        )

        for (hop in 0 until 4) {
            val status = response.statusCode
            if (status !in 300..399) break
            val location = response.locationHeader?.takeIf { it.isNotBlank() } ?: break
            val fromUri = runCatching { URI(currentUrl) }.getOrNull() ?: break
            val toUri = runCatching { fromUri.resolve(location) }.getOrNull() ?: break
            if (!toUri.scheme.equals("https", ignoreCase = true) || toUri.host.isNullOrBlank()) {
                break
            }

            // DiamWall suele omitir los parámetros de búsqueda en el 307; conservarlos si faltan.
            val nextUrl = if (toUri.rawQuery.isNullOrEmpty() && !fromUri.rawQuery.isNullOrEmpty()) {
                URI(
                    toUri.scheme,
                    toUri.rawAuthority,
                    toUri.rawPath,
                    fromUri.rawQuery,
                    toUri.rawFragment
                ).toString()
            } else {
                toUri.toString()
            }

            if (!isAllowedDiamWallRedirectTarget(currentUrl, nextUrl)) {
                break
            }

            currentUrl = nextUrl
            response = HipatiaHttpClient.executeGet(
                url = currentUrl,
                connectTimeoutMs = connectTimeoutMs,
                readTimeoutMs = readTimeoutMs,
                maxChars = maxChars,
                extraHeaders = extraHeaders,
                followRedirects = false
            )
        }
        return currentUrl to response
    }

    private fun isAllowedDiamWallRedirectTarget(currentUrl: String, nextUrl: String): Boolean {
        if (!LibrarySanitizer.isSafeHttpsUrl(nextUrl)) return false
        if (LibrarySanitizer.isSameRegistrableDomain(currentUrl, nextUrl)) return true
        val targetHost = nextUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT) ?: return false
        val knownZLibHosts = (
            SlumCatalogueManager.ZLIBRARY_EAPI_FALLBACK +
                SlumCatalogueManager.enabledUrls(MirrorService.ZLIBRARY)
            ).mapNotNull { it.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT) }
        return knownZLibHosts.any { known ->
            targetHost == known || LibrarySanitizer.isSameRegistrableDomain(targetHost, known)
        }
    }

    /**
     * Ejecuta GET gestionando redirecciones 307/302 y resolviendo hasta dos retos PoW 503 de DiamWall
     * sobre la URL final tras redirección.
     */
    fun executeWithDiamWall(
        url: String,
        connectTimeoutMs: Int = 5000,
        readTimeoutMs: Int = 12_000,
        maxChars: Int = 450_000
    ): HttpFetchResult {
        var (finalUrl, response) = executeWithDiamWallRedirect(url, connectTimeoutMs, readTimeoutMs, maxChars)
        if (looksLikeBlock(response.statusCode, response.body.orEmpty())) {
            return response
        }
        if (looksLikeChallenge(response.statusCode, response.body.orEmpty())) {
            solveAndStoreCookies(finalUrl, response.body.orEmpty()) ?: return response
            val retryHeaders = mapOf("Referer" to finalUrl)
            val second = executeWithDiamWallRedirect(finalUrl, connectTimeoutMs, readTimeoutMs, maxChars, retryHeaders)
            finalUrl = second.first
            response = second.second
            if (looksLikeChallenge(response.statusCode, response.body.orEmpty())) {
                if (solveAndStoreCookies(finalUrl, response.body.orEmpty()) != null) {
                    response = executeWithDiamWallRedirect(
                        finalUrl,
                        connectTimeoutMs,
                        readTimeoutMs,
                        maxChars,
                        mapOf("Referer" to finalUrl)
                    ).second
                }
            }
        }
        return response
    }
}
