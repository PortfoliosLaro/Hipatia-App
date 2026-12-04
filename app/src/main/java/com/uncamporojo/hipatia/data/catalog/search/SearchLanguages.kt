package com.uncamporojo.hipatia.data.catalog.search

import com.uncamporojo.hipatia.data.catalog.MirrorCatalogHtmlParser
import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository

/**
 * Idioma reconocible dentro de una consulta o del título de una edición.
 *
 * Añadir un idioma nuevo al buscador consiste únicamente en registrar otra entrada en [SearchLanguages.all].
 *
 * @property fullAliases palabras completas (normalizadas, sin tildes) que identifican el idioma.
 * @property shortAliases códigos de dos letras válidos solo al final de la consulta.
 * @property titleMarkers marcas que Z-Library y otros catálogos añaden al título («Spanish Edition»).
 */
data class SearchLanguage(
    val code: String,
    val fullAliases: Set<String>,
    val shortAliases: Set<String> = emptySet(),
    val titleMarkers: List<String> = emptyList()
) {
    val label: String
        get() = MirrorCatalogHtmlParser.normalizeLanguageLabel(code)
}

object SearchLanguages {

    val all: List<SearchLanguage> = listOf(
        SearchLanguage(
            code = "es",
            fullAliases = setOf("espanol", "spanish", "castellano", "spa"),
            shortAliases = setOf("es"),
            titleMarkers = listOf("spanish edition", "edicion en espanol", "edicion espanola", "en espanol", "spanish")
        ),
        SearchLanguage(
            code = "en",
            fullAliases = setOf("english", "ingles", "eng"),
            shortAliases = setOf("en"),
            titleMarkers = listOf("english edition", "edicion en ingles")
        ),
        SearchLanguage(
            code = "fr",
            fullAliases = setOf("french", "frances", "francais", "fra", "fre"),
            shortAliases = setOf("fr"),
            titleMarkers = listOf("french edition", "edition francaise", "edicion en frances")
        ),
        SearchLanguage(
            code = "de",
            fullAliases = setOf("german", "aleman", "deutsch", "ger", "deu"),
            titleMarkers = listOf("german edition", "deutsche ausgabe", "edicion en aleman")
        ),
        SearchLanguage(
            code = "it",
            fullAliases = setOf("italian", "italiano", "ita"),
            titleMarkers = listOf("italian edition", "edizione italiana", "edicion en italiano")
        ),
        SearchLanguage(
            code = "pt",
            fullAliases = setOf("portuguese", "portugues"),
            shortAliases = setOf("pt"),
            titleMarkers = listOf("portuguese edition", "edicao em portugues", "edicion en portugues")
        ),
        SearchLanguage(
            code = "ca",
            fullAliases = setOf("catalan", "catala"),
            shortAliases = setOf("ca"),
            titleMarkers = listOf("catalan edition", "edicio en catala")
        ),
        SearchLanguage(
            code = "ru",
            fullAliases = setOf("russian", "ruso"),
            shortAliases = setOf("ru"),
            titleMarkers = listOf("russian edition")
        )
    )

    fun fromFullAlias(normalizedToken: String): SearchLanguage? =
        all.firstOrNull { normalizedToken in it.fullAliases }

    fun fromShortAlias(normalizedToken: String): SearchLanguage? =
        all.firstOrNull { normalizedToken in it.shortAliases }

    /** Resuelve un valor de filtro de UI («Español», «es», «Inglés»…) a un idioma registrado. */
    fun fromFilterValue(raw: String): SearchLanguage? {
        val norm = ShadowCatalogRepository.normalizeForMatch(raw)
        if (norm.isBlank() || norm == "todos" || norm == "all") return null
        return fromFullAlias(norm) ?: fromShortAlias(norm)
    }

    /** Detecta el idioma declarado en el propio título («Piranesi (Spanish Edition)»). */
    fun detectInTitle(title: String): SearchLanguage? {
        val norm = ShadowCatalogRepository.normalizeForMatch(title)
        if (norm.isBlank()) return null
        val padded = " $norm "
        return all.firstOrNull { language ->
            language.titleMarkers.any { marker -> padded.contains(" $marker ") }
        }
    }
}
