package com.uncamporojo.hipatia.data.catalog

import com.uncamporojo.hipatia.data.network.BackgroundChallengeSolver
import com.uncamporojo.hipatia.data.network.DiamWallSolver
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import com.uncamporojo.hipatia.data.network.HttpFetchResult
import com.uncamporojo.hipatia.ui.model.BookUiModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Identificador estable de proveedor de búsqueda para filtros, ajustes y modo automático.
 */
enum class SearchProviderId(val displayName: String) {
    AUTO("Automático"),
    ZLIBRARY("Z-Library"),
    LIBGEN("LibGen"),
    ANNAS_ARCHIVE("Anna's Archive"),
    WELIB("WeLib")
}

/**
 * Consulta normalizada independiente de proveedor para el catálogo de Hipatia.
 */
data class SearchQuery(
    val text: String,
    val author: String = "",
    val publisher: String = "",
    val fileType: String = "",
    val language: String = "",
    val year: String = "",
    val sort: String = "",
    val page: Int = 1,
    val source: SearchProviderId? = null,
    val filtersEnabled: Boolean = false,
    val languageHint: String = ""
) {
    val isEmpty: Boolean
        get() = text.trim().isEmpty() && author.trim().isEmpty() && publisher.trim().isEmpty()
}

/**
 * Resultado combinado de una búsqueda federada entre proveedores.
 */
data class SearchManagerResult(
    val books: List<BookUiModel>,
    val failedProviders: List<String> = emptyList(),
    val resultSource: String = ""
)

/**
 * Contrato común para cada catálogo web o API consultable por [SearchManager].
 */
interface SearchProvider {
    val id: SearchProviderId
    val displayName: String
    suspend fun search(query: SearchQuery, zLibSession: ZLibrarySession? = null): List<BookUiModel>
}

/**
 * Cliente ligero de autocompletado basado en `suggestqueries.google.com` (patrón `google_suggest_api.dart`).
 */
object GoogleSuggestApi {

    private const val BASE_URL = "https://suggestqueries.google.com/complete/search"

