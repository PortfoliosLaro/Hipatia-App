package com.uncamporojo.hipatia.data.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Resultado tipado de una petición HTTP de texto/JSON/HTML.
 *
 * @property statusCode Código HTTP de respuesta (`0` si falló la conexión antes de recibir respuesta).
 * @property body Cuerpo de la respuesta acotado al límite máximo de caracteres, o `null` si no hubo cuerpo.
 * @property isAntiBotChallenge Indica si la respuesta corresponde a un reto anti-bot (Cloudflare / DDoS-Guard).
 * @property locationHeader Valor de la cabecera `Location` cuando el servidor devuelve una redirección.
 * @property cfMitigatedHeader Valor de la cabecera `cf-mitigated` devuelta por Cloudflare, si existe.
 */
data class HttpFetchResult(
    val statusCode: Int,
    val body: String?,
    val isAntiBotChallenge: Boolean = false,
    val locationHeader: String? = null,
    val cfMitigatedHeader: String? = null
)

/**
 * Cliente HTTP compartido para Hipatia basado en OkHttp.
 *
 * Incluye:
 * - [CookieJar] persistente en memoria ([ConcurrentHashMap]) con respaldo JSON opcional en disco.
 * - Resolución DNS-over-HTTPS (DoH) en cadena: Quad9 (`9.9.9.9`) -> Cloudflare (`1.1.1.1`) -> [Dns.SYSTEM].
 * - Peticiones GET de texto, POST `application/x-www-form-urlencoded` y streaming binario.
 * - Detección explícita de desafíos y bloqueos anti-bot (Cloudflare / DDoS-Guard).
 */
object HipatiaHttpClient {

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0 Safari/537.36"
    private const val COOKIE_FILE_NAME = "hipatia_cookies.json"
    private const val DOH_QUAD9_URL = "https://dns.quad9.net/dns-query"
    private const val DOH_CLOUDFLARE_URL = "https://1.1.1.1/dns-query"

    private val antiBotMarkers = listOf(
        "ddos-guard",
        "cf-browser-verification",
        "just a moment...",
        "checking your browser",
        "attention required! | cloudflare",
        "cf-chl-bypass",
        "enable javascript and cookies to continue",
        "_cf_chl_opt"
    )

    private val cloudflareOrDdosTitles = listOf(
        "just a moment",
        "ddos-guard",
        "checking your browser",
        "attention required"
    )

    private val cloudflareOrDdosMarkers = listOf(
        "cf-browser-verification",
        "cf-challenge-running",
        "/cdn-cgi/challenge-platform/",
        "check.ddos-guard.net",
        "data-ddg-origin",
        "__ddg",
        "_cf_chl_opt",
        "cf-chl-bypass",
        "__cf_chl_tk",
        "cf_chl_prog",
        "just a moment...",
        "checking your browser",
        "enable javascript and cookies",
        "needs to review the security of your connection",
        "verifying you are human",
        "browser check",
        "security check",
        "verify you are human",
        "ddos-guard",
        "ddos guard",
        "ddos protection by",
        "attention required",
        "turnstile",
        "ray id:",
        "please complete the security check"
    )

    private val titleRegex = Regex("<title[^>]*>([^<]*)</title>", RegexOption.IGNORE_CASE)

    private val cookieJar = PersistentCookieJar()

    private val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val dohDns: Dns by lazy {
        val bootstrapClient = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()

        val quad9Doh = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(DOH_QUAD9_URL.toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("9.9.9.9"),
                InetAddress.getByName("149.112.112.112")
            )
            .build()

        val cloudflareDoh = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(DOH_CLOUDFLARE_URL.toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1")
            )
            .build()

        FallbackDohDns(listOf(quad9Doh, cloudflareDoh))
    }

