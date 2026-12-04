package com.uncamporojo.hipatia.data.catalog

import com.uncamporojo.hipatia.data.network.DiamWallSolver
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import com.uncamporojo.hipatia.data.network.HttpFetchResult
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookUiModel
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Sesión autenticada de un usuario en Z-Library mediante su eAPI.
 *
 * @property userId Identificador numérico/cadena del usuario (`remix_userid`).
 * @property userKey Clave de sesión emitida por el servidor (`remix_userkey`).
 * @property email Correo electrónico asociado a la cuenta (informativo).
 * @property downloadsToday Descargas consumidas hoy en la cuenta.
 * @property downloadsLimit Límite diario de descargas de la cuenta.
 */
data class ZLibrarySession(
    val userId: String,
    val userKey: String,
    val email: String = "",
    val downloadsToday: Int = 0,
    val downloadsLimit: Int = 0
)

/**
 * Resolución final de descarga de un libro en Z-Library (`/eapi/book/{id}/{hash}/file`).
 *
 * @property downloadUrl URL directa al archivo binario descargable.
 * @property extension Extensión reportada por el servidor (p. ej. `epub`, `pdf`).
 * @property fileName Nombre sugerido del archivo si el servidor lo proporciona.
 */
data class ZLibraryDownloadResolution(
    val downloadUrl: String,
    val extension: String?,
    val fileName: String?
)

/**
 * Metadatos detallados de un libro obtenidos desde `GET /eapi/book/{id}/{hash}`.
 */
data class ZLibraryBookDetail(
    val title: String,
    val author: String?,
    val synopsis: String?,
    val genre: String?,
    val pages: Int,
    val coverUrl: String?,
    val languageLabel: String?
)

/**
 * Cliente para la eAPI oficial de Z-Library sobre [HipatiaHttpClient] (OkHttp + DoH).
 *
 * Todas las llamadas usan `followRedirects = false` para detectar redirecciones anti-bot
 * (como `307 DiamWall`) sin caer en bucles, y rotan automáticamente por los espejos activos
 * gestionados por [SlumCatalogueManager].
 */
object ZLibraryEapiClient {

    const val SOURCE_LABEL: String = "Z-Library"
    private const val ZLIB_URI_PREFIX = "zlibrary://book/"

    /**
     * Construye las cabeceras de autenticación exigidas por los endpoints protegidos de eAPI.
     */
    fun buildAuthHeaders(session: ZLibrarySession): Map<String, String> {
        return mapOf(
            "Cookie" to "remix_userid=${session.userId}; remix_userkey=${session.userKey}",
            "remix-userid" to session.userId,
            "remix-userkey" to session.userKey
        )
    }

    /**
     * Construye el identificador interno de enlace diferido para un libro de Z-Library.
     */
    fun buildBookUri(bookId: String, hash: String): String {
        return "$ZLIB_URI_PREFIX${bookId.trim()}/${hash.trim()}"
    }

    /**
     * Extrae el par `(bookId, hash)` desde una URI interna `zlibrary://book/{id}/{hash}`.
     */
    fun parseBookUri(uri: String): Pair<String, String>? {
        val trimmed = uri.trim()
        if (!trimmed.startsWith(ZLIB_URI_PREFIX, ignoreCase = true)) return null
        val rest = trimmed.substring(ZLIB_URI_PREFIX.length)
        val parts = rest.split("/").filter { it.isNotBlank() }
        if (parts.size < 2) return null
        return parts[0] to parts[1]
    }

    /**
     * Inicia sesión en Z-Library mediante `POST /eapi/user/login`.
     *
     * Nunca almacena la contraseña; únicamente devuelve los tokens de sesión (`userId`, `userKey`)
     * y el estado de cuota diaria.
     */
    fun login(email: String, password: String): Result<ZLibrarySession> {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Introduce correo y contraseña de Z-Library."))
        }

        val formParams = listOf(
            "email" to cleanEmail,
            "password" to password
        )

        var lastError = "No se pudo conectar con ningún espejo de Z-Library."
        for (mirror in resolveActiveMirrors()) {
            val baseUrl = mirror.trimEnd('/')
            val loginUrl = "$baseUrl/eapi/user/login"
            val response = executeWithDiamWallRetry(baseUrl, loginUrl, allowFollowRedirectOnRetry = false) { follow ->
                HipatiaHttpClient.executePostForm(
                    url = loginUrl,
                    formParams = formParams,
                    connectTimeoutMs = 3500,
                    readTimeoutMs = 6000,
                    followRedirects = follow
                )
            }

            if (isTransportOrAntiBotFailure(response.statusCode, response.isAntiBotChallenge)) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                lastError = "Espejo no disponible (HTTP ${response.statusCode})."
                continue
            }