    /**
     * Devuelve sugerencias de búsqueda para [query] o una lista vacía ante fallo de red.
     */
    suspend fun fetchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
        val url = "$BASE_URL?client=firefox&q=$encoded"
        val response = HipatiaHttpClient.executeGet(
            url = url,
            connectTimeoutMs = 2500,
            readTimeoutMs = 3500,
            maxChars = 64_000,
            enableDoh = false
        )
        if (response.statusCode != 200 || response.body.isNullOrBlank()) {
            return@withContext emptyList()
        }
        parseSuggestionsJson(response.body)
    }

    internal fun parseSuggestionsJson(json: String): List<String> {
        return runCatching {
            val root = JSONArray(json)
            val arr = root.optJSONArray(1) ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until minOf(arr.length(), 10)) {
                    val item = arr.optString(i, "").trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Proveedor Z-Library: prioriza la eAPI autenticada (sin PoW) cuando existe [ZLibrarySession]
 * y recurre a los espejos web de [SlumCatalogueManager] lanzando [WebVerificationRequiredException]
 * si todos los espejos web activos exigen verificación PoW 503.
 */
class ZLibraryProvider : SearchProvider {

    override val id: SearchProviderId = SearchProviderId.ZLIBRARY
    override val displayName: String = "Z-Library"

    override suspend fun search(
        query: SearchQuery,
        zLibSession: ZLibrarySession?
    ): List<BookUiModel> = withContext(Dispatchers.IO) {
        val effectiveText = combineTextWithFields(query)
        if (effectiveText.isBlank()) return@withContext emptyList()

        if (zLibSession != null) {
            val manualLanguage = query.filtersEnabled && query.language.isNotBlank() &&
                !query.language.equals("Todos", ignoreCase = true)
            val hintedLanguage = query.languageHint.takeIf { it.isNotBlank() && !manualLanguage }
            val eapiResults = if (hintedLanguage != null) {
                // Preferencia blanda: la edición en el idioma pedido va primero y el resto se conserva.
                coroutineScope {
                    val hinted = async(Dispatchers.IO) {
                        ZLibraryEapiClient.searchBooks(
                            query = effectiveText,
                            session = zLibSession,
                            preferSpanish = false,
                            languageFilter = hintedLanguage,
                            extensionFilter = if (query.filtersEnabled) query.fileType else "",
                            yearFilter = if (query.filtersEnabled) query.year else "",
                            page = query.page
                        )
                    }
                    val global = async(Dispatchers.IO) {
                        ZLibraryEapiClient.searchBooks(
                            query = effectiveText,
                            session = zLibSession,
                            preferSpanish = false,
                            languageFilter = "",
                            extensionFilter = if (query.filtersEnabled) query.fileType else "",
                            yearFilter = if (query.filtersEnabled) query.year else "",
                            page = query.page
                        )
                    }
                    (hinted.await() + global.await()).distinctBy { it.id }
                }
            } else {
                ZLibraryEapiClient.searchBooks(
                    query = effectiveText,
                    session = zLibSession,
                    preferSpanish = query.filtersEnabled && (
                        query.language.equals("Español", ignoreCase = true) ||
                            query.language.equals("es", ignoreCase = true)
                        ),
                    languageFilter = if (query.filtersEnabled) query.language else "",
                    extensionFilter = if (query.filtersEnabled) query.fileType else "",
                    yearFilter = if (query.filtersEnabled) query.year else "",
                    page = query.page
                )
            }
            if (eapiResults.isNotEmpty()) {
                return@withContext eapiResults
            }
        }

        val mirrors = (
            ZLibraryEapiClient.preferredBrowserMirrors() +
                SlumCatalogueManager.enabledUrls(MirrorService.ZLIBRARY)
            ).distinct()
        if (mirrors.isEmpty()) return@withContext emptyList()

        val searchPathSegment = URLEncoder.encode(effectiveText, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        val queryParams = buildWebSearchQueryParams(query)

        for (mirror in mirrors) {
            val baseUrl = mirror.trimEnd('/')
            val url = "$baseUrl/s/$searchPathSegment$queryParams"
            val cachedHtml = ChallengeHtmlCache.get(url)
            if (cachedHtml != null) {
                val parsed = filterZLibWebResults(
                    MirrorCatalogHtmlParser.parseZlibraryHtmlResults(cachedHtml, baseUrl),
                    query
                )
                if (parsed.isNotEmpty()) return@withContext parsed
            }

            val response = DiamWallSolver.executeWithDiamWall(
                url = url,
                connectTimeoutMs = 5000,
                readTimeoutMs = 12_000,
                maxChars = 450_000
            )
            if (DiamWallSolver.looksLikeBlock(response.statusCode, response.body.orEmpty()) ||
                isZLibChallenge(response)
            ) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                continue
            }
            if (response.statusCode !in 200..299 || response.body.isNullOrBlank()) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                continue
            }

            SlumCatalogueManager.recordMirrorSuccess(baseUrl)
            val parsed = filterZLibWebResults(
                MirrorCatalogHtmlParser.parseZlibraryHtmlResults(response.body, baseUrl),
                query
            )
            if (parsed.isNotEmpty()) {
                return@withContext parsed
            }
        }

        // Igual que en OpenLibExtended, ZlibraryProvider resuelve DiamWall sin instanciar WebView.
        emptyList()
    }

    private fun buildWebSearchQueryParams(query: SearchQuery): String {
        val params = mutableListOf<String>()
        if (query.page > 1) params.add("page=${query.page}")
        if (query.filtersEnabled) {
            ZLibraryEapiClient.mapLanguageToZLibParam(query.language)?.let { lang ->
                params.add("languages[]=${URLEncoder.encode(lang, StandardCharsets.UTF_8.name())}")
            }
            if (query.fileType.isNotBlank()) {
                params.add("extensions[]=${URLEncoder.encode(query.fileType.trim().uppercase(Locale.ROOT), StandardCharsets.UTF_8.name())}")
            }
            val cleanYear = query.year.trim()
            if (cleanYear.isNotEmpty()) {
                if (cleanYear.equals("Before 1980", ignoreCase = true) || cleanYear == "<1980") {
                    params.add("yearTo=1979")
                } else if (cleanYear.contains("-")) {
                    val parts = cleanYear.split("-").map { it.trim() }
                    if (parts.size == 2) {
                        parts[0].toIntOrNull()?.let { params.add("yearFrom=$it") }
                        parts[1].toIntOrNull()?.let { params.add("yearTo=$it") }
                    }
                } else {
                    cleanYear.toIntOrNull()?.let { params.add("yearFrom=$it&yearTo=$it") }
                }
            }
        }
        return if (params.isEmpty()) "" else "?${params.joinToString("&")}"
    }

    private fun filterZLibWebResults(books: List<BookUiModel>, query: SearchQuery): List<BookUiModel> {
        if (!query.filtersEnabled) return books
        val targetLang = MirrorCatalogHtmlParser.normalizeLanguageLabel(query.language)
            .takeIf { query.language.isNotBlank() && !query.language.equals("Todos", ignoreCase = true) }
        val targetExt = query.fileType.trim().uppercase(Locale.ROOT)
            .takeIf { it == "EPUB" || it == "PDF" }

        return books.filter { book ->
            val langOk = targetLang == null || book.languageLabel.equals(targetLang, ignoreCase = true)
            val extOk = targetExt == null || book.availableFormats.any { it.equals(targetExt, ignoreCase = true) }
            langOk && extOk
        }
    }

    private fun isZLibChallenge(response: HttpFetchResult): Boolean {
        if (response.isAntiBotChallenge) return true
        if (HipatiaHttpClient.isCloudflareOrDdosBlock(response.statusCode, response.cfMitigatedHeader, response.body)) {
            return true
        }
        return DiamWallSolver.looksLikeChallenge(response.statusCode, response.body.orEmpty())
    }
}

/**
 * Proveedor Library Genesis (`libgen.li/vg/gl`): búsqueda y resolución directa sin PoW.
 */
class LibgenProvider : SearchProvider {

    override val id: SearchProviderId = SearchProviderId.LIBGEN
    override val displayName: String = "LibGen"

    override suspend fun search(
        query: SearchQuery,
        zLibSession: ZLibrarySession?
    ): List<BookUiModel> = withContext(Dispatchers.IO) {
        val mirrors = SlumCatalogueManager.enabledUrls(MirrorService.LIBGEN)
        if (mirrors.isEmpty()) return@withContext emptyList()

        val searchUrlParams = buildLibgenQueryParams(query)
        if (searchUrlParams.isBlank()) return@withContext emptyList()

        for (mirror in mirrors) {
            val baseUrl = mirror.trimEnd('/')
            val url = "$baseUrl/index.php?$searchUrlParams"
            val response = HipatiaHttpClient.executeGet(
                url = url,
                connectTimeoutMs = 5500,
                readTimeoutMs = 10000,
                maxChars = 650_000
            )
            if (response.statusCode !in 200..299 || response.body.isNullOrBlank()) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                continue
            }
            if (response.body.contains("max_user_connections", ignoreCase = true)) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                continue
            }
            SlumCatalogueManager.recordMirrorSuccess(baseUrl)
            val parsed = MirrorCatalogHtmlParser.parseLibgenResults(
                html = response.body,
                baseUrl = baseUrl,
                allRepositoryMirrors = mirrors
            )
            if (parsed.isNotEmpty() || response.body.contains("tablelibgen", ignoreCase = true)) {
                return@withContext filterLibgenResults(parsed, query)
            }
        }
        emptyList()
    }

    internal fun buildLibgenQueryParams(query: SearchQuery): String {
        val author = query.author.trim()
        val publisher = query.publisher.trim()
        val useColumns = query.filtersEnabled && (author.isNotEmpty() || publisher.isNotEmpty())
        val req = if (useColumns) {
            listOfNotNull(
                author.takeIf { it.isNotEmpty() },
                publisher.takeIf { it.isNotEmpty() },
                query.text.trim().takeIf { it.isNotEmpty() }
            ).joinToString(" ")
        } else {
            combineTextWithFields(query)
        }
        if (req.isBlank()) return ""

        val sb = StringBuilder("req=${URLEncoder.encode(req, StandardCharsets.UTF_8.name())}")
        if (useColumns) {
            if (author.isNotEmpty()) sb.append("&columns[]=a")
            if (publisher.isNotEmpty()) sb.append("&columns[]=p")
        }
        if (query.filtersEnabled) {
            if (query.fileType.isNotBlank() && !query.fileType.equals("Todos", ignoreCase = true)) {
                sb.append("&extension=${URLEncoder.encode(query.fileType.trim().lowercase(Locale.ROOT), StandardCharsets.UTF_8.name())}")
            }
            if (query.language.isNotBlank() && !query.language.equals("Todos", ignoreCase = true)) {
                val mapped = mapLanguageToLibgenParam(query.language)
                sb.append("&language=${URLEncoder.encode(mapped, StandardCharsets.UTF_8.name())}")
            }
            if (query.year.isNotBlank()) {
                sb.append("&year=${URLEncoder.encode(query.year.trim(), StandardCharsets.UTF_8.name())}")
            }
        }
        if (query.page > 1) {
            sb.append("&page=${query.page}")
        }
        sb.append("&res=100&covers=on")
        return sb.toString()
    }

    private fun filterLibgenResults(books: List<BookUiModel>, query: SearchQuery): List<BookUiModel> {
        if (!query.filtersEnabled) return books
        val targetExt = query.fileType.trim().uppercase(Locale.ROOT).takeIf { it == "EPUB" || it == "PDF" }
        val targetLang = query.language.trim()
            .takeIf { it.isNotBlank() && !it.equals("Todos", ignoreCase = true) }
            ?.let { MirrorCatalogHtmlParser.normalizeLanguageLabel(it) }
        return books.filter { book ->
            val extOk = targetExt == null || book.availableFormats.any { it.equals(targetExt, ignoreCase = true) }
            val langOk = targetLang == null || book.languageLabel.equals(targetLang, ignoreCase = true)
            extOk && langOk
        }
    }

    private fun mapLanguageToLibgenParam(raw: String): String {
        return when (raw.trim().lowercase(Locale.ROOT)) {
            "es", "spa", "español", "espanol", "spanish" -> "Spanish"
            "en", "eng", "inglés", "ingles", "english" -> "English"
            "fr", "fre", "francés", "frances", "french" -> "French"
            "de", "ger", "alemán", "aleman", "german" -> "German"
            "it", "ita", "italiano", "italian" -> "Italian"
            "pt", "por", "portugués", "portugues", "portuguese" -> "Portuguese"
            else -> raw.trim()
        }
    }
}