    private val dohClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .dns(dohDns)
            .build()
    }

    private val systemDnsClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .dns(Dns.SYSTEM)
            .build()
    }

    /**
     * Inicializa el almacenamiento persistente de cookies en el directorio privado de la app.
     * Es seguro no invocarlo en pruebas unitarias JVM (en ese caso las cookies viven solo en memoria).
     */
    fun init(context: Context) {
        val appContext = context.applicationContext ?: context
        val targetFile = File(appContext.filesDir, COOKIE_FILE_NAME)
        cookieJar.attachStorageFile(targetFile)
    }

    /**
     * Devuelve una instancia compartida de [OkHttpClient].
     *
     * @param enableDoh Si es `true`, utiliza DoH en cadena (Quad9 -> Cloudflare) con fallback automático a [Dns.SYSTEM].
     */
    fun getClient(enableDoh: Boolean = true): OkHttpClient {
        return if (enableDoh) dohClient else systemDnsClient
    }

    /**
     * Evalúa si una respuesta HTTP corresponde a un bloqueo o reto anti-bot clásico (DDoS-Guard / Cloudflare)
     * sobre códigos HTTP 403/503.
     */
    fun isAntiBotResponse(statusCode: Int, body: String?): Boolean {
        if (statusCode != 403 && statusCode != 503) return false
        if (body.isNullOrBlank()) return false
        val lowerBody = body.lowercase()
        return antiBotMarkers.any { marker -> lowerBody.contains(marker) }
    }

    /**
     * Detecta bloqueos o retos de Cloudflare / DDoS-Guard siguiendo el patrón de `AnnasArchieve` y `WelibProvider`:
     * - Cabecera `cf-mitigated` igual a `"challenge"`.
     * - Códigos de error propios de Cloudflare (`520..524`).
     * - Códigos HTTP `403`, `429` o `503` acompañados de título o marcadores conocidos en el cuerpo.
     */
    fun isCloudflareOrDdosBlock(
        statusCode: Int,
        cfMitigated: String?,
        body: String?
    ): Boolean {
        if (cfMitigated?.trim()?.equals("challenge", ignoreCase = true) == true) {
            return true
        }
        if (statusCode in 520..524) {
            return true
        }
        if (statusCode != 403 && statusCode != 429 && statusCode != 503) {
            return false
        }
        if (body.isNullOrBlank()) return false

        val lowerBody = body.lowercase()
        val title = titleRegex.find(lowerBody)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (cloudflareOrDdosTitles.any { title.startsWith(it) }) {
            return true
        }
        return cloudflareOrDdosMarkers.any { marker -> lowerBody.contains(marker) }
    }

    /**
     * Ejecuta una petición HTTP GET síncrona para contenido de texto/JSON/HTML con límites de tiempo y tamaño.
     *
     * @param extraHeaders Cabeceras adicionales que se aplican sobre las cabeceras por defecto.
     * @param followRedirects Controla si OkHttp debe seguir redirecciones HTTP/HTTPS automáticamente.
     */
    fun executeGet(
        url: String,
        connectTimeoutMs: Int = 4500,
        readTimeoutMs: Int = 7000,
        maxChars: Int = 400_000,
        extraHeaders: Map<String, String> = emptyMap(),
        followRedirects: Boolean = true,
        enableDoh: Boolean = true
    ): HttpFetchResult {
        val httpUrl = url.toHttpUrlOrNull()?.takeIf { it.isHttps }
            ?: return HttpFetchResult(statusCode = 0, body = null, isAntiBotChallenge = false)

        val requestBuilder = Request.Builder()
            .url(httpUrl)
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-ES,es;q=0.9,en-US;q=0.8,en;q=0.7")

        applyExtraHeaders(requestBuilder, extraHeaders)

        val client = getClient(enableDoh = enableDoh).newBuilder()
            .connectTimeout(connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .followRedirects(followRedirects)
            .followSslRedirects(followRedirects)
            .build()

        return try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val bodyText = response.body?.let { readBoundedText(it.charStream(), maxChars) }
                val cfMitigated = response.header("cf-mitigated")
                val isChallenge = isAntiBotResponse(response.code, bodyText) ||
                    isCloudflareOrDdosBlock(response.code, cfMitigated, bodyText)
                HttpFetchResult(
                    statusCode = response.code,
                    body = bodyText,
                    isAntiBotChallenge = isChallenge,
                    locationHeader = response.header("Location"),
                    cfMitigatedHeader = cfMitigated
                )
            }
        } catch (_: Exception) {
            HttpFetchResult(statusCode = 0, body = null, isAntiBotChallenge = false)
        }
    }

    /**
     * Ejecuta una petición HTTP POST con cuerpo `application/x-www-form-urlencoded` usando DoH.
     *
     * Por defecto [followRedirects] es `false` para detectar redirecciones anti-bot (como `307 DiamWall`)
     * sin entrar en bucles.
     */
    fun executePostForm(
        url: String,
        formParams: List<Pair<String, String>>,
        extraHeaders: Map<String, String> = emptyMap(),
        connectTimeoutMs: Int = 5500,
        readTimeoutMs: Int = 9000,
        maxChars: Int = 400_000,
        followRedirects: Boolean = false
    ): HttpFetchResult {
        val httpUrl = url.toHttpUrlOrNull()?.takeIf { it.isHttps }
            ?: return HttpFetchResult(statusCode = 0, body = null, isAntiBotChallenge = false)

        val formBuilder = FormBody.Builder()
        for ((key, value) in formParams) {
            formBuilder.add(key, value)
        }

        val requestBuilder = Request.Builder()
            .url(httpUrl)
            .post(formBuilder.build())
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "es-ES,es;q=0.9,en-US;q=0.8,en;q=0.7")

        applyExtraHeaders(requestBuilder, extraHeaders)

        val client = getClient(enableDoh = true).newBuilder()
            .connectTimeout(connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .followRedirects(followRedirects)
            .followSslRedirects(followRedirects)
            .build()

        return try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val bodyText = response.body?.let { readBoundedText(it.charStream(), maxChars) }
                val cfMitigated = response.header("cf-mitigated")
                val isChallenge = isAntiBotResponse(response.code, bodyText) ||
                    isCloudflareOrDdosBlock(response.code, cfMitigated, bodyText)
                HttpFetchResult(
                    statusCode = response.code,
                    body = bodyText,
                    isAntiBotChallenge = isChallenge,
                    locationHeader = response.header("Location"),
                    cfMitigatedHeader = cfMitigated
                )
            }
        } catch (_: Exception) {
            HttpFetchResult(statusCode = 0, body = null, isAntiBotChallenge = false)
        }
    }

    /**
     * Ejecuta una petición HTTP GET síncrona devolviendo el [Response] abierto para lectura en streaming binario.
     * El llamador es responsable de cerrar la respuesta (`response.use { ... }`).
     */
    @Throws(IOException::class)
    fun executeBinaryStream(
        url: String,
        connectTimeoutMs: Int = 7000,
        readTimeoutMs: Int = 20000,
        extraHeaders: Map<String, String> = emptyMap()
    ): Response {
        val httpUrl = url.toHttpUrlOrNull()?.takeIf { LibrarySanitizer.isSafeHttpsUrl(it.toString()) }
            ?: throw IOException("Solo se permiten descargas seguras HTTPS.")

        val requestBuilder = Request.Builder()
            .url(httpUrl)
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")

        applyExtraHeaders(requestBuilder, extraHeaders)

        val initialHost = httpUrl.host
        val client = getClient(enableDoh = true).newBuilder()
            .connectTimeout(connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .addNetworkInterceptor { chain ->
                val req = chain.request()
                val reqUrl = req.url.toString()
                if (!LibrarySanitizer.isSafeHttpsUrl(reqUrl)) {
                    throw IOException("Redirección bloqueada hacia destino no seguro.")
                }
                val finalRequest = if (!req.url.host.equals(initialHost, ignoreCase = true)) {
                    req.newBuilder()
                        .removeHeader("Cookie")
                        .removeHeader("remix-userid")
                        .removeHeader("remix-userkey")
                        .removeHeader("Authorization")
                        .build()
                } else {
                    req
                }
                chain.proceed(finalRequest)
            }
            .build()

        return client.newCall(requestBuilder.build()).execute()
    }

    /**
     * Sincroniza cookies crudas obtenidas de `CookieManager` (que carecen de atributos)
     * forzando `Secure` cuando la URL es HTTPS, deduplicando por nombre y acotando su TTL a 24 h.
     */
    internal fun syncWebViewCookies(url: String, rawCookieHeaders: List<String>) {
        val httpUrl = url.toHttpUrlOrNull()?.takeIf { LibrarySanitizer.isSafeHttpsUrl(it.toString()) } ?: return
        val ttlExpiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
        val dedupedByName = LinkedHashMap<String, String>()

        for (header in rawCookieHeaders) {
            for (pair in header.split(';')) {
                val trimmed = pair.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx <= 0) continue
                val name = trimmed.substring(0, eqIdx).trim()
                val value = trimmed.substring(eqIdx + 1).trim()
                if (name.isNotEmpty()) {
                    dedupedByName[name] = value
                }
            }
        }
        if (dedupedByName.isEmpty()) return

        val cookies = dedupedByName.mapNotNull { (name, value) ->
            runCatching {
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .hostOnlyDomain(httpUrl.host)
                    .path("/")
                    .expiresAt(ttlExpiresAt)
                    .apply { if (httpUrl.isHttps) secure() }
                    .build()
            }.getOrNull()
        }
        if (cookies.isNotEmpty()) {
            saveCookiesForUrl(url, cookies)
        }
    }

    /**
     * Devuelve las cookies vigentes que OkHttp enviaría para la URL indicada.
     * Útil para inspección y pruebas unitarias.
     */
    internal fun getCookiesForUrl(url: String): List<Cookie> {
        val httpUrl = url.toHttpUrlOrNull() ?: return emptyList()
        return cookieJar.loadForRequest(httpUrl)
    }

    /**
     * Almacena cookies manualmente para una URL dada. Útil en pruebas unitarias.
     */
    internal fun saveCookiesForUrl(url: String, cookies: List<Cookie>) {
        val httpUrl = url.toHttpUrlOrNull() ?: return
        cookieJar.saveFromResponse(httpUrl, cookies)
    }

    /**
     * Limpia todas las cookies en memoria y en el archivo persistido si existe.
     */
    internal fun clearCookies() {
        cookieJar.clear()
    }

    private fun applyExtraHeaders(
        requestBuilder: Request.Builder,
        extraHeaders: Map<String, String>
    ) {
        for ((key, value) in extraHeaders) {
            val cleanKey = key.trim()
            if (cleanKey.isNotEmpty()) {
                requestBuilder.header(cleanKey, value)
            }
        }
    }

    private fun readBoundedText(reader: java.io.Reader, maxChars: Int): String {
        if (maxChars <= 0) return ""
        val sb = StringBuilder()
        val buffer = CharArray(8192)
        reader.use { r ->
            while (sb.length < maxChars) {
                val remaining = maxChars - sb.length
                val read = r.read(buffer, 0, minOf(buffer.size, remaining))
                if (read == -1) break
                sb.append(buffer, 0, read)
            }
        }
        return sb.toString()
    }

    /**
     * Resolvedor DNS en cascada: intenta los servidores DoH en orden (Quad9 -> Cloudflare)
     * y recurre automáticamente a [Dns.SYSTEM] si todos fallan o devuelven una lista vacía.
     */
    private class FallbackDohDns(
        private val dohResolvers: List<Dns>
    ) : Dns {
        @Volatile
        private var dohCooldownUntilMs: Long = 0L

        override fun lookup(hostname: String): List<InetAddress> {
            val now = System.currentTimeMillis()
            if (now >= dohCooldownUntilMs) {
                for (resolver in dohResolvers) {
                    try {
                        val addresses = resolver.lookup(hostname)
                        if (addresses.isNotEmpty()) {
                            return addresses
                        }
                    } catch (_: Exception) {
                        // Continuar con el siguiente proveedor DoH o con Dns.SYSTEM.
                    }
                }
                dohCooldownUntilMs = now + 60_000L
            }
            return Dns.SYSTEM.lookup(hostname)
        }
    }

    /**
     * Almacén de cookies en memoria respaldado por [ConcurrentHashMap] y persistencia JSON opcional.
     */
    private class PersistentCookieJar : CookieJar {
        private val store = ConcurrentHashMap<String, MutableList<Cookie>>()
        private val fileLock = Any()

        @Volatile
        private var storageFile: File? = null

        fun attachStorageFile(file: File) {
            synchronized(fileLock) {
                storageFile = file
                loadFromDiskLocked(file)
            }
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            val now = System.currentTimeMillis()
            val key = url.host.lowercase()

            for (existingList in store.values) {
                synchronized(existingList) {
                    for (incoming in cookies) {
                        existingList.removeAll {
                            it.name == incoming.name &&
                                it.domain.equals(incoming.domain, ignoreCase = true) &&
                                it.path == incoming.path
                        }
                    }
                }
            }

            store.compute(key) { _, existing ->
                val list = existing?.toMutableList() ?: mutableListOf()
                for (incoming in cookies) {
                    list.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                    if (incoming.expiresAt > now) {
                        list.add(incoming)
                    }
                }
                list.removeAll { it.expiresAt <= now }
                if (list.isEmpty()) null else list
            }

            persistToDisk()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val matching = mutableListOf<Cookie>()
            var expiredRemoved = false

            for ((hostKey, list) in store.entries) {
                val active = mutableListOf<Cookie>()
                synchronized(list) {
                    val iterator = list.iterator()
                    while (iterator.hasNext()) {
                        val cookie = iterator.next()
                        if (cookie.expiresAt <= now) {
                            iterator.remove()
                            expiredRemoved = true
                        } else {
                            active.add(cookie)
                        }
                    }
                }
                if (active.isEmpty()) {
                    store.remove(hostKey)
                } else {
                    for (cookie in active) {
                        if (cookie.matches(url)) {
                            matching.add(cookie)
                        }
                    }
                }
            }

            if (expiredRemoved) {
                persistToDisk()
            }
            return matching
        }

        fun clear() {
            store.clear()
            synchronized(fileLock) {
                runCatching { storageFile?.delete() }
            }
        }

        private fun persistToDisk() {
            val file = storageFile ?: return
            synchronized(fileLock) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val root = JSONObject()
                    for ((host, cookies) in store.entries) {
                        val array = JSONArray()
                        synchronized(cookies) {
                            for (cookie in cookies) {
                                if (cookie.expiresAt <= now) continue
                                val item = JSONObject()
                                    .put("name", cookie.name)
                                    .put("value", cookie.value)
                                    .put("expiresAt", cookie.expiresAt)
                                    .put("domain", cookie.domain)
                                    .put("path", cookie.path)
                                    .put("secure", cookie.secure)
                                    .put("httpOnly", cookie.httpOnly)
                                    .put("hostOnly", cookie.hostOnly)
                                array.put(item)
                            }
                        }
                        if (array.length() > 0) {
                            root.put(host, array)
                        }
                    }
                    file.parentFile?.mkdirs()
                    val encrypted = HipatiaKeystoreCrypto.encrypt(root.toString())
                    file.writeText(encrypted, StandardCharsets.UTF_8)
                }
            }
        }

        private fun loadFromDiskLocked(file: File) {
            runCatching {
                if (!file.exists()) return
                val rawStored = file.readText(StandardCharsets.UTF_8)
                if (rawStored.isBlank()) return
                val wasLegacyPlaintext = !HipatiaKeystoreCrypto.isEncrypted(rawStored)
                val raw = HipatiaKeystoreCrypto.decrypt(rawStored) ?: return
                if (raw.isBlank()) return
                val root = JSONObject(raw)
                val now = System.currentTimeMillis()
                val keys = root.keys()
                while (keys.hasNext()) {
                    val host = keys.next()
                    val array = root.optJSONArray(host) ?: continue
                    val loaded = mutableListOf<Cookie>()
                    for (i in 0 until array.length()) {
                        runCatching {
                            val obj = array.optJSONObject(i) ?: return@runCatching
                            val expiresAt = obj.optLong("expiresAt", 0L)
                            if (expiresAt <= now) return@runCatching
                            val domain = obj.optString("domain", "").ifBlank { return@runCatching }
                            val name = obj.optString("name", "").ifBlank { return@runCatching }
                            val value = obj.optString("value", "")
                            val path = obj.optString("path", "/")
                            val builder = Cookie.Builder()
                                .name(name)
                                .value(value)
                                .expiresAt(expiresAt)
                                .path(path)
                            if (obj.optBoolean("hostOnly", false)) {
                                builder.hostOnlyDomain(domain)
                            } else {
                                builder.domain(domain)
                            }
                            if (obj.optBoolean("secure", false)) builder.secure()
                            if (obj.optBoolean("httpOnly", false)) builder.httpOnly()
                            loaded.add(builder.build())
                        }
                    }
                    if (loaded.isNotEmpty()) {
                        store[host] = loaded
                    }
                }
                if (wasLegacyPlaintext && store.isNotEmpty()) {
                    persistToDisk()
                }
            }
        }
    }
}

