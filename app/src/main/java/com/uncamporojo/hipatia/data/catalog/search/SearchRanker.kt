package com.uncamporojo.hipatia.data.catalog.search

import com.uncamporojo.hipatia.data.catalog.MirrorCatalogHtmlParser
import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookUiModel

/**
 * Puntúa y reordena resultados de catálogos (sobre todo Z-Library) conservando el orden original del
 * proveedor como desempate. Considera cómo suelen aparecer los títulos en esas fuentes:
 * etiquetas «(Spanish Edition)», series «(Saga, #1)», subtítulos tras `:` o ` - `, autores «Apellido, Nombre; Otro»
 * y obras derivadas (resúmenes, guías de estudio, cuadernos de trabajo) que no son el libro buscado.
 */
object SearchRanker {

    private val BRACKETS = Regex("""\([^)]*\)|\[[^\]]*\]|\{[^}]*\}""")
    private val SUBTITLE_SPLIT = Regex("""\s*(?::|\s[-–—]\s)\s*""")
    private val AUTHOR_SPLIT = Regex("""[;,/&]|\sand\s|\sy\s|\set\s""", RegexOption.IGNORE_CASE)
    private val LEADING_ARTICLES = setOf("the", "a", "an", "el", "la", "los", "las", "un", "una", "le", "les", "der", "die", "das", "il", "lo")

    private val COMPANION_MARKERS = listOf(
        "summary", "resumen", "study guide", "guia de estudio", "workbook", "cuaderno de trabajo",
        "analysis", "analisis", "trivia", "lesson plan", "sparknotes", "cliffsnotes", "quicklet",
        "book review", "discussion questions", "conversation starters", "reading guide", "companion guide"
    )
    private val COLLECTION_MARKERS = listOf(
        "box set", "boxed set", "collection", "omnibus", "complete works", "obras completas",
        "trilogy", "trilogia", "saga completa"
    )

    /** Texto de título preparado para comparar con la consulta. */
    internal data class TitleForms(val main: String, val full: String, val fullTokens: List<String>)

    internal fun titleForms(rawTitle: String): TitleForms {
        val withoutTags = rawTitle.replace(BRACKETS, " ").replace(Regex("\\s+"), " ").trim()
        val base = withoutTags.ifBlank { rawTitle }
        val mainRaw = base.split(SUBTITLE_SPLIT).firstOrNull { it.isNotBlank() } ?: base
        val main = stripArticles(ShadowCatalogRepository.normalizeForMatch(mainRaw))
        val full = stripArticles(ShadowCatalogRepository.normalizeForMatch(base))
        return TitleForms(main, full, full.split(' ').filter { it.isNotBlank() })
    }

    private fun stripArticles(normalized: String): String {
        val tokens = normalized.split(' ').filter { it.isNotBlank() }
        if (tokens.size > 1 && tokens.first() in LEADING_ARTICLES) return tokens.drop(1).joinToString(" ")
        if (tokens.size > 1 && tokens.last() in LEADING_ARTICLES) return tokens.dropLast(1).joinToString(" ")
        return normalized
    }

    internal fun authorTokens(rawAuthor: String): List<String> {
        if (LibrarySanitizer.isPlaceholderAuthor(rawAuthor)) return emptyList()
        return rawAuthor.split(AUTHOR_SPLIT)
            .flatMap { ShadowCatalogRepository.normalizeForMatch(it).split(' ') }
            .filter { it.length >= 2 }
            .distinct()
    }