/**
 * Proveedor Anna's Archive usando espejos de [SlumCatalogueManager], [ChallengeHtmlCache]
 * y [WebVerificationRequiredException] cuando un espejo devuelve un reto anti-bot.
 */
class AnnasArchiveProvider : SearchProvider {

    override val id: SearchProviderId = SearchProviderId.ANNAS_ARCHIVE
    override val displayName: String = "Anna's Archive"

    override suspend fun search(
        query: SearchQuery,
        zLibSession: ZLibrarySession?
    ): List<BookUiModel> = withContext(Dispatchers.IO) {
        val mirrors = SlumCatalogueManager.enabledUrls(MirrorService.ANNAS_ARCHIVE)
        if (mirrors.isEmpty()) return@withContext emptyList()

        val challengeUrls = mutableListOf<String>()

        for (mirror in mirrors) {
            val baseUrl = mirror.trimEnd('/')
            val url = buildSearchUrl(baseUrl, query)
            val cached = ChallengeHtmlCache.get(url)
            if (cached != null && MirrorCatalogHtmlParser.isArchivePage(cached)) {
                val parsed = filterByQueryLanguage(
                    MirrorCatalogHtmlParser.parseAnnasSearchResults(cached, baseUrl),
                    query
                )
                if (parsed.isNotEmpty()) return@withContext parsed
            }

            val response = HipatiaHttpClient.executeGet(
                url = url,
                connectTimeoutMs = 4500,
                readTimeoutMs = 8000,
                maxChars = 450_000
            )
            if (response.isAntiBotChallenge ||
                HipatiaHttpClient.isCloudflareOrDdosBlock(response.statusCode, response.cfMitigatedHeader, response.body)
            ) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                challengeUrls.add(url)
                continue
            }
            if (response.statusCode !in 200..299 || response.body.isNullOrBlank()) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                continue
            }
            if (!MirrorCatalogHtmlParser.isArchivePage(response.body)) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                continue
            }

            SlumCatalogueManager.recordMirrorSuccess(baseUrl)
            val parsed = filterByQueryLanguage(
                MirrorCatalogHtmlParser.parseAnnasSearchResults(response.body, baseUrl),
                query
            )
            if (parsed.isNotEmpty()) {
                return@withContext parsed
            }
        }

        if (challengeUrls.isNotEmpty()) {
            val distinctChallenges = challengeUrls.distinct()
            val targetUrl = distinctChallenges.first()
            val baseUrl = targetUrl.substringBefore("/search")
            val solved = BackgroundChallengeSolver.solve(targetUrl, timeoutMs = 20_000L)
            if (solved != null && MirrorCatalogHtmlParser.isArchivePage(solved)) {
                val parsedBg = filterByQueryLanguage(
                    MirrorCatalogHtmlParser.parseAnnasSearchResults(solved, baseUrl),
                    query
                )
                if (parsedBg.isNotEmpty()) {
                    SlumCatalogueManager.recordMirrorSuccess(baseUrl)
                    return@withContext parsedBg
                }
            }
            throw WebVerificationRequiredException(
                targetUrl = targetUrl,
                providerName = displayName,
                fallbackUrls = distinctChallenges.drop(1),
                message = "Anna's Archive requiere verificación manual en el navegador para continuar."
            )
        }
        emptyList()
    }

    internal fun buildSearchUrl(baseUrl: String, query: SearchQuery): String {
        val fieldTerms = StringBuilder()
        if (query.author.trim().isNotEmpty()) {
            fieldTerms.append("author:%22${URLEncoder.encode(query.author.trim(), StandardCharsets.UTF_8.name())}%22 ")
        }
        if (query.publisher.trim().isNotEmpty()) {
            fieldTerms.append("publisher:%22${URLEncoder.encode(query.publisher.trim(), StandardCharsets.UTF_8.name())}%22 ")
        }
        val encodedQuery = URLEncoder.encode("${fieldTerms}${query.text.trim()}".trim(), StandardCharsets.UTF_8.name())
        val pageParam = if (query.page > 1) "&page=${query.page}" else ""

        val hasFilterValues = query.filtersEnabled && (
            query.sort.isNotBlank() ||
                query.fileType.isNotBlank() ||
                query.language.isNotBlank() ||
                query.year.isNotBlank()
            )
        if (!hasFilterValues) {
            return "$baseUrl/search?q=$encodedQuery$pageParam"
        }

        val sb = StringBuilder("$baseUrl/search?index=&sort=${URLEncoder.encode(mapSortParam(query.sort), StandardCharsets.UTF_8.name())}")
        val langCode = mapLanguageToAnnasCode(query.language)
        if (langCode != null) sb.append("&lang=$langCode")
        sb.append("&display=&q=$encodedQuery")
        if (query.fileType.isNotBlank() && !query.fileType.equals("Todos", ignoreCase = true)) {
            sb.append("&ext=${URLEncoder.encode(query.fileType.trim().lowercase(Locale.ROOT), StandardCharsets.UTF_8.name())}")
        }
        val cleanYear = query.year.trim()
        if (cleanYear.isNotEmpty()) {
            if (cleanYear.equals("Before 1980", ignoreCase = true) || cleanYear == "<1980") {
                sb.append("&year_end=1979")
            } else if (cleanYear.contains("-")) {
                val parts = cleanYear.split("-").map { it.trim() }
                if (parts.size == 2) {
                    sb.append("&year_from=${parts[0]}&year_end=${parts[1]}")
                }
            } else {
                sb.append("&year=$cleanYear")
            }
        }
        sb.append(pageParam)
        return sb.toString()
    }

    private fun mapSortParam(raw: String): String {
        return when (raw.trim().lowercase(Locale.ROOT)) {
            "newest", "reciente", "año" -> "newest"
            "oldest", "antiguo" -> "oldest"
            "largest" -> "largest"
            "smallest" -> "smallest"
            else -> ""
        }
    }

    private fun mapLanguageToAnnasCode(raw: String): String? {
        return when (raw.trim().lowercase(Locale.ROOT)) {
            "", "todos", "all" -> null
            "español", "espanol", "spanish", "es", "spa" -> "es"
            "inglés", "ingles", "english", "en", "eng" -> "en"
            "francés", "frances", "french", "fr", "fre" -> "fr"
            "alemán", "aleman", "german", "de", "ger" -> "de"
            "italiano", "italian", "it", "ita" -> "it"
            "portugués", "portugues", "portuguese", "pt", "por" -> "pt"
            else -> raw.trim().lowercase(Locale.ROOT)
        }
    }
}