            val json = parseJsonObjectOrNull(response.body)
            if (json == null) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                lastError = "Respuesta inválida del servidor de Z-Library."
                continue
            }

            val success = isSuccessFlag(json)
            if (!success || response.statusCode != 200) {
                val apiError = extractApiError(json) ?: "Credenciales incorrectas o acceso denegado."
                if (isMirrorDomainUnavailableError(apiError)) {
                    SlumCatalogueManager.recordMirrorFailure(mirror)
                    lastError = apiError
                    continue
                }
                return Result.failure(IllegalStateException(apiError))
            }

            SlumCatalogueManager.recordMirrorSuccess(mirror)

            val userObj = json.optJSONObject("user")
            val cookies = HipatiaHttpClient.getCookiesForUrl("$baseUrl/")
            val cookieUserId = cookies.firstOrNull {
                it.name.equals("remix_userid", ignoreCase = true)
            }?.value.orEmpty().trim()
            val cookieUserKey = cookies.firstOrNull {
                it.name.equals("remix_userkey", ignoreCase = true)
            }?.value.orEmpty().trim()

            val userId = userObj?.optString("id", "").orEmpty().trim()
                .ifBlank { json.optString("remix_userid", "").trim() }
                .ifBlank { cookieUserId }
            val userKey = userObj?.optString("remix_userkey", "").orEmpty().trim()
                .ifBlank { json.optString("remix_userkey", "").trim() }
                .ifBlank { cookieUserKey }

            if (userId.isEmpty() || userKey.isEmpty()) {
                return Result.failure(IllegalStateException("Z-Library no devolvió credenciales de sesión válidas."))
            }

            val resolvedEmail = userObj?.optString("email", "").orEmpty().trim().ifBlank { cleanEmail }
            val downloadsToday = userObj?.optInt("downloads_today", 0)?.coerceAtLeast(0) ?: 0
            val downloadsLimit = userObj?.optInt("downloads_limit", 0)?.coerceAtLeast(0) ?: 0

            return Result.success(
                ZLibrarySession(
                    userId = userId,
                    userKey = userKey,
                    email = resolvedEmail,
                    downloadsToday = downloadsToday,
                    downloadsLimit = downloadsLimit
                )
            )
        }

        return Result.failure(IllegalStateException(lastError))
    }

    /**
     * Valida la sesión activa y actualiza la cuota diaria mediante `GET /eapi/user/profile`.
     */
    fun fetchProfile(session: ZLibrarySession): Result<ZLibrarySession> {
        if (session.userId.isBlank() || session.userKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Sesión de Z-Library incompleta."))
        }

        val authHeaders = buildAuthHeaders(session)
        var lastError = "No se pudo verificar el perfil de Z-Library."

        for (mirror in resolveActiveMirrors()) {
            val baseUrl = mirror.trimEnd('/')
            val profileUrl = "$baseUrl/eapi/user/profile"
            val response = executeWithDiamWallRetry(baseUrl, profileUrl) { follow ->
                HipatiaHttpClient.executeGet(
                    url = profileUrl,
                    connectTimeoutMs = 5500,
                    readTimeoutMs = 9000,
                    extraHeaders = authHeaders,
                    followRedirects = follow
                )
            }

            if (isTransportOrAntiBotFailure(response.statusCode, response.isAntiBotChallenge)) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                lastError = "Espejo no disponible (HTTP ${response.statusCode})."
                continue
            }

            val json = parseJsonObjectOrNull(response.body)
            if (json == null) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                lastError = "Respuesta inválida al consultar el perfil."
                continue
            }

            if (!isSuccessFlag(json) || response.statusCode != 200) {
                val apiError = extractApiError(json) ?: "La sesión de Z-Library ha caducado o es inválida."
                if (isMirrorDomainUnavailableError(apiError)) {
                    SlumCatalogueManager.recordMirrorFailure(mirror)
                    lastError = apiError
                    continue
                }
                return Result.failure(IllegalStateException(apiError))
            }

            SlumCatalogueManager.recordMirrorSuccess(mirror)

            val userObj = json.optJSONObject("user")
            val userId = userObj?.optString("id", "").orEmpty().trim().ifBlank { session.userId }
            val userKey = userObj?.optString("remix_userkey", "").orEmpty().trim().ifBlank { session.userKey }
            val email = userObj?.optString("email", "").orEmpty().trim().ifBlank { session.email }
            val downloadsToday = userObj?.optInt("downloads_today", session.downloadsToday)?.coerceAtLeast(0)
                ?: session.downloadsToday
            val downloadsLimit = userObj?.optInt("downloads_limit", session.downloadsLimit)?.coerceAtLeast(0)
                ?: session.downloadsLimit

            return Result.success(
                ZLibrarySession(
                    userId = userId,
                    userKey = userKey,
                    email = email,
                    downloadsToday = downloadsToday,
                    downloadsLimit = downloadsLimit
                )
            )
        }

        return Result.failure(IllegalStateException(lastError))
    }

    /**
     * Busca libros en el catálogo de Z-Library mediante `POST /eapi/book/search` con soporte de filtros
     * de idioma, formato, año y paginación.
     *
     * Los resultados incluyen `mirrorUrls = listOf("zlibrary://book/{id}/{hash}")` para que la
     * resolución real del archivo (que consume cupo diario) se realice únicamente al descargar.
     */
    fun searchBooks(
        query: String,
        session: ZLibrarySession,
        preferSpanish: Boolean = true,
        limit: Int = 20,
        languageFilter: String = "",
        extensionFilter: String = "",
        yearFilter: String = "",
        page: Int = 1
    ): List<BookUiModel> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || session.userId.isBlank() || session.userKey.isBlank()) {
            return emptyList()
        }

        val safeLimit = limit.coerceIn(1, 50)
        val safePage = page.coerceAtLeast(1)
        val authHeaders = buildAuthHeaders(session)
        val mappedLanguage = mapLanguageToZLibParam(languageFilter)

        if (mappedLanguage != null) {
            return executeSearchAcrossMirrors(
                query = cleanQuery,
                authHeaders = authHeaders,
                languageParam = mappedLanguage,
                extensionFilter = extensionFilter,
                yearFilter = yearFilter,
                page = safePage,
                limit = safeLimit
            )
        }

        val spanishResults = if (preferSpanish) {
            executeSearchAcrossMirrors(
                query = cleanQuery,
                authHeaders = authHeaders,
                languageParam = "spanish",
                extensionFilter = extensionFilter,
                yearFilter = yearFilter,
                page = safePage,
                limit = safeLimit
            )
        } else {
            emptyList()
        }
        if (spanishResults.isNotEmpty() || (preferSpanish && safePage > 1)) {
            return spanishResults
        }

        return executeSearchAcrossMirrors(
            query = cleanQuery,
            authHeaders = authHeaders,
            languageParam = null,
            extensionFilter = extensionFilter,
            yearFilter = yearFilter,
            page = safePage,
            limit = safeLimit
        )
    }

    /**
     * Resuelve el enlace directo de descarga binaria mediante `GET /eapi/book/{bookId}/{hash}/file`.
     *
     * IMPORTANTE: este endpoint consume una descarga de la cuota diaria del usuario y solo debe
     * invocarse cuando el usuario inicia explícitamente la descarga del libro.
     */
    fun resolveDownloadLink(
        bookId: String,
        hash: String,
        session: ZLibrarySession
    ): Result<ZLibraryDownloadResolution> {
        val cleanId = bookId.trim()
        val cleanHash = hash.trim()
        if (cleanId.isEmpty() || cleanHash.isEmpty()) {
            return Result.failure(IllegalArgumentException("Identificador de libro de Z-Library inválido."))
        }
        if (session.userId.isBlank() || session.userKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Inicia sesión en Z-Library para descargar."))
        }

        val authHeaders = buildAuthHeaders(session)
        var lastError = "No se pudo resolver el enlace de descarga en Z-Library."

        for (mirror in resolveActiveMirrors()) {
            val baseUrl = mirror.trimEnd('/')
            val fileUrl = "$baseUrl/eapi/book/$cleanId/$cleanHash/file"
            val response = executeWithDiamWallRetry(baseUrl, fileUrl) { follow ->
                HipatiaHttpClient.executeGet(
                    url = fileUrl,
                    connectTimeoutMs = 6000,
                    readTimeoutMs = 12000,
                    extraHeaders = authHeaders,
                    followRedirects = follow
                )
            }

            if (isTransportOrAntiBotFailure(response.statusCode, response.isAntiBotChallenge)) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                lastError = "Espejo no disponible (HTTP ${response.statusCode})."
                continue
            }

            val body = response.body
            val json = parseJsonObjectOrNull(body)
            if (json == null) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                lastError = "Respuesta inválida al obtener enlace de descarga."
                continue
            }

            SlumCatalogueManager.recordMirrorSuccess(mirror)

            if (!isSuccessFlag(json) || response.statusCode != 200) {
                val apiError = extractApiError(json) ?: "No se pudo obtener el enlace de descarga."
                return Result.failure(IllegalStateException(apiError))
            }

            val fileObj = json.optJSONObject("file")
            if (fileObj != null && fileObj.has("allowDownload") && !fileObj.optBoolean("allowDownload", true)) {
                return Result.failure(
                    IllegalStateException("Z-Library no permite la descarga ahora (revisa tu cuota diaria).")
                )
            }

            val resolution = parseFileDownloadJson(body.orEmpty())
            if (resolution != null) {
                return Result.success(resolution)
            }

            return Result.failure(IllegalStateException("Z-Library no devolvió una URL de descarga válida."))
        }

        return Result.failure(IllegalStateException(lastError))
    }

    /**
     * Parsea el JSON devuelto por `POST /eapi/book/search` a una lista de [BookUiModel].
     * Expuesto públicamente para pruebas unitarias.
     */
    fun parseSearchResponseJson(json: String): List<BookUiModel> {
        val root = parseJsonObjectOrNull(json) ?: return emptyList()
        if (root.has("success") && !isSuccessFlag(root)) return emptyList()

        val booksArray: JSONArray = root.optJSONArray("books") ?: return emptyList()
        val results = mutableListOf<BookUiModel>()
        val seenKeys = hashSetOf<String>()

        for (i in 0 until booksArray.length()) {
            val item = booksArray.optJSONObject(i) ?: continue
            val bookId = item.optString("id", "").trim()
            val hash = item.optString("hash", "").trim()
            val title = item.optString("title", "").trim()
            if (bookId.isEmpty() || hash.isEmpty() || title.isEmpty()) continue

            val dedupeKey = "$bookId/$hash"
            if (!seenKeys.add(dedupeKey)) continue

            val author = item.optString("author", "").trim().ifBlank { "Autor desconocido" }
            val year = item.optString("year", "").trim().takeIf { it.isNotEmpty() && it != "0" }
            val rawLanguage = item.optString("language", "").trim()
            val rawExtension = item.optString("extension", "").trim().uppercase(Locale.ROOT)
            val pages = item.optInt("pages", 0).coerceAtLeast(0)
            val cover = item.optString("cover", "").trim()
                .takeIf { it.startsWith("https://", ignoreCase = true) }

            val fileSizeLabel = resolveFileSizeLabel(
                rawSizeString = item.optString("filesizeString", "").trim(),
                rawSizeBytes = item.optLong("filesize", 0L)
            )
            val languageLabel = normalizeLanguageLabel(rawLanguage)
            val format = rawExtension.ifBlank { "EPUB" }
            val synopsis = buildSynopsis(
                description = LibrarySanitizer.stripHtmlAndNormalize(item.optString("description", ""), ""),
                year = year,
                languageLabel = languageLabel,
                format = format
            )

            results.add(
                BookUiModel(
                    id = "zlib-$bookId-$hash",
                    title = title,
                    author = author,
                    genre = "Catálogo Z-Library",
                    synopsis = synopsis,
                    pages = pages,
                    availableFormats = listOf(format),
                    sourceLabel = SOURCE_LABEL,
                    md5Hash = "",
                    mirrorUrls = listOf(buildBookUri(bookId, hash)),
                    languageLabel = languageLabel,
                    fileSizeLabel = fileSizeLabel,
                    hasCompleteMetadata = title.isNotBlank() && author != "Autor desconocido",
                    coverUrl = cover
                )
            )
        }

        return results
    }

    /**
     * Parsea el JSON devuelto por `GET /eapi/book/{id}/{hash}/file` a [ZLibraryDownloadResolution].
     * Expuesto públicamente para pruebas unitarias.
     */
    fun parseFileDownloadJson(json: String): ZLibraryDownloadResolution? {
        val root = parseJsonObjectOrNull(json) ?: return null
        if (root.has("success") && !isSuccessFlag(root)) return null

        val fileObj = root.optJSONObject("file") ?: return null
        if (fileObj.has("allowDownload") && !fileObj.optBoolean("allowDownload", true)) {
            return null
        }

        val downloadUrl = fileObj.optString("downloadLink", "").trim()
        if (!downloadUrl.startsWith("https://", ignoreCase = true)) {
            return null
        }

        val extension = fileObj.optString("extension", "").trim()
            .lowercase(Locale.ROOT)
            .ifBlank { null }

        val explicitName = fileObj.optString("filename", "").trim()
            .ifBlank { fileObj.optString("name", "").trim() }
            .ifBlank { fileObj.optString("description", "").trim() }
            .ifBlank { null }

        val fileName = explicitName?.let { name ->
            if (extension != null && !name.endsWith(".$extension", ignoreCase = true)) {
                "$name.$extension"
            } else {
                name
            }
        }

        return ZLibraryDownloadResolution(
            downloadUrl = downloadUrl,
            extension = extension,
            fileName = fileName
        )
    }

    /**
     * Consulta la ficha completa de un libro en Z-Library mediante `GET /eapi/book/{id}/{hash}`
     * para recuperar su sinopsis (`description`), páginas, portada y categoría.
     */
    fun fetchBookDetail(
        bookId: String,
        hash: String,
        session: ZLibrarySession
    ): ZLibraryBookDetail? {
        val cleanId = bookId.trim()
        val cleanHash = hash.trim()
        if (cleanId.isEmpty() || cleanHash.isEmpty()) return null
        val authHeaders = buildAuthHeaders(session)

        for (mirror in resolveActiveMirrors()) {
            val baseUrl = mirror.trimEnd('/')
            val detailUrl = "$baseUrl/eapi/book/$cleanId/$cleanHash"
            val response = executeWithDiamWallRetry(baseUrl, detailUrl) { follow ->
                HipatiaHttpClient.executeGet(
                    url = detailUrl,
                    connectTimeoutMs = 4500,
                    readTimeoutMs = 6500,
                    extraHeaders = authHeaders,
                    followRedirects = follow
                )
            }
            if (isTransportOrAntiBotFailure(response.statusCode, response.isAntiBotChallenge)) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                continue
            }
            val json = parseJsonObjectOrNull(response.body)
            if (json == null) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                continue
            }
            SlumCatalogueManager.recordMirrorSuccess(mirror)
            if (response.statusCode != 200 || !isSuccessFlag(json)) {
                return null
            }
            return parseBookDetailJson(response.body.orEmpty())
        }
        return null
    }

    /**
     * Parsea el JSON devuelto por `GET /eapi/book/{id}/{hash}` a [ZLibraryBookDetail].
     */
    fun parseBookDetailJson(json: String): ZLibraryBookDetail? {
        val root = parseJsonObjectOrNull(json) ?: return null
        if (root.has("success") && !isSuccessFlag(root)) return null
        val bookObj = root.optJSONObject("book") ?: return null
        val title = bookObj.optString("title", "").trim()
        val author = bookObj.optString("author", "").trim()
            .takeIf { it.isNotBlank() && !LibrarySanitizer.isPlaceholderAuthor(it) }
        val rawDescription = bookObj.optString("description", "").trim()
        val synopsis = LibrarySanitizer.stripHtmlAndNormalize(rawDescription, "")
            .takeIf { it.length >= 36 }
        val pages = bookObj.optInt("pages", 0).takeIf { it in 12..6000 } ?: 0
        val coverUrl = bookObj.optString("cover", "").trim()
            .takeIf { LibrarySanitizer.isSafeHttpsUrl(it) }
        val category = bookObj.optString("category", "").trim()
            .ifBlank { bookObj.optString("categories", "").trim() }
            .takeIf { it.isNotBlank() }
        val rawLang = bookObj.optString("language", "").trim()
        val languageLabel = rawLang.takeIf { it.isNotBlank() }?.let(::normalizeLanguageLabel)

        return ZLibraryBookDetail(
            title = title,
            author = author,
            synopsis = synopsis,
            genre = category,
            pages = pages,
            coverUrl = coverUrl,
            languageLabel = languageLabel
        )
    }

    private fun resolveActiveMirrors(preferHeadless: Boolean = true): List<String> {
        val headlessFromSlum = if (preferHeadless) {
            SlumCatalogueManager.enabledUrls(MirrorService.ZLIBRARY, headlessOnly = true)
        } else {
            emptyList()
        }
        val allFromSlum = SlumCatalogueManager.enabledUrls(MirrorService.ZLIBRARY, headlessOnly = false)
        val downHosts = SlumCatalogueManager.instances(MirrorService.ZLIBRARY)
            .filter { it.isDown }
            .map { it.host.lowercase(Locale.ROOT) }
            .toSet()
        val filteredFallbacks = SlumCatalogueManager.filterEnabledUrls(
            MirrorService.ZLIBRARY,
            SlumCatalogueManager.ZLIBRARY_EAPI_FALLBACK
        ).filter { url ->
            val host = url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
            host !in downHosts
        }
        val (cooldownFallbacks, healthyFallbacks) = filteredFallbacks.partition {
            SlumCatalogueManager.isMirrorInCooldown(it)
        }
        return if (preferHeadless) {
            (headlessFromSlum + healthyFallbacks + allFromSlum + cooldownFallbacks).distinct()
        } else {
            (allFromSlum + healthyFallbacks + cooldownFallbacks).distinct()
        }
    }

    /**
     * Devuelve la lista ordenada de espejos web recomendados para abrir inicio de sesión o búsqueda
     * manual de Z-Library en navegador visible.
     */
    fun preferredBrowserMirrors(): List<String> = resolveActiveMirrors(preferHeadless = false)

    private fun executeSearchAcrossMirrors(
        query: String,
        authHeaders: Map<String, String>,
        languageParam: String?,
        extensionFilter: String,
        yearFilter: String,
        page: Int,
        limit: Int
    ): List<BookUiModel> {
        val formParams = mutableListOf(
            "message" to query,
            "limit" to limit.toString(),
            "page" to page.toString()
        )
        val cleanExt = extensionFilter.trim().lowercase(Locale.ROOT)
        if (cleanExt == "epub" || cleanExt == "pdf") {
            formParams.add("extensions[]" to cleanExt)
        } else {
            formParams.add("extensions[]" to "epub")
            formParams.add("extensions[]" to "pdf")
        }
        if (!languageParam.isNullOrBlank()) {
            formParams.add("languages[]" to languageParam)
        }
        appendYearParams(yearFilter, formParams)

        for (mirror in resolveActiveMirrors()) {
            val baseUrl = mirror.trimEnd('/')
            val searchUrl = "$baseUrl/eapi/book/search"
            val response = executeWithDiamWallRetry(baseUrl, searchUrl) { follow ->
                HipatiaHttpClient.executePostForm(
                    url = searchUrl,
                    formParams = formParams,
                    extraHeaders = authHeaders,
                    connectTimeoutMs = 5500,
                    readTimeoutMs = 9500,
                    followRedirects = follow
                )
            }

            if (isTransportOrAntiBotFailure(response.statusCode, response.isAntiBotChallenge)) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                continue
            }

            val body = response.body
            val json = parseJsonObjectOrNull(body)
            if (json == null) {
                SlumCatalogueManager.recordMirrorFailure(mirror)
                continue
            }

            SlumCatalogueManager.recordMirrorSuccess(mirror)

            if (response.statusCode != 200 || !isSuccessFlag(json)) {
                return emptyList()
            }

            return parseSearchResponseJson(body.orEmpty())
        }

        return emptyList()
    }

    private fun appendYearParams(yearFilter: String, formParams: MutableList<Pair<String, String>>) {
        val trimmed = yearFilter.trim()
        if (trimmed.isEmpty()) return
        when {
            trimmed.equals("Before 1980", ignoreCase = true) || trimmed == "<1980" -> {
                formParams.add("yearTo" to "1979")
            }
            trimmed.contains("-") -> {
                val parts = trimmed.split("-").map { it.trim() }
                if (parts.size == 2) {
                    parts[0].toIntOrNull()?.let { formParams.add("yearFrom" to it.toString()) }
                    parts[1].toIntOrNull()?.let { formParams.add("yearTo" to it.toString()) }
                }
            }
            else -> {
                trimmed.toIntOrNull()?.let {
                    formParams.add("yearFrom" to it.toString())
                    formParams.add("yearTo" to it.toString())
                }
            }
        }
    }

    internal fun mapLanguageToZLibParam(raw: String): String? {
        val clean = raw.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || clean == "todos" || clean == "all") return null
        return when (clean) {
            "es", "spa", "spanish", "español", "espanol", "castellano" -> "spanish"
            "en", "eng", "english", "inglés", "ingles" -> "english"
            "fr", "fre", "fra", "french", "francés", "frances" -> "french"
            "de", "ger", "deu", "german", "alemán", "aleman" -> "german"
            "it", "ita", "italian", "italiano" -> "italian"
            "pt", "por", "portuguese", "portugués", "portugues" -> "portuguese"
            "ca", "cat", "catalan", "catalán", "català" -> "catalan"
            "ru", "rus", "russian", "ruso" -> "russian"
            else -> clean
        }
    }

    private fun executeWithDiamWallRetry(
        baseUrl: String,
        requestUrl: String,
        allowFollowRedirectOnRetry: Boolean = true,
        call: (followRedirects: Boolean) -> HttpFetchResult
    ): HttpFetchResult {
        val first = call(false)
        val loc = first.locationHeader
        if (first.statusCode == 307 && !loc.isNullOrBlank() &&
            LibrarySanitizer.isSafeHttpsUrl(loc) &&
            LibrarySanitizer.isSameRegistrableDomain(baseUrl, loc)
        ) {
            return call(allowFollowRedirectOnRetry)
        }
        if (first.isAntiBotChallenge && !first.body.isNullOrBlank()) {
            val solvedCookie = DiamWallSolver.solveAndStoreCookies(requestUrl, first.body)
            if (!solvedCookie.isNullOrBlank()) {
                return call(allowFollowRedirectOnRetry)
            }
        }
        return first
    }

    private fun isTransportOrAntiBotFailure(statusCode: Int, isAntiBotChallenge: Boolean): Boolean {
        if (isAntiBotChallenge) return true
        return statusCode == 0 ||
            statusCode == 301 ||
            statusCode == 302 ||
            statusCode == 307 ||
            statusCode == 308 ||
            statusCode == 403 ||
            statusCode == 404 ||
            statusCode == 429 ||
            statusCode >= 500
    }

    private fun parseJsonObjectOrNull(raw: String?): JSONObject? {
        if (raw.isNullOrBlank()) return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }

    private fun isSuccessFlag(json: JSONObject): Boolean {
        val raw = json.opt("success") ?: return false
        return when (raw) {
            is Number -> raw.toInt() == 1
            is Boolean -> raw
            is String -> raw.equals("1", ignoreCase = true) || raw.equals("true", ignoreCase = true)
            else -> false
        }
    }

    private fun extractApiError(json: JSONObject): String? {
        val error = json.optString("error", "").trim()
        if (error.isNotEmpty()) return error
        val message = json.optString("message", "").trim()
        return message.ifEmpty { null }
    }

    private fun isMirrorDomainUnavailableError(apiError: String?): Boolean {
        val clean = apiError?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (clean.isEmpty()) return false
        return clean.contains("domain") ||
            clean.contains("dominio") ||
            clean.contains("not available") ||
            clean.contains("no disponible") ||
            clean.contains("maintenance") ||
            clean.contains("mantenimiento")
    }

    private fun normalizeLanguageLabel(raw: String): String {
        return MirrorCatalogHtmlParser.normalizeLanguageLabel(raw)
    }

    private fun resolveFileSizeLabel(rawSizeString: String, rawSizeBytes: Long): String {
        if (rawSizeString.isNotBlank()) return rawSizeString
        if (rawSizeBytes <= 0L) return ""
        val kb = rawSizeBytes / 1024.0
        return if (kb < 1024.0) {
            String.format(Locale.US, "%.0f KB", kb)
        } else {
            String.format(Locale.US, "%.1f MB", kb / 1024.0)
        }
    }

    private fun buildSynopsis(
        description: String,
        year: String?,
        languageLabel: String,
        format: String
    ): String {
        if (description.isNotBlank()) return description
        val details = buildList {
            if (!year.isNullOrBlank()) add("Año $year")
            add(languageLabel)
            add(format)
        }.joinToString(" · ")
        return "Edición disponible en Z-Library ($details)."
    }
}