    /**
     * Reordena [books] por relevancia estimada; el orden original aporta un pequeño desempate para no romper
     * la relevancia que ya calculó cada proveedor.
     */
    fun rank(
        books: List<BookUiModel>,
        query: ParsedQuery,
        manualAuthor: String = "",
        manualLanguage: SearchLanguage? = null
    ): List<BookUiModel> {
        if (books.size < 2) return books
        val lastIndex = (books.size - 1).toDouble()
        return books
            .mapIndexed { index, book ->
                val orderBonus = ORDER_BONUS * (lastIndex - index) / lastIndex
                book to (score(book, query, manualAuthor, manualLanguage) + orderBonus)
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    fun score(
        book: BookUiModel,
        query: ParsedQuery,
        manualAuthor: String = "",
        manualLanguage: SearchLanguage? = null
    ): Double {
        val forms = titleForms(book.title)
        val authorTokens = authorTokens(book.author)
        val queryNorm = stripArticles(ShadowCatalogRepository.normalizeForMatch(query.titleText))
        val queryTokens = ShadowCatalogRepository.extractSearchTokens(query.titleText)
        val mainContentTokens = ShadowCatalogRepository.extractSearchTokens(forms.main)
        var score = 0.0

        if (queryTokens.isNotEmpty()) {
            val titleSims = queryTokens.map { FuzzyMatcher.bestSimilarity(it, forms.fullTokens) }
            val authorSims = queryTokens.map { FuzzyMatcher.bestSimilarity(it, authorTokens) }
            val covered = queryTokens.indices.map { maxOf(titleSims[it], authorSims[it] * 0.9) }
            val coverage = covered.average()
            val titleCoverage = titleSims.average()
            val allTitleTokensMatch = titleSims.all { it >= 0.85 }

            score += when {
                forms.main == queryNorm || forms.full == queryNorm -> 46.0
                allTitleTokensMatch && mainContentTokens.size == queryTokens.size -> 40.0
                forms.main.startsWith(queryNorm) && queryNorm.length >= 3 -> 36.0
                forms.main.contains(queryNorm) && queryNorm.length >= 3 -> 26.0
                else -> 0.0
            }
            score += 26.0 * coverage + 10.0 * titleCoverage
            if (coverage < 0.5) score -= 25.0

            val extraTokens = (mainContentTokens.size - queryTokens.size).coerceAtLeast(0)
            if (!allTitleTokensMatch || forms.main != queryNorm) score -= minOf(8.0, extraTokens * 1.5)

            val authorMatchedFraction = authorSims.count { it >= 0.9 }.toDouble() / queryTokens.size
            if (authorMatchedFraction > 0 && titleSims.any { it >= 0.85 }) score += 12.0 * authorMatchedFraction
        }

        val explicitAuthor = query.author.ifBlank { manualAuthor }
        if (explicitAuthor.isNotBlank()) {
            val hintTokens = ShadowCatalogRepository.extractSearchTokens(explicitAuthor)
            if (hintTokens.isNotEmpty()) {
                val ratio = hintTokens.map { FuzzyMatcher.bestSimilarity(it, authorTokens) }.average()
                score += 30.0 * ratio
                if (authorTokens.isNotEmpty() && ratio < 0.3) score -= 18.0
            }
        }

        val wantedLanguage = query.language ?: manualLanguage
        if (wantedLanguage != null) {
            val titleLanguage = SearchLanguages.detectInTitle(book.title)
            val matches = if (titleLanguage != null) {
                titleLanguage.code == wantedLanguage.code
            } else {
                MirrorCatalogHtmlParser.normalizeLanguageLabel(book.languageLabel)
                    .equals(wantedLanguage.label, ignoreCase = true)
            }
            score += if (matches) 20.0 else -6.0
        }

        val formats = book.availableFormats.map { it.uppercase() }
        score += when {
            query.format.isNotBlank() && query.format.uppercase() in formats -> 8.0
            "EPUB" in formats -> 5.0
            "PDF" in formats -> 2.0
            else -> 0.0
        }

        if (book.hasCompleteMetadata) score += 2.0
        if (!book.coverUrl.isNullOrBlank()) score += 2.0
        if (book.pages > 0) score += 1.0
        if (authorTokens.isNotEmpty()) score += 1.0
        if (book.isDownloaded) score += 4.0

        val fullNorm = " ${ShadowCatalogRepository.normalizeForMatch(book.title)} "
        val queryPadded = " ${ShadowCatalogRepository.normalizeForMatch(query.original)} "
        if (COMPANION_MARKERS.any { fullNorm.contains(" $it ") && !queryPadded.contains(" $it ") }) score -= 30.0
        if (COLLECTION_MARKERS.any { fullNorm.contains(" $it ") && !queryPadded.contains(" $it ") }) score -= 6.0
        if (ShadowCatalogRepository.isHistoricalAntiqueItem(book)) score -= 10.0
        if (forms.fullTokens.size >= 12) score -= 8.0

        return score
    }

    private const val ORDER_BONUS = 4.0
}