/**
 * Proveedor WeLib usando espejos de [SlumCatalogueManager], [ChallengeHtmlCache]
 * y [WebVerificationRequiredException] cuando Cloudflare bloquea la petición.
 */
class WelibProvider : SearchProvider {

    override val id: SearchProviderId = SearchProviderId.WELIB
    override val displayName: String = "WeLib"

    override suspend fun search(
        query: SearchQuery,
        zLibSession: ZLibrarySession?
    ): List<BookUiModel> = withContext(Dispatchers.IO) {
        val mirrors = SlumCatalogueManager.enabledUrls(MirrorService.WELIB)
        if (mirrors.isEmpty()) return@withContext emptyList()

        val text = combineTextWithFields(query)
        if (text.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(text, StandardCharsets.UTF_8.name())
        val pageParam = if (query.page > 1) "&page=${query.page}" else ""
        val challengeUrls = mutableListOf<String>()

        for (mirror in mirrors) {
            val baseUrl = mirror.trimEnd('/')
            val url = "$baseUrl/search?q=$encoded$pageParam"
            val cached = ChallengeHtmlCache.get(url)
            if (cached != null) {
                val parsed = filterByQueryLanguage(
                    MirrorCatalogHtmlParser.parseWelibResults(cached, baseUrl),
                    query
                )
                if (parsed.isNotEmpty()) return@withContext parsed
            }

            val response = HipatiaHttpClient.executeGet(
                url = url,
                connectTimeoutMs = 4500,
                readTimeoutMs = 8000,
                maxChars = 450_000
            )
            if (response.isAntiBotChallenge ||
                HipatiaHttpClient.isCloudflareOrDdosBlock(response.statusCode, response.cfMitigatedHeader, response.body)
            ) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                challengeUrls.add(url)
                continue
            }
            if (response.statusCode !in 200..299 || response.body.isNullOrBlank()) {
                SlumCatalogueManager.recordMirrorFailure(baseUrl)
                continue
            }

            SlumCatalogueManager.recordMirrorSuccess(baseUrl)
            val parsed = filterByQueryLanguage(
                MirrorCatalogHtmlParser.parseWelibResults(response.body, baseUrl),
                query
            )
            if (parsed.isNotEmpty()) {
                return@withContext parsed
            }
        }

        if (challengeUrls.isNotEmpty()) {
            val distinctChallenges = challengeUrls.distinct()
            val targetUrl = distinctChallenges.first()
            val baseUrl = targetUrl.substringBefore("/search")
            val solved = BackgroundChallengeSolver.solve(targetUrl, timeoutMs = 20_000L)
            if (solved != null) {
                val parsedBg = filterByQueryLanguage(
                    MirrorCatalogHtmlParser.parseWelibResults(solved, baseUrl),
                    query
                )
                if (parsedBg.isNotEmpty()) {
                    SlumCatalogueManager.recordMirrorSuccess(baseUrl)
                    return@withContext parsedBg
                }
            }
            throw WebVerificationRequiredException(
                targetUrl = targetUrl,
                providerName = displayName,
                fallbackUrls = distinctChallenges.drop(1),
                message = "WeLib requiere verificación manual de Cloudflare en el navegador."
            )
        }
        emptyList()
    }
}

