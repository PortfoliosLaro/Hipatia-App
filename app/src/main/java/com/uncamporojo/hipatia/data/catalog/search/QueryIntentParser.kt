package com.uncamporojo.hipatia.data.catalog.search

import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository

/**
 * Consulta de usuario separada en texto de título y preferencias blandas (idioma, autor, formato).
 */
data class ParsedQuery(
    val original: String,
    val titleText: String,
    val language: SearchLanguage? = null,
    val author: String = "",
    val format: String = ""
) {
    /** Texto enviado a los proveedores: título limpio más autor explícito. */
    val searchText: String
        get() = listOf(titleText, author).filter { it.isNotBlank() }.joinToString(" ")

    val hasIntent: Boolean
        get() = language != null || author.isNotBlank() || format.isNotBlank()
}

/**
 * Extrae la intención de una búsqueda («Piranesi español», «Piranesi epub», «Hamlet by Shakespeare»)
 * sin romper títulos legítimos: nunca deja el título vacío y los códigos de dos letras solo cuentan al final.
 */
object QueryIntentParser {

    private val FORMATS = setOf("epub", "pdf")
    private val CONNECTORS = setOf("en", "in", "edicion", "edition", "version", "idioma", "language", "lang", "ed")
    private val AUTHOR_FIELD = Regex("""^(.*?)\s*\b(?:autor|author)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val AUTHOR_BY = Regex("""^(.+?)\s+(?:by|[-–—])\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val EDGE_PUNCTUATION = Regex("""^[\s\-–—,:;]+|[\s\-–—,:;]+$""")

    fun parse(raw: String): ParsedQuery {
        val original = raw.trim().replace(Regex("\\s+"), " ")
        if (original.isBlank()) return ParsedQuery(original, original)

        val tokens = original.split(' ').toMutableList()
        fun norm(index: Int) = ShadowCatalogRepository.normalizeForMatch(tokens[index])

        var format = ""
        if (tokens.size > 1) {
            val formatIndex = tokens.indices.firstOrNull { norm(it) in FORMATS }
            if (formatIndex != null) {
                format = norm(formatIndex).uppercase()
                tokens.removeAt(formatIndex)
            }
        }

        var language: SearchLanguage? = null
        if (tokens.size >= 2) {
            val last = norm(tokens.lastIndex)
            val trailing = SearchLanguages.fromFullAlias(last) ?: SearchLanguages.fromShortAlias(last)
            if (trailing != null) {
                language = trailing
                tokens.removeAt(tokens.lastIndex)
                while (tokens.size > 1 && isConnectorOrPunctuation(norm(tokens.lastIndex))) {
                    tokens.removeAt(tokens.lastIndex)
                }
            }
        }
        if (language == null && tokens.size >= 2) {
            val leading = SearchLanguages.fromFullAlias(norm(0))
            if (leading != null) {
                language = leading
                tokens.removeAt(0)
            }
        }

        var title = cleanEdges(tokens.joinToString(" "))
        var author = ""
        val fieldMatch = AUTHOR_FIELD.find(title)
        if (fieldMatch != null) {
            val before = cleanEdges(fieldMatch.groupValues[1])
            val after = cleanEdges(fieldMatch.groupValues[2])
            if (after.isNotBlank()) {
                author = after
                title = before.ifBlank { after }
            }
        } else {
            val byMatch = AUTHOR_BY.find(title)
            if (byMatch != null) {
                val candidateTitle = cleanEdges(byMatch.groupValues[1])
                val candidateAuthor = cleanEdges(byMatch.groupValues[2])
                val authorTokenCount = candidateAuthor.split(' ').count { it.isNotBlank() }
                if (candidateTitle.isNotBlank() && authorTokenCount in 1..4) {
                    title = candidateTitle
                    author = candidateAuthor
                }
            }
        }

        if (title.isBlank()) {
            return ParsedQuery(original = original, titleText = original)
        }
        return ParsedQuery(
            original = original,
            titleText = title,
            language = language,
            author = author,
            format = format
        )
    }

    private fun isConnectorOrPunctuation(normalized: String): Boolean =
        normalized.isBlank() || normalized in CONNECTORS

    private fun cleanEdges(text: String): String = text.replace(EDGE_PUNCTUATION, "").trim()
}
