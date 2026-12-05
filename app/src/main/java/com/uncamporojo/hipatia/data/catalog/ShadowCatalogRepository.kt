package com.uncamporojo.hipatia.data.catalog

import com.uncamporojo.hipatia.data.catalog.search.QueryIntentParser
import com.uncamporojo.hipatia.data.catalog.search.QuerySpellCorrector
import com.uncamporojo.hipatia.data.catalog.search.SearchLanguages
import com.uncamporojo.hipatia.data.catalog.search.SearchRanker
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.filterCatalogBooks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Repositorio unificado de catálogo de Hipatia.
 *
 * Delega la búsqueda en [SearchManager] (Z-Library eAPI/web, LibGen, Anna's Archive, WeLib y fuentes abiertas),
 * enriquece los resultados con metadatos editoriales (Apple Books España, Google Books y OpenLibrary),
 * puntúa por relevancia/idioma y expone categorías y tendencias para la pantalla Explorador.
 */
class ShadowCatalogRepository(
    private val searchManager: SearchManager = SearchManager()
) {

    data class EditorialMetadataEntry(
        val title: String,
        val normalizedTitle: String,
        val author: String?,
        val normalizedAuthor: String,
        val synopsis: String?,
        val genre: String?,
        val coverUrl: String?,
        val pages: Int,
        val languageLabel: String = "Español",
        val sourceLabel: String = "Catálogo Editorial"
    )

    /**
     * Portada ligera para la vista Explorador (`Tendencias` / `Categorías`).
     * Al pulsarla, la UI lanza una búsqueda real en el catálogo por título/autor sin sobrecargar los espejos.
     */
    data class TrendingCoverItem(
        val id: String,
        val title: String,
        val author: String,
        val coverUrl: String?,
        val categoryLabel: String
    )

    companion object {
        private const val CONNECT_TIMEOUT_MS = 4000
        private const val READ_TIMEOUT_MS = 5500
        private const val MAX_SEARCH_CACHE_ENTRIES = 80

        private val searchResultsCache = ConcurrentHashMap<String, List<BookUiModel>>()
    private val spellingCorrections = ConcurrentHashMap<String, String>()
        private val trendingCoversCache = ConcurrentHashMap<String, List<TrendingCoverItem>>()
        private val bookDetailCache = ConcurrentHashMap<String, BookUiModel>()

        val SEARCH_STOPWORDS = setOf(
            "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al",
            "y", "e", "o", "u", "a", "en", "con", "por", "para", "sin", "sobre", "entre",
            "hacia", "hasta", "desde", "como", "mas", "pero", "sus", "mis", "tus",
            "este", "esta", "estos", "estas", "ese", "esa", "esos", "esas", "aquel", "aquella",
            "que", "cual", "quien", "cuyo", "cuya",
            "the", "of", "and", "in", "to", "for", "with", "on", "at", "from", "by", "an", "as"
        )

        val DISCOVERY_CATEGORIES: List<Pair<String, String>> = listOf(
            "Populares" to "novela literatura espanol",
            "Fantasía y Sci-Fi" to "fantasia ciencia ficcion",
            "Clásicos" to "clasicos literatura universal",
            "Filosofía e Historia" to "filosofia historia ensayo",
            "Misterio y Novela" to "misterio novela thriller",
            "Romance" to "novela romantica contemporanea",
            "Terror y Suspense" to "terror suspense horror",
            "Ciencia y Tecnología" to "ciencia divulgacion tecnologia"
        )

        private val LEADING_BRACKET_TAG_REGEX = Regex("""^\s*\[[^\]]{1,12}]\s*""")
        private val LEADING_LIBRO_PREFIX_REGEX = Regex("""^\s*Libro\s*:\s*(?:\((\d{4})\)\s*)?""", RegexOption.IGNORE_CASE)
        private val LEADING_OCEAN_PREFIX_REGEX = Regex("""^\s*_?Oceanof\s*PDF\.com[_\s]*""", RegexOption.IGNORE_CASE)
        private val TRAILING_AUTHOR_PAREN_REGEX = Regex("""^(.+?)\s*\(([A-ZÁÉÍÓÚÑ][a-záéíóúñA-ZÁÉÍÓÚÑ.\s-]{3,42})\)\s*$""")
        private val AUTHOR_YEAR_PREFIX_REGEX = Regex("""^([A-ZÁÉÍÓÚÑ][a-záéíóúñA-ZÁÉÍÓÚÑ.\s]{2,35})\s*\((\d{4})\)\s+(.+)$""")
        private val EDITION_PAREN_REGEX = Regex("""\s*\([^)]*(?:edici[oó]n|serie|saga|trilog[ií]a|cr[oó]nica|volumen|libro)[^)]*\)""", RegexOption.IGNORE_CASE)

        private val SUBJECT_TRANSLATION_MAP = mapOf(
            "fantasy" to "Fantasía",
            "science fiction" to "Ciencia Ficción",
            "sci-fi" to "Ciencia Ficción",
            "fiction" to "Narrativa",
            "history" to "Historia",
            "historical fiction" to "Novela Histórica",
            "philosophy" to "Filosofía",
            "mystery" to "Misterio",
            "thriller" to "Suspense",
            "detective" to "Novela Negra",
            "poetry" to "Poesía",
            "classic" to "Clásicos",
            "classics" to "Clásicos",
            "literature" to "Literatura",
            "spanish literature" to "Literatura Hispánica",
            "adventure" to "Aventuras",
            "biography" to "Biografía",
            "psychology" to "Psicología",
            "politics" to "Ensayo Político",
            "drama" to "Teatro y Drama",
            "horror" to "Terror",
            "romance" to "Novela Romántica"
        )

        private val IGNORED_SUBJECT_TOKENS = setOf(
            "accessible book", "protected daisy", "inlibrary", "lending library",
            "open library", "internet archive", "overdrive", "ebooks", "ebook",
            "books", "general", "text", "texts", "spanish", "espanol", "español"
        )

        /** Limpia las cachés en memoria de búsquedas, portadas trending y fichas enriquecidas. */
        fun clearCache() {
            searchResultsCache.clear()
            trendingCoversCache.clear()
            bookDetailCache.clear()
        }

        fun normalizeForMatch(text: String): String {
            val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            return decomposed
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun extractSearchTokens(query: String): List<String> {
            val normalized = normalizeForMatch(query)
            if (normalized.isBlank()) return emptyList()
            val rawTokens = normalized.split(" ").filter { it.isNotBlank() }
            val filtered = rawTokens.filter { it.length >= 3 && !SEARCH_STOPWORDS.contains(it) }
            if (filtered.isNotEmpty()) return filtered.distinct()
            return rawTokens
                .filter { it.length >= 2 && !SEARCH_STOPWORDS.contains(it) }
                .ifEmpty { rawTokens.filter { it.length >= 2 } }
                .distinct()
        }

        private fun containsWordOrPrefix(normalizedHaystack: String, token: String): Boolean {
            if (normalizedHaystack.isBlank() || token.isBlank()) return false
            val padded = " $normalizedHaystack "
            if (padded.contains(" $token ")) return true
            return token.length >= 4 && padded.contains(" $token")
        }

        fun authorsAreCompatible(authorA: String?, authorB: String?): Boolean {
            if (LibrarySanitizer.isPlaceholderAuthor(authorA) || LibrarySanitizer.isPlaceholderAuthor(authorB)) {
                return true
            }
            val normA = normalizeForMatch(authorA.orEmpty())
            val normB = normalizeForMatch(authorB.orEmpty())
            if (normA == normB || normA.contains(normB) || normB.contains(normA)) return true
            val tokensA = extractSearchTokens(normA)
            val tokensB = extractSearchTokens(normB)
            return tokensA.isNotEmpty() && tokensB.isNotEmpty() && tokensA.intersect(tokensB.toSet()).isNotEmpty()
        }

        fun titlesMatchClosely(normA: String, normB: String): Boolean {
            if (normA.isBlank() || normB.isBlank()) return false
            if (normA == normB) return true
            val tokensA = extractSearchTokens(normA)
            val tokensB = extractSearchTokens(normB)
            if (tokensA.isEmpty() || tokensB.isEmpty()) return false
            val minSize = minOf(tokensA.size, tokensB.size)
            val maxSize = maxOf(tokensA.size, tokensB.size)
            if (maxSize > minSize * 2 + 2) return false
            if (normA.length >= 6 && normB.length >= 6) {
                if ((normA.startsWith(normB) || normB.startsWith(normA)) && maxSize <= minSize + 3) return true
                if ((normA.contains(normB) || normB.contains(normA)) && maxSize <= minSize + 2) return true
            }
            val common = tokensA.toSet().intersect(tokensB.toSet()).size
            val union = tokensA.toSet().union(tokensB.toSet()).size
            val jaccard = if (union > 0) common.toFloat() / union.toFloat() else 0f
            return (common >= minSize && jaccard >= 0.55f) || jaccard >= 0.65f
        }

        fun isHistoricalAntiqueItem(book: BookUiModel): Boolean {
            val normGenre = normalizeForMatch(book.genre)
            val normTitle = normalizeForMatch(book.title)
            val normSyn = normalizeForMatch(book.synopsis)
            val titleWordCount = normTitle.split(" ").count { it.isNotBlank() }
            if (normGenre.contains("fondo antiguo") ||
                normGenre.contains("siglo xvi") ||
                normGenre.contains("siglo xvii") ||
                normGenre.contains("siglo xviii") ||
                normGenre.contains("siglo xix") ||
                normGenre.contains("blessed virgin") ||
                normGenre.contains("incunabula")
            ) {
                return true
            }
            if (titleWordCount >= 18) return true
            return normSyn.contains("imprenta de") ||
                normSyn.contains("digitized by google") ||
                normSyn.contains("folded leaf of plates") ||
                normSyn.contains("signatures pi1")
        }

        fun isBookRelevantToQuery(
            book: BookUiModel,
            normalizedQuery: String,
            queryTokens: List<String>,
            authorTokens: List<String> = emptyList(),
            fastDiscoveryMode: Boolean = false
        ): Boolean {
            if (fastDiscoveryMode || normalizedQuery.isBlank()) return true
            val normTitle = normalizeForMatch(book.title)
            val normAuthor = normalizeForMatch(book.author)
            val normGenre = normalizeForMatch(book.genre)
            val normMd5 = book.md5Hash.trim().lowercase(Locale.ROOT)
            if (normMd5.isNotBlank() && normMd5 == normalizedQuery) return true
            if (queryTokens.isEmpty()) return true

            val titleTokens = extractSearchTokens(normTitle)
            val titleAndAuthor = "$normTitle $normAuthor"
            val fullHaystack = "$normTitle $normAuthor $normGenre"
            val titleHits = queryTokens.count { containsWordOrPrefix(normTitle, it) }
            val authorHits = queryTokens.count { containsWordOrPrefix(normAuthor, it) }
            val primaryHits = queryTokens.count { containsWordOrPrefix(titleAndAuthor, it) }
            val totalHits = queryTokens.count { containsWordOrPrefix(fullHaystack, it) }

            val matchesDiscoveredAuthor = authorTokens.isNotEmpty() && authorTokens.all { containsWordOrPrefix(titleAndAuthor, it) }
            val hasConflictingKnownAuthor = authorTokens.isNotEmpty() &&
                !LibrarySanitizer.isPlaceholderAuthor(book.author) &&
                !authorsAreCompatible(book.author, authorTokens.joinToString(" "))
            val isBaroqueLongTitle = titleTokens.size >= 10 && titleTokens.size > queryTokens.size * 3

            if (isHistoricalAntiqueItem(book) && !matchesDiscoveredAuthor && normTitle != normalizedQuery &&
                (hasConflictingKnownAuthor || isBaroqueLongTitle || !normTitle.startsWith(normalizedQuery))
            ) {
                return false
            }
            if (hasConflictingKnownAuthor && isBaroqueLongTitle) return false

            val startsWithPhrase = normTitle.startsWith(normalizedQuery)
            val containsPhrase = normTitle.contains(normalizedQuery) && (startsWithPhrase || !isBaroqueLongTitle)
            if (containsPhrase && !(hasConflictingKnownAuthor && titleTokens.size > queryTokens.size + 3)) return true
            if (normAuthor.contains(normalizedQuery)) return true

            val titleCoverage = if (titleTokens.isNotEmpty()) titleHits.toFloat() / titleTokens.size.toFloat() else 0f
            return when (queryTokens.size) {
                1 -> matchesDiscoveredAuthor ||
                    ((!hasConflictingKnownAuthor || titleTokens.size <= 3) &&
                        ((titleHits >= 1 && (titleTokens.size <= 5 || titleCoverage >= 0.25f)) ||
                            authorHits >= 1 ||
                            (totalHits >= 1 && !hasConflictingKnownAuthor && !isBaroqueLongTitle)))
                2 -> (primaryHits >= 2 && (!isBaroqueLongTitle || matchesDiscoveredAuthor) && !(hasConflictingKnownAuthor && titleTokens.size > 4)) ||
                    (titleHits >= 1 && matchesDiscoveredAuthor) ||
                    authorHits >= 2
                else -> {
                    val minPrimary = ((queryTokens.size * 2) + 2) / 3
                    ((primaryHits >= minPrimary || titleHits >= 2) &&
                        (!isBaroqueLongTitle || matchesDiscoveredAuthor) &&
                        !(hasConflictingKnownAuthor && titleCoverage < 0.45f)) ||
                        (titleHits >= 1 && matchesDiscoveredAuthor)
                }
            }
        }

        fun formatSubjectTags(rawSubjects: List<String>, title: String = ""): String? {
            val cleanTags = LinkedHashSet<String>()
            for (raw in rawSubjects) {
                for (piece in raw.split(';', ',', '/', '|')) {
                    val trimmed = LibrarySanitizer.stripHtmlAndNormalize(piece, "")
                        .replace(Regex("\\s*--\\s*.*$"), "")
                        .trim()
                    if (trimmed.length !in 3..34) continue
                    val lower = trimmed.lowercase(Locale.ROOT)
                    if (IGNORED_SUBJECT_TOKENS.any { lower == it || lower.contains("printdisabled") }) continue
                    val translated = SUBJECT_TRANSLATION_MAP[lower]
                        ?: SUBJECT_TRANSLATION_MAP.entries.firstOrNull { lower.contains(it.key) }?.value
                        ?: trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
                    if (translated.isNotBlank() && !translated.equals("Libros", ignoreCase = true)) {
                        cleanTags.add(translated)
                    }
                    if (cleanTags.size >= 2) break
                }
                if (cleanTags.size >= 2) break
            }
            if (cleanTags.isEmpty() && title.isNotBlank()) {
                val sample = normalizeForMatch(title)
                when {
                    sample.contains("fantasia") || sample.contains("mistborn") || sample.contains("viento") -> cleanTags.add("Fantasía")
                    sample.contains("filosofia") || sample.contains("platon") || sample.contains("nietzsche") -> cleanTags.add("Filosofía")
                    sample.contains("historia") || sample.contains("imperio") -> cleanTags.add("Historia")
                    sample.contains("misterio") || sample.contains("crimen") -> cleanTags.add("Misterio")
                }
            }
            return cleanTags.take(2).joinToString(" · ").takeIf { it.isNotBlank() }
        }

        fun cleanRawArchiveTitleAndAuthor(rawTitle: String, rawAuthor: String?): Pair<String, String?> {
            var workingTitle = rawTitle
                .replace(LEADING_BRACKET_TAG_REGEX, "")
                .replace(LEADING_LIBRO_PREFIX_REGEX, "")
                .replace(LEADING_OCEAN_PREFIX_REGEX, "")
                .replace(Regex("\\s+"), " ")
                .trim()
            var effectiveAuthor = rawAuthor?.takeIf { !LibrarySanitizer.isPlaceholderAuthor(it) }

            val prefixMatch = AUTHOR_YEAR_PREFIX_REGEX.find(workingTitle)
            if (prefixMatch != null && prefixMatch.groupValues[3].trim().length >= 3) {
                val extractedAuthor = prefixMatch.groupValues[1].trim()
                workingTitle = prefixMatch.groupValues[3].trim()
                if (effectiveAuthor == null && !LibrarySanitizer.isPlaceholderAuthor(extractedAuthor)) {
                    effectiveAuthor = extractedAuthor
                }
            } else {
                val trailingMatch = TRAILING_AUTHOR_PAREN_REGEX.find(workingTitle)
                if (trailingMatch != null) {
                    val candidateTitle = trailingMatch.groupValues[1].trim()
                    val candidateAuthor = trailingMatch.groupValues[2].trim()
                    val lower = candidateAuthor.lowercase(Locale.ROOT)
                    val isEditionNote = listOf("edici", "volumen", "libro", "trilog", "saga", "epub", "pdf", "spanish", "español", "novel")
                        .any { lower.contains(it) }
                    if (!isEditionNote && candidateTitle.length >= 3 && candidateAuthor.contains(" ")) {
                        workingTitle = candidateTitle
                        if (effectiveAuthor == null && !LibrarySanitizer.isPlaceholderAuthor(candidateAuthor)) {
                            effectiveAuthor = candidateAuthor
                        }
                    }
                }
            }
            return workingTitle to effectiveAuthor
        }

        fun resolveLanguageLabel(
            rawLanguage: String?,
            collections: List<String>,
            title: String,
            identifier: String
        ): String {
            val lang = rawLanguage.orEmpty().trim().lowercase(Locale.ROOT)
            val joinedCols = collections.joinToString(" ").lowercase(Locale.ROOT)
            when {
                lang == "spa" || lang == "es" || lang.contains("spanish") || lang.contains("español") ||
                    lang.contains("castellano") || joinedCols.contains("booksbylanguage_spanish") -> return "Español"
                lang == "eng" || lang == "en" || lang.contains("english") || joinedCols.contains("booksbylanguage_english") -> return "Inglés"
                lang == "por" || lang == "pt" || lang.contains("portuguese") || joinedCols.contains("booksbylanguage_portuguese") -> return "Portugués"
                lang == "fre" || lang == "fra" || lang == "fr" || lang.contains("french") || joinedCols.contains("booksbylanguage_french") -> return "Francés"
                lang == "ger" || lang == "deu" || lang == "de" || lang.contains("german") || joinedCols.contains("booksbylanguage_german") -> return "Alemán"
                lang == "ita" || lang == "it" || lang.contains("italian") || joinedCols.contains("booksbylanguage_italian") -> return "Italiano"
                lang == "cat" || lang == "ca" || lang.contains("catalan") -> return "Catalán"
                lang == "rum" || lang == "ron" || lang == "ro" || lang.contains("romanian") ||
                    joinedCols.contains("booksbylanguage_romanian") || joinedCols.contains("sisi_papi_archive") -> return "Rumano"
            }
            val padded = " ${normalizeForMatch("$title $identifier")} "
            if (listOf(" nascuti ", " ceata ", " arhiva ", " luminii ").any { padded.contains(it) }) return "Rumano"
            val esScore = listOf(" el ", " la ", " los ", " las ", " del ", " de la ", " nacidos ", " bruma ", " imperio ", " heroe ", " nombre ", " viento ").count { padded.contains(it) }
            val enScore = listOf(" the ", " of ", " and ", " book ", " books ", " handbook ", " mistborn ", " stormlight ").count { padded.contains(it) }
            return when {
                esScore > enScore -> "Español"
                enScore > esScore -> "Inglés"
                lang.isNotBlank() -> lang.uppercase(Locale.ROOT)
                else -> "Idioma no especificado"
            }
        }

        fun buildInternetArchiveLuceneQuery(
            query: String,
            spanishOnly: Boolean,
            fastDiscoveryMode: Boolean = false
        ): String {
            val cleanQuery = query.replace(Regex("[\"&|!(){}\\[\\]^~*?:\\\\/]"), " ").replace(Regex("\\s+"), " ").trim()
            if (cleanQuery.isBlank()) return ""
            val langClause = if (spanishOnly) " AND (language:(spa OR es OR Spanish) OR collection:booksbylanguage_spanish)" else ""
            val baseFilter = """mediatype:texts AND format:(EPUB OR PDF OR "Text PDF" OR "Additional Text PDF" OR "DjVuTXT") AND -collection:printdisabled AND -collection:inlibrary$langClause"""
            if (fastDiscoveryMode) {
                return """$baseFilter AND (title:($cleanQuery) OR creator:($cleanQuery) OR subject:($cleanQuery) OR ($cleanQuery))"""
            }
            val tokens = extractSearchTokens(cleanQuery)
            if (tokens.isEmpty()) return """$baseFilter AND (title:("$cleanQuery") OR creator:("$cleanQuery") OR ("$cleanQuery"))"""
            if (tokens.size == 1) return """$baseFilter AND (title:(${tokens.first()}) OR creator:(${tokens.first()}) OR (${tokens.first()}))"""
            val allAnd = tokens.joinToString(" AND ")
            val tailPairAnd = if (tokens.size >= 3) tokens.takeLast(2).joinToString(" AND ") else null
            val clauses = buildList {
                add("""title:("$cleanQuery")""")
                add("""title:($allAnd)""")
                add("""creator:($allAnd)""")
                add("""($allAnd)""")
                if (tailPairAnd != null) {
                    add("""title:($tailPairAnd)""")
                    add("""($tailPairAnd)""")
                }
            }
            return "$baseFilter AND (${clauses.joinToString(" OR ")})"
        }

        fun parseInternetArchiveSearchJson(jsonString: String): List<BookUiModel> {
            if (jsonString.isBlank()) return emptyList()
            return runCatching {
                val docs = JSONObject(jsonString).optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
                buildList {
                    for (i in 0 until minOf(docs.length(), 25)) {
                        val doc = docs.optJSONObject(i) ?: continue
                        val identifier = doc.optString("identifier", "").trim()
                        val rawTitle = doc.optString("title", "").trim()
                        if (identifier.isBlank() || rawTitle.isBlank()) continue
                        val collections = extractStringList(doc, "collection")
                        if (collections.any { it.equals("printdisabled", true) || it.equals("inlibrary", true) }) continue
                        val formats = extractStringList(doc, "format").mapNotNull { fmt ->
                            val upper = fmt.uppercase(Locale.ROOT)
                            when {
                                upper.contains("ENCRYPTED") -> null
                                upper.contains("EPUB") || upper.contains("DJVUTXT") -> "EPUB"
                                upper.contains("PDF") -> "PDF"
                                else -> null
                            }
                        }.distinct()
                        if (formats.isEmpty()) continue
                        val (cleanTitle, cleanCreator) = cleanRawArchiveTitleAndAuthor(rawTitle, extractFirstString(doc, "creator"))
                        val downloadsCount = doc.optInt("downloads", 0).coerceAtLeast(0)
                        val itemSize = doc.optLong("item_size", 0L)
                        val sizeMb = if (itemSize > 0L) String.format(Locale.US, "%.1f MB", (itemSize / (1024.0 * 1024.0)).coerceIn(0.3, 38.0)) else "2.4 MB"
                        val isZlibMirror = identifier.contains("z-lib", true) || identifier.contains("epublibre", true) || collections.any { it.contains("zlib", true) }
                        val book = LibrarySanitizer.normalizeShadowBook(
                            id = "ia_$identifier",
                            rawTitle = cleanTitle,
                            rawAuthor = cleanCreator,
                            rawGenre = formatSubjectTags(extractStringList(doc, "subject"), cleanTitle),
                            rawSynopsis = extractFirstString(doc, "description"),
                            rawPages = doc.optInt("imagecount", 0).takeIf { it in 12..4000 },
                            rawFormats = formats,
                            md5Hash = doc.optString("btih", "").take(32).padEnd(32, 'a'),
                            mirrorUrls = listOf("https://archive.org/metadata/$identifier"),
                            languageLabel = resolveLanguageLabel(extractFirstString(doc, "language"), collections, cleanTitle, identifier),
                            fileSizeLabel = sizeMb,
                            sourceLabel = if (isZlibMirror) "Z-Library" else "Internet Archive",
                            coverUrl = "https://archive.org/services/img/$identifier"
                        )
                        add(book)
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun parseAppleBooksSearchJson(jsonString: String, defaultLanguage: String = "Español"): List<EditorialMetadataEntry> {
            if (jsonString.isBlank()) return emptyList()
            return runCatching {
                val results = JSONObject(jsonString).optJSONArray("results") ?: return emptyList()
                buildList {
                    for (i in 0 until results.length()) {
                        val item = results.optJSONObject(i) ?: continue
                        val rawTitle = item.optString("trackName", "").trim()
                        if (rawTitle.isBlank()) continue
                        val cleanTitle = rawTitle.replace(EDITION_PAREN_REGEX, "").trim().ifBlank { rawTitle }
                        val author = item.optString("artistName", "").trim().takeIf { !LibrarySanitizer.isPlaceholderAuthor(it) }
                        val synopsis = LibrarySanitizer.stripHtmlAndNormalize(item.optString("description", ""), "").takeIf { it.length >= 40 }
                        val genre = formatSubjectTags(extractStringList(item, "genres"), cleanTitle)
                        val cover = item.optString("artworkUrl100", "").trim()
                            .replace("100x100bb", "400x400bb")
                            .takeIf { LibrarySanitizer.isSafeHttpsUrl(it) }
                        val detectedLang = detectSynopsisLanguage(synopsis, defaultLanguage)
                        add(
                            EditorialMetadataEntry(
                                title = cleanTitle,
                                normalizedTitle = normalizeForMatch(cleanTitle),
                                author = author,
                                normalizedAuthor = normalizeForMatch(author.orEmpty()),
                                synopsis = synopsis,
                                genre = genre,
                                coverUrl = cover,
                                pages = 0,
                                languageLabel = detectedLang,
                                sourceLabel = "Apple Books"
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun parseGoogleBooksSearchJson(jsonString: String): List<EditorialMetadataEntry> {
            if (jsonString.isBlank()) return emptyList()
            return runCatching {
                val items = JSONObject(jsonString).optJSONArray("items") ?: return emptyList()
                buildList {
                    for (i in 0 until items.length()) {
                        val info = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: continue
                        val rawTitle = info.optString("title", "").trim()
                        if (rawTitle.isBlank()) continue
                        val cleanTitle = rawTitle.replace(EDITION_PAREN_REGEX, "").trim().ifBlank { rawTitle }
                        val authors = extractStringList(info, "authors")
                            .filter { !LibrarySanitizer.isPlaceholderAuthor(it) }
                            .joinToString(", ")
                            .takeIf { it.isNotBlank() }
                        val synopsis = LibrarySanitizer.stripHtmlAndNormalize(
                            info.optString("description", ""),
                            ""
                        ).takeIf { it.length >= 40 }
                        val genre = formatSubjectTags(extractStringList(info, "categories"), cleanTitle)
                        val imageLinks = info.optJSONObject("imageLinks")
                        val rawCover = imageLinks?.optString("thumbnail", "")?.trim()
                            ?.ifBlank { imageLinks.optString("smallThumbnail", "").trim() }
                            ?.replace("http://", "https://", ignoreCase = true)
                            ?.takeIf { LibrarySanitizer.isSafeHttpsUrl(it) }
                        val pages = info.optInt("pageCount", 0).takeIf { it in 12..6000 } ?: 0
                        val langCode = info.optString("language", "").trim()
                        val languageLabel = if (langCode.isNotBlank()) {
                            resolveLanguageLabel(langCode, emptyList(), cleanTitle, "")
                        } else {
                            "Sin especificar"
                        }
                        add(
                            EditorialMetadataEntry(
                                title = cleanTitle,
                                normalizedTitle = normalizeForMatch(cleanTitle),
                                author = authors,
                                normalizedAuthor = normalizeForMatch(authors.orEmpty()),
                                synopsis = synopsis,
                                genre = genre,
                                coverUrl = rawCover,
                                pages = pages,
                                languageLabel = languageLabel,
                                sourceLabel = "Google Books"
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun parseOpenLibraryWorkDescription(jsonString: String): String? {
            if (jsonString.isBlank()) return null
            return runCatching {
                val root = JSONObject(jsonString)
                val rawDesc = when (val descNode = root.opt("description")) {
                    is String -> descNode
                    is JSONObject -> descNode.optString("value", "")
                    else -> ""
                }
                LibrarySanitizer.stripHtmlAndNormalize(rawDesc, "")
                    .takeIf { it.length >= 40 }
            }.getOrNull()
        }

        fun parseOpenLibrarySearchEditorialJson(jsonString: String): List<Pair<EditorialMetadataEntry, String?>> {
            if (jsonString.isBlank()) return emptyList()
            return runCatching {
                val docs = JSONObject(jsonString).optJSONArray("docs") ?: return emptyList()
                buildList {
                    for (i in 0 until minOf(docs.length(), 6)) {
                        val doc = docs.optJSONObject(i) ?: continue
                        val rawTitle = doc.optString("title", "").trim()
                        if (rawTitle.isBlank()) continue
                        val cleanTitle = rawTitle.replace(EDITION_PAREN_REGEX, "").trim().ifBlank { rawTitle }
                        val author = extractFirstString(doc, "author_name")
                            ?.takeIf { !LibrarySanitizer.isPlaceholderAuthor(it) }
                        val coverId = doc.optLong("cover_i", 0L).takeIf { it > 0L }
                        val coverUrl = coverId?.let { "https://covers.openlibrary.org/b/id/$it-M.jpg" }
                        val pages = doc.optInt("number_of_pages_median", 0).takeIf { it in 12..6000 } ?: 0
                        val genre = formatSubjectTags(extractStringList(doc, "subject"), cleanTitle)
                        val workKey = doc.optString("key", "").trim()
                            .takeIf { it.startsWith("/works/") }
                        val firstSentence = extractFirstString(doc, "first_sentence")
                            ?.let { LibrarySanitizer.stripHtmlAndNormalize(it, "") }
                            ?.takeIf { it.length >= 40 }
                        val entry = EditorialMetadataEntry(
                            title = cleanTitle,
                            normalizedTitle = normalizeForMatch(cleanTitle),
                            author = author,
                            normalizedAuthor = normalizeForMatch(author.orEmpty()),
                            synopsis = firstSentence,
                            genre = genre,
                            coverUrl = coverUrl,
                            pages = pages,
                            languageLabel = "Sin especificar",
                            sourceLabel = "OpenLibrary"
                        )
                        add(entry to workKey)
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun mergeEditorialMetadata(
            book: BookUiModel,
            candidates: List<EditorialMetadataEntry>
        ): BookUiModel {
            if (candidates.isEmpty()) return book
            val normBookTitle = normalizeForMatch(book.title)
            val bookHasRealAuthor = !LibrarySanitizer.isPlaceholderAuthor(book.author)
            val bookNeedsSynopsis = LibrarySanitizer.isPlaceholderSynopsis(book.synopsis, book.title)

            val matching = candidates.filter { entry ->
                val titleMatches = entry.normalizedTitle.isNotBlank() &&
                    titlesMatchClosely(normBookTitle, entry.normalizedTitle)
                val authorMatches = !bookHasRealAuthor ||
                    entry.author.isNullOrBlank() ||
                    authorsAreCompatible(book.author, entry.author)
                titleMatches && authorMatches
            }
            if (matching.isEmpty()) return book

            val targetLanguage = book.languageLabel.trim()
                .takeIf { it.isNotBlank() && !it.equals("Sin especificar", ignoreCase = true) }
            val preferredLanguage = targetLanguage ?: "Español"

            val bestForSynopsis = matching
                .filter { entry ->
                    if (LibrarySanitizer.isPlaceholderSynopsis(entry.synopsis, book.title)) return@filter false
                    if (targetLanguage != null) {
                        val entryLang = detectSynopsisLanguage(entry.synopsis, entry.languageLabel)
                        if (!entryLang.equals("Sin especificar", ignoreCase = true) &&
                            !entryLang.equals(targetLanguage, ignoreCase = true)
                        ) {
                            return@filter false
                        }
                    }
                    true
                }
                .maxByOrNull { entry ->
                    var score = 0
                    if (entry.sourceLabel == ZLibraryEapiClient.SOURCE_LABEL) score += 40
                    if (entry.sourceLabel == "Apple Books") score += 35
                    if (entry.sourceLabel == "Google Books") score += 30
                    val entryLang = detectSynopsisLanguage(entry.synopsis, entry.languageLabel)
                    if (entryLang.equals(preferredLanguage, ignoreCase = true)) score += 45
                    else if (entryLang.equals("Español", ignoreCase = true)) score += 20
                    if (!entry.author.isNullOrBlank() && bookHasRealAuthor && authorsAreCompatible(book.author, entry.author)) {
                        score += 10
                    }
                    score + (entry.synopsis?.length ?: 0).coerceAtMost(600) / 60
                }

            val finalSynopsis = when {
                bookNeedsSynopsis && bestForSynopsis?.synopsis != null -> bestForSynopsis.synopsis
                LibrarySanitizer.isCorruptOrIllegibleText(book.synopsis) -> {
                    "Sinopsis no disponible en la ficha original. Puedes descargar la edición digital o abrirla directamente en el lector integrado."
                }
                else -> book.synopsis
            }
            val finalAuthor = if (!bookHasRealAuthor) {
                matching.firstNotNullOfOrNull { it.author?.takeIf { a -> !LibrarySanitizer.isPlaceholderAuthor(a) } }
                    ?: book.author
            } else {
                book.author
            }
            val finalPages = if (book.pages <= 0) {
                bestForSynopsis?.pages?.takeIf { it > 0 }
                    ?: matching.firstOrNull { it.pages > 0 }?.pages
                    ?: 0
            } else {
                book.pages
            }
            val finalGenre = if (book.genre.isBlank() ||
                book.genre.equals("Literatura General", ignoreCase = true) ||
                book.genre.equals("Tendencias", ignoreCase = true)
            ) {
                matching.firstNotNullOfOrNull { it.genre?.takeIf { g -> g.isNotBlank() } } ?: book.genre
            } else {
                book.genre
            }
            val finalCover = if (book.coverUrl.isNullOrBlank()) {
                matching.firstNotNullOfOrNull { it.coverUrl?.takeIf { c -> LibrarySanitizer.isSafeHttpsUrl(c) } }
            } else {
                book.coverUrl
            }

            return book.copy(
                author = finalAuthor,
                genre = finalGenre,
                synopsis = finalSynopsis,
                pages = finalPages,
                coverUrl = finalCover,
                hasCompleteMetadata = !LibrarySanitizer.isPlaceholderAuthor(finalAuthor) &&
                    !LibrarySanitizer.isPlaceholderSynopsis(finalSynopsis, book.title) &&
                    finalPages > 0
            )
        }

        fun detectSynopsisLanguage(synopsis: String?, fallback: String): String {
            val text = synopsis?.trim().orEmpty()
            if (text.length < 30) return fallback
            val tokens = Regex("""\p{L}+""").findAll(text.lowercase(Locale.ROOT)).map { it.value }.toList()
            if (tokens.size < 6) return fallback
            val esHits = tokens.count { it in setOf("el", "los", "las", "del", "que", "en", "por", "para", "con", "su", "sus", "como", "más", "pero") }
            val enHits = tokens.count { it in setOf("the", "and", "of", "to", "in", "is", "that", "for", "with", "his", "her", "from", "this", "was") }
            val frHits = tokens.count { it in setOf("le", "les", "des", "du", "est", "dans", "pour", "avec", "qui", "que", "sur", "une", "pas", "sont") }
            val itHits = tokens.count { it in setOf("è", "che", "il", "lo", "gli", "del", "della", "nel", "nella", "per", "con", "non", "sono", "più", "seguito", "cui") }
            val ptHits = tokens.count { it in setOf("não", "uma", "para", "com", "dos", "das", "por", "como", "mais", "seu", "sua", "entre", "sobre") }
            val deHits = tokens.count { it in setOf("der", "die", "das", "und", "den", "von", "zu", "mit", "ein", "eine", "ist", "auf") }
            val maxHits = maxOf(esHits, enHits, frHits, itHits, ptHits, deHits)
            if (maxHits < 2) return fallback
            return when (maxHits) {
                esHits -> "Español"
                enHits -> "Inglés"
                frHits -> "Francés"
                itHits -> "Italiano"
                ptHits -> "Portugués"
                deHits -> "Alemán"
                else -> fallback
            }
        }

        fun languageLabelToIsoCode(label: String): String? = when (label.trim().lowercase(Locale.ROOT)) {
            "español", "espanol", "spanish", "es" -> "es"
            "inglés", "ingles", "english", "en" -> "en"
            "francés", "frances", "french", "fr" -> "fr"
            "alemán", "aleman", "german", "de" -> "de"
            "italiano", "italian", "it" -> "it"
            "portugués", "portugues", "portuguese", "pt" -> "pt"
            else -> null
        }

        fun languageLabelToAppleCountry(label: String): String = when (languageLabelToIsoCode(label)) {
            "en" -> "us"
            "fr" -> "fr"
            "de" -> "de"
            "it" -> "it"
            "pt" -> "pt"
            else -> "es"
        }

        fun languageLabelToOpenLibraryCode(label: String): String? = when (languageLabelToIsoCode(label)) {
            "es" -> "spa"
            "en" -> "eng"
            "fr" -> "fre"
            "de" -> "ger"
            "it" -> "ita"
            "pt" -> "por"
            else -> null
        }

        fun parseGutendexSearchJson(jsonString: String): List<BookUiModel> {
            if (jsonString.isBlank()) return emptyList()
            return runCatching {
                val results = JSONObject(jsonString).optJSONArray("results") ?: return emptyList()
                buildList {
                    for (i in 0 until minOf(results.length(), 15)) {
                        val item = results.optJSONObject(i) ?: continue
                        val gId = item.optInt("id", 0)
                        val title = item.optString("title", "").trim()
                        if (gId <= 0 || title.isBlank()) continue
                        val rawAuthor = item.optJSONArray("authors")?.optJSONObject(0)?.optString("name", "")
                        val author = normalizeInvertedAuthor(rawAuthor)
                        val formatsObj = item.optJSONObject("formats") ?: continue
                        var epubUrl: String? = null
                        var coverUrl: String? = null
                        val keys = formatsObj.keys()
                        while (keys.hasNext()) {
                            val mime = keys.next()
                            val httpsUrl = formatsObj.optString(mime, "").trim().replaceFirst("http://", "https://")
                            if (!LibrarySanitizer.isSafeHttpsUrl(httpsUrl)) continue
                            if (epubUrl == null && mime.startsWith("application/epub", true)) epubUrl = httpsUrl
                            else if (coverUrl == null && mime.startsWith("image/jpeg", true)) coverUrl = httpsUrl
                        }
                        if (epubUrl == null) continue
                        val langs = extractStringList(item, "languages")
                        val detectedLang = resolveLanguageLabel(
                            if (langs.any { it.equals("es", true) }) "es" else langs.firstOrNull(),
                            emptyList(), title, "gutenberg_$gId"
                        )
                        val pseudoMd5 = "gutenberg_$gId".toByteArray(StandardCharsets.UTF_8)
                            .fold("") { acc, b -> acc + "%02x".format(b) }.padEnd(32, '0').take(32)
                        val book = LibrarySanitizer.normalizeShadowBook(
                            id = "gb_$gId",
                            rawTitle = title,
                            rawAuthor = author,
                            rawGenre = formatSubjectTags(extractStringList(item, "subjects") + extractStringList(item, "bookshelves"), title),
                            rawSynopsis = null,
                            rawPages = null,
                            rawFormats = listOf("EPUB"),
                            md5Hash = pseudoMd5,
                            mirrorUrls = listOf(epubUrl),
                            languageLabel = detectedLang,
                            fileSizeLabel = "0.9 MB",
                            sourceLabel = "Project Gutenberg",
                            coverUrl = coverUrl
                        )
                        add(book)
                    }
                }
            }.getOrDefault(emptyList())
        }

        internal fun fetchInternetArchiveDirect(query: String, spanishOnly: Boolean, maxRows: Int = 18): List<BookUiModel> {
            val lucene = buildInternetArchiveLuceneQuery(query, spanishOnly, fastDiscoveryMode = false)
            if (lucene.isBlank()) return emptyList()
            val encoded = URLEncoder.encode(lucene, StandardCharsets.UTF_8.name())
            val url = "https://archive.org/advancedsearch.php?q=$encoded&fl[]=identifier,title,creator,description,format,language,item_size,imagecount,subject,btih,collection,downloads&rows=$maxRows&output=json"
            val res = HipatiaHttpClient.executeGet(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
            val body = res.takeIf { it.statusCode in 200..299 }?.body ?: return emptyList()
            return parseInternetArchiveSearchJson(body)
        }

        internal fun fetchGutendexDirect(query: String): List<BookUiModel> {
            val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val res = HipatiaHttpClient.executeGet("https://gutendex.com/books/?search=$encoded", 3500, 4500)
            val body = res.takeIf { it.statusCode in 200..299 }?.body ?: return emptyList()
            return parseGutendexSearchJson(body)
        }

        internal fun fetchOpenLibraryDirect(query: String, maxRows: Int = 18): List<BookUiModel> {
            val clean = query.trim()
            if (clean.length < 2) return emptyList()
            val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
            val url = "https://openlibrary.org/search.json?q=$encoded&limit=$maxRows&fields=key,title,author_name,cover_i,first_publish_year,number_of_pages_median,language,ia,subject,first_sentence"
            val res = HipatiaHttpClient.executeGet(url, 3500, 5500)
            val body = res.takeIf { it.statusCode in 200..299 }?.body ?: return emptyList()
            return runCatching {
                val docs = JSONObject(body).optJSONArray("docs") ?: return emptyList()
                buildList {
                    for (i in 0 until docs.length()) {
                        val doc = docs.optJSONObject(i) ?: continue
                        val rawTitle = doc.optString("title", "").trim()
                        if (rawTitle.isBlank()) continue
                        val title = rawTitle.replace(EDITION_PAREN_REGEX, "").trim().ifBlank { rawTitle }
                        val author = extractFirstString(doc, "author_name")
                        val coverId = doc.optLong("cover_i", 0L).takeIf { it > 0L }
                        val coverUrl = coverId?.let { "https://covers.openlibrary.org/b/id/$it-M.jpg" }
                        val pages = doc.optInt("number_of_pages_median", 0).takeIf { it in 12..6000 }
                        val langs = extractStringList(doc, "language")
                        val langCode = when {
                            langs.any { it.equals("spa", true) || it.equals("es", true) } -> "es"
                            langs.any { it.equals("eng", true) || it.equals("en", true) } -> "en"
                            else -> langs.firstOrNull()
                        }
                        val detectedLang = resolveLanguageLabel(langCode, emptyList(), title, doc.optString("key"))
                        val workKey = doc.optString("key", "").trim().takeIf { it.startsWith("/works/") }
                        val iaId = extractStringList(doc, "ia")
                            .firstOrNull { it.matches(Regex("[A-Za-z0-9._-]{4,120}")) }
                        val mirrorUrls = if (iaId != null) {
                            listOf(
                                "https://archive.org/download/$iaId/$iaId.epub",
                                "https://archive.org/download/$iaId/$iaId.pdf",
                                "https://archive.org/details/$iaId"
                            )
                        } else if (workKey != null) {
                            listOf("https://openlibrary.org$workKey")
                        } else {
                            emptyList()
                        }
                        val formats = if (iaId != null) listOf("EPUB", "PDF") else emptyList()
                        val firstSentence = extractFirstString(doc, "first_sentence")
                            ?.let { LibrarySanitizer.stripHtmlAndNormalize(it, "") }
                            ?.takeIf { it.length >= 24 }
                        val stableKey = workKey ?: "ol_${title.lowercase(Locale.ROOT)}_${author.orEmpty().lowercase(Locale.ROOT)}"
                        val pseudoMd5 = stableKey.toByteArray(StandardCharsets.UTF_8)
                            .fold("") { acc, b -> acc + "%02x".format(b) }.padEnd(32, '0').take(32)
                        add(
                            LibrarySanitizer.normalizeShadowBook(
                                id = "ol_${pseudoMd5.take(12)}",
                                rawTitle = title,
                                rawAuthor = author,
                                rawGenre = formatSubjectTags(extractStringList(doc, "subject"), title),
                                rawSynopsis = firstSentence,
                                rawPages = pages,
                                rawFormats = formats,
                                md5Hash = pseudoMd5,
                                mirrorUrls = mirrorUrls,
                                languageLabel = detectedLang,
                                fileSizeLabel = if (iaId != null) "Archive" else "Ficha",
                                sourceLabel = if (iaId != null) "OpenLibrary · Archive" else "OpenLibrary",
                                coverUrl = coverUrl
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun normalizeInvertedAuthor(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            val commaIdx = trimmed.indexOf(',')
            if (commaIdx <= 0 || commaIdx >= trimmed.length - 1) return trimmed
            val last = trimmed.substring(0, commaIdx).trim()
            val first = trimmed.substring(commaIdx + 1).trim()
            return if (first.isBlank() || last.isBlank()) trimmed else "$first $last".replace(Regex("\\s+"), " ").trim()
        }

        private fun extractFirstString(obj: JSONObject, key: String): String? {
            val arr = obj.optJSONArray(key)
            if (arr != null && arr.length() > 0) return arr.optString(0).takeIf { it.isNotBlank() }
            return obj.optString(key, "").takeIf { it.isNotBlank() }
        }

        private fun extractStringList(obj: JSONObject, key: String): List<String> {
            val arr = obj.optJSONArray(key)
            if (arr != null) {
                return buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i, "").trim()
                        if (item.isNotBlank()) add(item)
                    }
                }
            }
            val single = obj.optString(key, "").trim()
            return if (single.isNotBlank()) listOf(single) else emptyList()
        }

        private fun putBoundedCache(key: String, value: List<BookUiModel>) {
            if (searchResultsCache.size >= MAX_SEARCH_CACHE_ENTRIES) {
                searchResultsCache.keys().asSequence().firstOrNull()?.let { searchResultsCache.remove(it) }
            }
            searchResultsCache[key] = value
        }
    }

    /**
     * Obtiene sugerencias de autocompletado mediante [GoogleSuggestApi].
     */
    suspend fun fetchSuggestions(query: String): List<String> = GoogleSuggestApi.fetchSuggestions(query)

    /**
     * Obtiene portadas ligeras para `Tendencias` y `Categorías` usando OpenLibrary (`/trending/daily.json`,
     * `/subjects/{slug}.json`) y Apple Books España, sin lanzar búsquedas sobre LibGen/Z-Library/Anna's/WeLib.
     */
    suspend fun fetchTrendingCovers(
        categoryLabel: String,
        seedOffset: Int = 0,
        forceRefresh: Boolean = false
    ): List<TrendingCoverItem> = withContext(Dispatchers.IO) {
        val cleanCategory = categoryLabel.trim().ifBlank { DISCOVERY_CATEGORIES.first().first }
        if (forceRefresh) {
            trendingCoversCache.remove(cleanCategory)
        } else {
            val cached = trendingCoversCache[cleanCategory]
            if (!cached.isNullOrEmpty()) {
                return@withContext rotateTrendingList(cached, seedOffset)
            }
        }

        val (subjectSlug, appleTerm) = when (cleanCategory) {
            "Fantasía y Sci-Fi" -> "fantasy" to "fantasia ciencia ficcion"
            "Clásicos" -> "classic_literature" to "clasicos literatura universal"
            "Filosofía e Historia" -> "philosophy" to "filosofia historia"
            "Misterio y Novela" -> "mystery_and_detective_stories" to "misterio novela negra"
            "Romance" -> "romance" to "novela romantica"
            "Terror y Suspense" -> "horror" to "terror suspense"
            "Ciencia y Tecnología" -> "science" to "ciencia divulgacion tecnologia"
            else -> null to if (seedOffset % 2 == 0) "novela ficcion bestseller" else "libros recomendados espanol"
        }

        val subjectOffset = (kotlin.math.abs(seedOffset) % 3) * 12

        coroutineScope {
            val openLibraryDeferred = async {
                if (subjectSlug == null) {
                    fetchOpenLibraryTrendingJson().ifEmpty {
                        fetchOpenLibraryTrendingJson("https://openlibrary.org/trending/weekly.json?limit=30")
                    }
                } else {
                    fetchOpenLibrarySubjectJson(subjectSlug, subjectOffset)
                }
            }
            val appleDeferred = async { fetchAppleBooksSpain(appleTerm) }

            val olItems = openLibraryDeferred.await().map { entry ->
                TrendingCoverItem(
                    id = "tr_ol_${normalizeForMatch(entry.title).replace(' ', '_')}",
                    title = entry.title,
                    author = entry.author ?: "Autor desconocido",
                    coverUrl = entry.coverUrl,
                    categoryLabel = cleanCategory
                )
            }
            val appleItems = appleDeferred.await().map { entry ->
                TrendingCoverItem(
                    id = "tr_ap_${normalizeForMatch(entry.title).replace(' ', '_')}",
                    title = entry.title,
                    author = entry.author ?: "Autor desconocido",
                    coverUrl = entry.coverUrl,
                    categoryLabel = cleanCategory
                )
            }

            val combined = (appleItems + olItems)
                .filter { it.title.isNotBlank() && !it.coverUrl.isNullOrBlank() }
                .distinctBy { normalizeForMatch(it.title) }

            if (combined.isNotEmpty()) {
                trendingCoversCache[cleanCategory] = combined
            }
            rotateTrendingList(combined, seedOffset)
        }
    }

    private fun rotateTrendingList(
        items: List<TrendingCoverItem>,
        seedOffset: Int
    ): List<TrendingCoverItem> {
        if (items.size <= 1) return items
        val shift = kotlin.math.abs(seedOffset) % items.size
        return if (shift == 0) items else items.drop(shift) + items.take(shift)
    }

    private fun fetchOpenLibraryTrendingJson(
        url: String = "https://openlibrary.org/trending/daily.json?limit=30"
    ): List<EditorialMetadataEntry> {
        val res = HipatiaHttpClient.executeGet(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
        val body = res.takeIf { it.statusCode in 200..299 }?.body ?: return emptyList()
        return runCatching {
            val root = JSONObject(body)
            val works = root.optJSONArray("works") ?: return emptyList()
            buildList {
                for (i in 0 until works.length()) {
                    val obj = works.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val author = extractFirstString(obj, "author_name") ?: "Autor desconocido"
                    val coverId = obj.optLong("cover_i", 0L).takeIf { it > 0L }
                    val coverUrl = coverId?.let { "https://covers.openlibrary.org/b/id/$it-M.jpg" } ?: continue
                    add(
                        EditorialMetadataEntry(
                            title = title,
                            normalizedTitle = normalizeForMatch(title),
                            author = author,
                            normalizedAuthor = normalizeForMatch(author),
                            synopsis = null,
                            genre = "Tendencias",
                            coverUrl = coverUrl,
                            pages = 0,
                            languageLabel = "Español",
                            sourceLabel = "OpenLibrary"
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchOpenLibrarySubjectJson(
        subjectSlug: String,
        offset: Int = 0
    ): List<EditorialMetadataEntry> {
        val res = HipatiaHttpClient.executeGet(
            "https://openlibrary.org/subjects/$subjectSlug.json?limit=30&offset=${offset.coerceAtLeast(0)}",
            CONNECT_TIMEOUT_MS,
            READ_TIMEOUT_MS
        )
        val body = res.takeIf { it.statusCode in 200..299 }?.body ?: return emptyList()
        return runCatching {
            val root = JSONObject(body)
            val works = root.optJSONArray("works") ?: return emptyList()
            buildList {
                for (i in 0 until works.length()) {
                    val obj = works.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val authorsArr = obj.optJSONArray("authors")
                    val author = authorsArr?.optJSONObject(0)?.optString("name", "")?.trim().orEmpty().ifBlank { "Autor desconocido" }
                    val coverId = obj.optLong("cover_id", 0L).takeIf { it > 0L }
                    val coverUrl = coverId?.let { "https://covers.openlibrary.org/b/id/$it-M.jpg" } ?: continue
                    add(
                        EditorialMetadataEntry(
                            title = title,
                            normalizedTitle = normalizeForMatch(title),
                            author = author,
                            normalizedAuthor = normalizeForMatch(author),
                            synopsis = null,
                            genre = "Categoría",
                            coverUrl = coverUrl,
                            pages = 0,
                            languageLabel = "Español",
                            sourceLabel = "OpenLibrary"
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Búsqueda principal mediante [SearchQuery] con filtros, paginación y enriquecimiento editorial ligero.
     * Propaga [WebVerificationRequiredException] si un proveedor requiere resolución manual en navegador.
     */
    suspend fun searchCatalog(
        query: SearchQuery,
        baseCatalog: List<BookUiModel> = emptyList(),
        zLibSession: ZLibrarySession? = null,
        enabledProviderIds: Set<SearchProviderId>? = null,
        fastDiscoveryMode: Boolean = false,
        onQuickPartialResults: ((List<BookUiModel>) -> Unit)? = null,
        onQueryCorrected: ((String) -> Unit)? = null
    ): List<BookUiModel> = withContext(Dispatchers.IO) {
        val trimmed = query.text.trim()
        val parsed = QueryIntentParser.parse(trimmed)
        val localMatches = filterCatalogBooks(baseCatalog, trimmed)
        if (query.isEmpty || (trimmed.isNotEmpty() && trimmed.length < 2 && query.author.isBlank())) {
            return@withContext baseCatalog
        }

        val effectiveText = listOfNotNull(
            trimmed.takeIf { it.isNotEmpty() },
            query.author.trim().takeIf { it.isNotEmpty() },
            query.publisher.trim().takeIf { it.isNotEmpty() }
        ).joinToString(" ")
        val normalizedQuery = normalizeForMatch(effectiveText)
        val cacheKey = "${normalizedQuery}_${query.source?.name}_${query.language}_${query.fileType}_${query.year}_${query.page}_${query.filtersEnabled}_${fastDiscoveryMode}_${zLibSession != null}"
        val cached = searchResultsCache[cacheKey]
        if (!cached.isNullOrEmpty()) {
            return@withContext dedupeByIdentity(localMatches + cached)
        }

        val knownCorrection = spellingCorrections[normalizedQuery]
        var effectiveParsed = if (knownCorrection != null) parsed.copy(titleText = knownCorrection) else parsed
        if (localMatches.isNotEmpty()) {
            onQuickPartialResults?.invoke(localMatches)
        }

        // Búsqueda directa sobre el motor de proveedores sin bloquear esperando APIs editoriales externas
        // y sin colapsar ediciones distintas (mismo criterio de SearchManager en OpenLibExtended).
        suspend fun runSearch(candidate: SearchQuery): SearchManagerResult = searchManager.search(
            query = candidate,
            zLibSession = zLibSession,
            enabledProviderIds = enabledProviderIds,
            includeOpenSourcesInAuto = !fastDiscoveryMode || query.source == null || query.source == SearchProviderId.AUTO
        )

        var providerBooks: List<BookUiModel> = emptyList()
        val remoteSearchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        // Corrección previa en cliente (vocabulario local + tendencias + sugerencias rápidas)
        // para que el servidor reciba desde el primer intento el término limpio y sin erratas.
        if (query.page <= 1 && knownCorrection == null && effectiveParsed.titleText.length >= 4) {
            val vocabCorrection = QuerySpellCorrector.correctWithVocabulary(
                text = effectiveParsed.titleText,
                vocabulary = QuerySpellCorrector.buildVocabulary(baseCatalog)
            )
            val preCorrected = vocabCorrection ?: run {
                val quickSuggestionsDeferred = remoteSearchScope.async {
                    runCatching { fetchSuggestions(effectiveParsed.titleText) }.getOrDefault(emptyList())
                }
                val quickSuggestions = withTimeoutOrNull(2_500L) { quickSuggestionsDeferred.await() }
                    ?: run {
                        quickSuggestionsDeferred.cancel()
                        emptyList()
                    }
                QuerySpellCorrector.correctWithSuggestions(effectiveParsed.titleText, quickSuggestions)
            }
            if (preCorrected != null && !preCorrected.equals(effectiveParsed.titleText, ignoreCase = true)) {
                effectiveParsed = effectiveParsed.copy(titleText = preCorrected)
                spellingCorrections[normalizedQuery] = preCorrected
                onQueryCorrected?.invoke(preCorrected)
            }
        } else if (knownCorrection != null) {
            onQueryCorrected?.invoke(knownCorrection)
        }

        val intentQuery = query.copy(
            text = effectiveParsed.searchText,
            languageHint = effectiveParsed.language?.code.orEmpty()
        )

        // Usamos un scope independiente para que withTimeoutOrNull(22s) devuelva el control al instante
        // aunque OkHttp/DoH siga bloqueado en un socket I/O no cancelable.
        val remoteDeferred = remoteSearchScope.async {
            val firstResult = runSearch(intentQuery)
            var books = firstResult.books
            var resolvedParsed = effectiveParsed

            if (books.isEmpty() && query.page <= 1 && parsed.hasIntent && parsed.searchText != trimmed) {
                books = runSearch(query.copy(text = trimmed)).books
            }
            Pair(books, resolvedParsed)
        }
        val remoteOutcome = try {
            withTimeoutOrNull(22_000L) { remoteDeferred.await() }
        } finally {
            remoteDeferred.cancel()
        }
        if (remoteOutcome != null) {
            providerBooks = remoteOutcome.first
            effectiveParsed = remoteOutcome.second
        }

        val manualLanguage = if (query.filtersEnabled) SearchLanguages.fromFilterValue(query.language) else null
        val merged = SearchRanker.rank(
            books = dedupeByIdentity(localMatches + providerBooks),
            query = effectiveParsed,
            manualAuthor = query.author,
            manualLanguage = manualLanguage
        )
        onQuickPartialResults?.invoke(merged)

        if (merged.isNotEmpty()) {
            putBoundedCache(cacheKey, merged)
        }
        merged
    }

    private fun dedupeByIdentity(books: List<BookUiModel>): List<BookUiModel> {
        val seen = HashSet<String>()
        return books.filter { book ->
            val key = book.md5Hash.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
                ?: book.id
            seen.add(key)
        }
    }

    /**
     * Enriquece la ficha de un libro bajo demanda consultando en paralelo Z-Library eAPI (si hay sesión
     * y enlace `zlibrary://book/...`), Apple Books España, Google Books y OpenLibrary Works,
     * rellenando sinopsis, páginas, género o portada sin sobrescribir datos reales ya presentes.
     */
    suspend fun enrichBookMetadata(
        book: BookUiModel,
        zLibSession: ZLibrarySession? = null
    ): BookUiModel = withContext(Dispatchers.IO) {
        val needsSynopsis = LibrarySanitizer.isPlaceholderSynopsis(book.synopsis, book.title)
        val needsPages = book.pages <= 0
        val needsCover = book.coverUrl.isNullOrBlank()
        val needsGenre = book.genre.isBlank() ||
            book.genre.equals("Literatura General", ignoreCase = true) ||
            book.genre.equals("Tendencias", ignoreCase = true)
        if (!needsSynopsis && !needsPages && !needsCover && !needsGenre) {
            return@withContext book
        }

        val cacheKey = book.md5Hash.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() } ?: book.id
        bookDetailCache[cacheKey]?.let { cached ->
            return@withContext mergeCachedFieldsIntoBook(book, cached)
        }

        val cleanTitle = book.title.replace(EDITION_PAREN_REGEX, "").trim().ifBlank { book.title }
        val cleanAuthor = book.author.takeIf { !LibrarySanitizer.isPlaceholderAuthor(it) }
        val editorialQuery = listOfNotNull(cleanTitle, cleanAuthor).joinToString(" ").trim()
        if (editorialQuery.isBlank()) return@withContext book

        val candidates = coroutineScope {
            val zLibDeferred = async {
                if (zLibSession == null) return@async null
                val pair = book.mirrorUrls.firstNotNullOfOrNull { ZLibraryEapiClient.parseBookUri(it) }
                    ?: return@async null
                withTimeoutOrNull(5500L) {
                    runCatching {
                        ZLibraryEapiClient.fetchBookDetail(pair.first, pair.second, zLibSession)
                    }.getOrNull()
                }?.let { detail ->
                    EditorialMetadataEntry(
                        title = detail.title.ifBlank { cleanTitle },
                        normalizedTitle = normalizeForMatch(detail.title.ifBlank { cleanTitle }),
                        author = detail.author ?: cleanAuthor,
                        normalizedAuthor = normalizeForMatch(detail.author ?: cleanAuthor.orEmpty()),
                        synopsis = detail.synopsis,
                        genre = detail.genre,
                        coverUrl = detail.coverUrl,
                        pages = detail.pages,
                        languageLabel = detectSynopsisLanguage(
                            detail.synopsis,
                            detail.languageLabel ?: book.languageLabel
                        ),
                        sourceLabel = ZLibraryEapiClient.SOURCE_LABEL
                    )
                }
            }
            val appleDeferred = async {
                withTimeoutOrNull(5000L) {
                    val country = languageLabelToAppleCountry(book.languageLabel)
                    runCatching { fetchAppleBooksByCountry(editorialQuery, country) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val googleDeferred = async {
                withTimeoutOrNull(5000L) {
                    val langRestrict = languageLabelToIsoCode(book.languageLabel)
                    runCatching { fetchGoogleBooks(cleanTitle, cleanAuthor, langRestrict) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val openLibraryDeferred = async {
                withTimeoutOrNull(5500L) {
                    val olLang = languageLabelToOpenLibraryCode(book.languageLabel)
                    runCatching { fetchOpenLibraryEditorial(cleanTitle, cleanAuthor, olLang) }.getOrDefault(emptyList())
                }.orEmpty()
            }

            buildList {
                zLibDeferred.await()?.let(::add)
                addAll(appleDeferred.await())
                addAll(googleDeferred.await())
                addAll(openLibraryDeferred.await())
            }
        }

        val firstPassMerged = mergeEditorialMetadata(book, candidates)
        val enriched = if (LibrarySanitizer.isPlaceholderSynopsis(firstPassMerged.synopsis, firstPassMerged.title)) {
            val fallbackCandidates = coroutineScope {
                val googleBroad = async {
                    withTimeoutOrNull(4000L) {
                        runCatching { fetchGoogleBooks(cleanTitle, null) }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val appleUs = async {
                    withTimeoutOrNull(4000L) {
                        runCatching { fetchAppleBooksByCountry(cleanTitle, "us") }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val openLibraryBroad = async {
                    if (!cleanAuthor.isNullOrBlank()) {
                        withTimeoutOrNull(4000L) {
                            runCatching { fetchOpenLibraryEditorial(cleanTitle, null) }.getOrDefault(emptyList())
                        }.orEmpty()
                    } else {
                        emptyList()
                    }
                }
                googleBroad.await() + appleUs.await() + openLibraryBroad.await()
            }
            mergeEditorialMetadata(firstPassMerged, candidates + fallbackCandidates)
        } else {
            firstPassMerged
        }
        if (!LibrarySanitizer.isPlaceholderSynopsis(enriched.synopsis, enriched.title) ||
            enriched.pages > book.pages ||
            (!enriched.coverUrl.isNullOrBlank() && book.coverUrl.isNullOrBlank())
        ) {
            if (bookDetailCache.size >= MAX_SEARCH_CACHE_ENTRIES) {
                bookDetailCache.clear()
            }
            bookDetailCache[cacheKey] = enriched
        }
        enriched
    }

    private fun mergeCachedFieldsIntoBook(book: BookUiModel, cached: BookUiModel): BookUiModel {
        val finalSynopsis = if (LibrarySanitizer.isPlaceholderSynopsis(book.synopsis, book.title) &&
            !LibrarySanitizer.isPlaceholderSynopsis(cached.synopsis, book.title)
        ) {
            cached.synopsis
        } else {
            book.synopsis
        }
        val finalPages = if (book.pages <= 0 && cached.pages > 0) cached.pages else book.pages
        val finalCover = book.coverUrl ?: cached.coverUrl
        val finalGenre = if (book.genre.equals("Literatura General", ignoreCase = true) &&
            !cached.genre.equals("Literatura General", ignoreCase = true)
        ) {
            cached.genre
        } else {
            book.genre
        }
        val finalAuthor = if (LibrarySanitizer.isPlaceholderAuthor(book.author) &&
            !LibrarySanitizer.isPlaceholderAuthor(cached.author)
        ) {
            cached.author
        } else {
            book.author
        }
        return book.copy(
            author = finalAuthor,
            genre = finalGenre,
            synopsis = finalSynopsis,
            pages = finalPages,
            coverUrl = finalCover,
            hasCompleteMetadata = !LibrarySanitizer.isPlaceholderAuthor(finalAuthor) &&
                !LibrarySanitizer.isPlaceholderSynopsis(finalSynopsis, book.title) &&
                finalPages > 0
        )
    }

    private fun fetchAppleBooksSpain(query: String): List<EditorialMetadataEntry> =
        fetchAppleBooksByCountry(query, "es")

    private fun fetchAppleBooksByCountry(query: String, country: String): List<EditorialMetadataEntry> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val res = HipatiaHttpClient.executeGet("https://itunes.apple.com/search?term=$encoded&country=$country&media=ebook&limit=12", CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
        val defaultLang = when (country.lowercase(Locale.ROOT)) {
            "us", "gb" -> "Inglés"
            "fr" -> "Francés"
            "de" -> "Alemán"
            "it" -> "Italiano"
            "pt", "br" -> "Portugués"
            else -> "Español"
        }
        return res.takeIf { it.statusCode in 200..299 }?.body?.let { parseAppleBooksSearchJson(it, defaultLang) }.orEmpty()
    }

    private fun fetchGoogleBooks(title: String, author: String?, langRestrict: String? = null): List<EditorialMetadataEntry> {
        val rawQuery = buildString {
            append("intitle:")
            append(title)
            if (!author.isNullOrBlank()) {
                append("+inauthor:")
                append(author)
            }
        }
        val encoded = URLEncoder.encode(rawQuery, StandardCharsets.UTF_8.name())
        val langParam = langRestrict?.takeIf { it.isNotBlank() }?.let { "&langRestrict=$it" }.orEmpty()
        val res = HipatiaHttpClient.executeGet(
            "https://www.googleapis.com/books/v1/volumes?q=$encoded$langParam&maxResults=6",
            CONNECT_TIMEOUT_MS,
            READ_TIMEOUT_MS
        )
        return res.takeIf { it.statusCode in 200..299 }?.body?.let(::parseGoogleBooksSearchJson).orEmpty()
    }

    private fun fetchOpenLibraryEditorial(
        title: String,
        author: String?,
        languageCode: String? = null
    ): List<EditorialMetadataEntry> {
        val encodedTitle = URLEncoder.encode(title, StandardCharsets.UTF_8.name())
        val authorParam = author?.takeIf { it.isNotBlank() }?.let {
            "&author=${URLEncoder.encode(it, StandardCharsets.UTF_8.name())}"
        }.orEmpty()
        val langParam = languageCode?.takeIf { it.isNotBlank() }?.let { "&language=$it" }.orEmpty()
        val searchRes = HipatiaHttpClient.executeGet(
            "https://openlibrary.org/search.json?title=$encodedTitle$authorParam$langParam&limit=5",
            CONNECT_TIMEOUT_MS,
            READ_TIMEOUT_MS
        )
        val parsed = searchRes.takeIf { it.statusCode in 200..299 }?.body
            ?.let(::parseOpenLibrarySearchEditorialJson)
            .orEmpty()
        if (parsed.isEmpty()) return emptyList()

        val normTitle = normalizeForMatch(title)
        return parsed.mapIndexed { index, (entry, workKey) ->
            val shouldFetchWork = index < 2 &&
                entry.synopsis.isNullOrBlank() &&
                workKey != null &&
                titlesMatchClosely(normTitle, entry.normalizedTitle)
            if (!shouldFetchWork) {
                entry
            } else {
                val workRes = HipatiaHttpClient.executeGet(
                    "https://openlibrary.org$workKey.json",
                    CONNECT_TIMEOUT_MS,
                    READ_TIMEOUT_MS
                )
                val workSynopsis = workRes.takeIf { it.statusCode in 200..299 }?.body
                    ?.let(::parseOpenLibraryWorkDescription)
                if (workSynopsis != null) entry.copy(synopsis = workSynopsis) else entry
            }
        }
    }
}