/**
 * Orquestador de búsqueda federada entre proveedores (`Z-Library`, `LibGen`, `Anna's Archive`, `WeLib`
 * y fuentes abiertas en modo `AUTO`). Nunca aborta toda la búsqueda por el fallo de un espejo.
 */
open class SearchManager(
    private val zLibraryProvider: ZLibraryProvider = ZLibraryProvider(),
    private val libgenProvider: LibgenProvider = LibgenProvider(),
    private val annasArchiveProvider: AnnasArchiveProvider = AnnasArchiveProvider(),
    private val welibProvider: WelibProvider = WelibProvider()
) {

    private val providersById: Map<SearchProviderId, SearchProvider> = mapOf(
        SearchProviderId.ZLIBRARY to zLibraryProvider,
        SearchProviderId.LIBGEN to libgenProvider,
        SearchProviderId.ANNAS_ARCHIVE to annasArchiveProvider,
        SearchProviderId.WELIB to welibProvider
    )

    /**
     * Ejecuta la búsqueda en el proveedor seleccionado en [SearchQuery.source] o en cascada paralela
     * en modo [SearchProviderId.AUTO] (priorizando Z-Library eAPI -> LibGen -> Internet Archive / Gutendex).
     *
     * Lanza [WebVerificationRequiredException] si el proveedor seleccionado explícitamente la requiere,
     * o si en modo `AUTO` no se obtienen resultados y un proveedor exigió verificación visible.
     */
    open suspend fun search(
        query: SearchQuery,
        zLibSession: ZLibrarySession? = null,
        enabledProviderIds: Set<SearchProviderId>? = null,
        includeOpenSourcesInAuto: Boolean = true
    ): SearchManagerResult = withContext(Dispatchers.IO) {
        if (query.isEmpty) {
            return@withContext SearchManagerResult(books = emptyList())
        }

        val explicitSource = query.source?.takeIf { it != SearchProviderId.AUTO }
        if (explicitSource != null) {
            val provider = providersById.getValue(explicitSource)
            val books = provider.search(query, zLibSession)
            return@withContext SearchManagerResult(
                books = dedupeBooks(books),
                resultSource = if (books.isNotEmpty()) provider.displayName else ""
            )
        }

        val allowedIds = enabledProviderIds ?: SearchProviderId.entries.toSet()
        val effectiveText = combineTextWithFields(query)

        coroutineScope {
            val failedProviders = mutableListOf<String>()
            var pendingVerification: WebVerificationRequiredException? = null

            // Z-Library (eAPI o DiamWall headless) y LibGen corren en paralelo primero;
            // no requieren WebView y responden rápido.
            val zLibDeferred = async {
                if (SearchProviderId.ZLIBRARY in allowedIds) {
                    runProviderSafe(zLibraryProvider, query, zLibSession)
                } else {
                    ProviderOutcome(zLibraryProvider.displayName, emptyList(), null)
                }
            }
            val libgenDeferred = async {
                if (SearchProviderId.LIBGEN in allowedIds) {
                    runProviderSafe(libgenProvider, query, zLibSession)
                } else {
                    ProviderOutcome(libgenProvider.displayName, emptyList(), null)
                }
            }
            val openDeferred = async {
                if (includeOpenSourcesInAuto && query.page <= 1) {
                    runCatching {
                        withTimeoutOrNull(8_000L) { fetchOpenSourcesParallel(effectiveText, query) } ?: emptyList()
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }

            val zLibOutcome = zLibDeferred.await()
            val libgenOutcome = libgenDeferred.await()

            val combined = mutableListOf<BookUiModel>()
            val contributingSources = linkedSetOf<String>()

            fun absorbOutcome(outcome: ProviderOutcome) {
                if (outcome.verificationException != null && pendingVerification == null) {
                    pendingVerification = outcome.verificationException
                }
                if (outcome.errorMessage != null) {
                    failedProviders.add(outcome.providerName)
                }
                if (outcome.books.isNotEmpty()) {
                    combined.addAll(outcome.books)
                    contributingSources.add(outcome.providerName)
                }
            }

            absorbOutcome(zLibOutcome)
            absorbOutcome(libgenOutcome)

            // Si Z-Library + LibGen no encontraron nada, consultar WeLib, Anna's Archive y fuentes abiertas
            // en paralelo (dando prioridad a bibliotecas fantasma si devuelven libros y evitando sumas de timeouts).
            if (combined.isEmpty()) {
                val welibDeferred = async {
                    if (SearchProviderId.WELIB in allowedIds) {
                        runProviderSafe(welibProvider, query, zLibSession, timeoutMs = 8_000L)
                    } else {
                        ProviderOutcome(welibProvider.displayName, emptyList(), null)
                    }
                }
                val annasDeferred = async {
                    if (SearchProviderId.ANNAS_ARCHIVE in allowedIds) {
                        runProviderSafe(annasArchiveProvider, query, zLibSession, timeoutMs = 8_000L)
                    } else {
                        ProviderOutcome(annasArchiveProvider.displayName, emptyList(), null)
                    }
                }

                absorbOutcome(welibDeferred.await())
                if (combined.isEmpty()) {
                    absorbOutcome(annasDeferred.await())
                } else {
                    annasDeferred.cancel()
                }
                if (combined.isEmpty()) {
                    val openBooks = openDeferred.await()
                    if (openBooks.isNotEmpty()) {
                        combined.addAll(openBooks)
                        contributingSources.add("Fuentes abiertas")
                    }
                } else {
                    openDeferred.cancel()
                }
            } else {
                openDeferred.cancel()
            }

            if (combined.isEmpty() && pendingVerification != null) {
                throw pendingVerification!!
            }

            val sourceSummary = when (contributingSources.size) {
                0 -> ""
                1 -> contributingSources.first()
                else -> contributingSources.joinToString(" · ")
            }
            SearchManagerResult(
                books = dedupeBooks(combined),
                failedProviders = failedProviders.distinct(),
                resultSource = sourceSummary
            )
        }
    }

    private val providerTimeoutScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private suspend fun runProviderSafe(
        provider: SearchProvider,
        query: SearchQuery,
        zLibSession: ZLibrarySession?,
        timeoutMs: Long = 8_000L
    ): ProviderOutcome {
        val deferred = providerTimeoutScope.async {
            provider.search(query, zLibSession)
        }
        return try {
            val books = withTimeoutOrNull(timeoutMs) { deferred.await() }
            if (books == null) {
                deferred.cancel()
                ProviderOutcome(provider.displayName, emptyList(), "Tiempo de espera agotado")
            } else {
                ProviderOutcome(provider.displayName, books, null)
            }
        } catch (ex: WebVerificationRequiredException) {
            ProviderOutcome(provider.displayName, emptyList(), ex.message, ex)
        } catch (ex: Exception) {
            ProviderOutcome(provider.displayName, emptyList(), ex.message ?: "Error de red")
        }
    }

    private suspend fun fetchOpenSourcesParallel(
        queryText: String,
        query: SearchQuery
    ): List<BookUiModel> = coroutineScope {
        val iaEsDeferred = async {
            ShadowCatalogRepository.fetchInternetArchiveDirect(queryText, spanishOnly = true, maxRows = 16)
        }
        val iaGlobalDeferred = async {
            ShadowCatalogRepository.fetchInternetArchiveDirect(queryText, spanishOnly = false, maxRows = 14)
        }
        val openLibraryDeferred = async {
            ShadowCatalogRepository.fetchOpenLibraryDirect(queryText, maxRows = 16)
        }
        val gutendexDeferred = async {
            ShadowCatalogRepository.fetchGutendexDirect(queryText)
        }

        val normOpenQuery = ShadowCatalogRepository.normalizeForMatch(queryText)
        val openTokens = ShadowCatalogRepository.extractSearchTokens(normOpenQuery)
        val allOpen = (iaEsDeferred.await() + iaGlobalDeferred.await() + openLibraryDeferred.await() + gutendexDeferred.await())
            .distinctBy { it.id }
            .filter { book ->
                ShadowCatalogRepository.isBookRelevantToQuery(
                    book = book,
                    normalizedQuery = normOpenQuery,
                    queryTokens = openTokens
                )
            }

        if (!query.filtersEnabled) return@coroutineScope allOpen
        val targetLang = query.language.trim()
            .takeIf { it.isNotBlank() && !it.equals("Todos", ignoreCase = true) }
            ?.let { MirrorCatalogHtmlParser.normalizeLanguageLabel(it) }
        val targetExt = query.fileType.trim().uppercase(Locale.ROOT).takeIf { it == "EPUB" || it == "PDF" }

        allOpen.filter { book ->
            val langOk = targetLang == null || book.languageLabel.equals(targetLang, ignoreCase = true)
            val extOk = targetExt == null || book.availableFormats.any { it.equals(targetExt, ignoreCase = true) }
            langOk && extOk
        }
    }

    private fun dedupeBooks(books: List<BookUiModel>): List<BookUiModel> {
        val seen = HashSet<String>()
        return books.filter { book ->
            val key = book.md5Hash.takeIf { it.isNotBlank() }
                ?: "${book.sourceLabel}:${book.id}:${book.title.lowercase(Locale.ROOT)}"
            seen.add(key)
        }
    }

    private data class ProviderOutcome(
        val providerName: String,
        val books: List<BookUiModel>,
        val errorMessage: String?,
        val verificationException: WebVerificationRequiredException? = null
    )
}

private fun filterByQueryLanguage(books: List<BookUiModel>, query: SearchQuery): List<BookUiModel> {
    if (!query.filtersEnabled) return books
    val rawLang = query.language.trim()
    if (rawLang.isBlank() || rawLang.equals("Todos", ignoreCase = true) || rawLang.equals("All", ignoreCase = true)) {
        return books
    }
    val targetLang = MirrorCatalogHtmlParser.normalizeLanguageLabel(rawLang)
    return books.filter { it.languageLabel.equals(targetLang, ignoreCase = true) }
}

private fun combineTextWithFields(query: SearchQuery): String {
    return listOfNotNull(
        query.text.trim().takeIf { it.isNotEmpty() },
        query.author.trim().takeIf { it.isNotEmpty() },
        query.publisher.trim().takeIf { it.isNotEmpty() }
    ).joinToString(" ")
}