/**
 * Cifrado autenticado AES-256-GCM respaldado por Android Keystore, con clave efímera en memoria
 * como respaldo seguro cuando se ejecuta en pruebas unitarias JVM sin AndroidKeyStore.
 */
internal object HipatiaKeystoreCrypto {
    private const val ENC_PREFIX = "enc_v1:"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "hipatia_aes_gcm_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var jvmFallbackKey: SecretKey? = null

    fun isEncrypted(value: String): Boolean = value.startsWith(ENC_PREFIX)

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val key = getOrCreateKey() ?: return plaintext
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + encryptedBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encryptedBytes, 0, combined, iv.size, encryptedBytes.size)
            ENC_PREFIX + Base64.getEncoder().encodeToString(combined)
        }.getOrDefault(plaintext)
    }

    fun decrypt(stored: String): String? {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val key = getOrCreateKey() ?: return null
        return runCatching {
            val payload = Base64.getDecoder().decode(stored.removePrefix(ENC_PREFIX))
            if (payload.size <= GCM_IV_BYTES) return null
            val iv = payload.copyOfRange(0, GCM_IV_BYTES)
            val cipherText = payload.copyOfRange(GCM_IV_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey? {
        val androidKeyStore = runCatching {
            KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        }.getOrNull()

        if (androidKeyStore != null) {
            runCatching {
                val existing = androidKeyStore.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) return existing
                val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                return keyGenerator.generateKey()
            }
        }

        // Respaldo únicamente para entorno JVM de pruebas unitarias sin AndroidKeyStore.
        return jvmFallbackKey ?: runCatching {
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { jvmFallbackKey = it }
        }.getOrNull()
    }
}
