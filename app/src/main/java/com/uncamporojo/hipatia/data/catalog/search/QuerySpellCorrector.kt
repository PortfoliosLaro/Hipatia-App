package com.uncamporojo.hipatia.data.catalog.search

import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.ui.model.BookUiModel

/**
 * Corrige erratas de una consulta que no ha devuelto resultados, primero contra el vocabulario local
 * (títulos y autores ya conocidos) y después contra las sugerencias remotas ya integradas en la app.
 */
object QuerySpellCorrector {

    private const val MIN_TOKEN_LENGTH = 4
    private const val MIN_SIMILARITY = 0.85

    /** Vocabulario normalizado → forma original (con tildes) de títulos y autores. */
    fun buildVocabulary(books: Collection<BookUiModel>): Map<String, String> {
        val vocabulary = LinkedHashMap<String, String>()
        books.forEach { book ->
            listOf(book.title, book.author).forEach { field ->
                field.split(' ', ',', ';').forEach { word ->
                    val clean = word.trim('(', ')', '[', ']', '.', ':', '"', '\'')
                    val norm = ShadowCatalogRepository.normalizeForMatch(clean)
                    if (norm.length >= MIN_TOKEN_LENGTH && !vocabulary.containsKey(norm)) {
                        vocabulary[norm] = clean
                    }
                }
            }
        }
        return vocabulary
    }

    /** Sustituye cada palabra desconocida por la más parecida del vocabulario; `null` si nada cambia. */
    fun correctWithVocabulary(text: String, vocabulary: Map<String, String>): String? {
        if (vocabulary.isEmpty()) return null
        var changed = false
        val corrected = text.split(' ').filter { it.isNotBlank() }.map { word ->
            val norm = ShadowCatalogRepository.normalizeForMatch(word)
            if (norm.length < MIN_TOKEN_LENGTH || vocabulary.containsKey(norm)) {
                word
            } else {
                val closest = FuzzyMatcher.closest(norm, vocabulary.keys, MIN_SIMILARITY)
                if (closest != null) {
                    changed = true
                    vocabulary.getValue(closest)
                } else {
                    word
                }
            }
        }
        return corrected.joinToString(" ").takeIf { changed }
    }

    /**
     * Aprovecha las palabras de las [suggestions] remotas para corregir las del usuario sin ampliar la consulta
     * (de «piranedi» + sugerencia «piranesi susanna clarke» resulta «piranesi»).
     */
    fun correctWithSuggestions(text: String, suggestions: List<String>): String? {
        val suggestionWords = suggestions
            .flatMap { ShadowCatalogRepository.normalizeForMatch(it).split(' ') }
            .filter { it.length >= MIN_TOKEN_LENGTH }
            .distinct()
        if (suggestionWords.isEmpty()) return null
        var changed = false
        val corrected = text.split(' ').filter { it.isNotBlank() }.map { word ->
            val norm = ShadowCatalogRepository.normalizeForMatch(word)
            if (norm.length < MIN_TOKEN_LENGTH || norm in suggestionWords) {
                word
            } else {
                val closest = FuzzyMatcher.closest(norm, suggestionWords, MIN_SIMILARITY)
                if (closest != null && closest != norm) {
                    changed = true
                    closest
                } else {
                    word
                }
            }
        }
        return corrected.joinToString(" ").takeIf { changed }
    }

    suspend fun correct(
        text: String,
        vocabulary: Map<String, String>,
        suggestionFetcher: suspend (String) -> List<String>
    ): String? {
        correctWithVocabulary(text, vocabulary)?.let { return it }
        val suggestions = runCatching { suggestionFetcher(text) }.getOrDefault(emptyList())
        return correctWithSuggestions(text, suggestions)
    }
}
