package com.uncamporojo.hipatia.data.catalog.search

import com.uncamporojo.hipatia.data.catalog.SearchManager
import com.uncamporojo.hipatia.data.catalog.SearchManagerResult
import com.uncamporojo.hipatia.data.catalog.SearchProviderId
import com.uncamporojo.hipatia.data.catalog.SearchQuery
import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.data.catalog.ZLibrarySession
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.filterCatalogBooks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchIntentAndRankingTest {

    private fun book(
        id: String,
        title: String,
        author: String = "Susanna Clarke",
        language: String = "Inglés",
        formats: List<String> = listOf("EPUB")
    ) = BookUiModel(
        id = id,
        title = title,
        author = author,
        genre = "Ficción",
        synopsis = "",
        pages = 300,
        availableFormats = formats,
        languageLabel = language
    )

    @Test
    fun parser_extractsLanguageAsSoftHint() {
        listOf("Piranesi español", "Piranesi spanish", "Piranesi es", "Piranesi en español", "español Piranesi")
            .forEach { raw ->
                val parsed = QueryIntentParser.parse(raw)
                assertEquals(raw, "Piranesi", parsed.titleText)
                assertEquals(raw, "es", parsed.language?.code)
            }
    }

    @Test
    fun parser_neverBreaksLegitimateTitles() {
        listOf("es", "español", "Cien años de soledad", "Los Ángeles", "It", "Stephen King It").forEach { raw ->
            val parsed = QueryIntentParser.parse(raw)
            assertNull(raw, parsed.language)
            assertEquals(raw, parsed.titleText)
        }
    }

    @Test
    fun parser_detectsFormatAndExplicitAuthor() {
        val format = QueryIntentParser.parse("Piranesi epub")
        assertEquals("Piranesi", format.titleText)
        assertEquals("EPUB", format.format)

        val by = QueryIntentParser.parse("Hamlet by Shakespeare")
        assertEquals("Hamlet", by.titleText)
        assertEquals("Shakespeare", by.author)
        assertEquals("Hamlet Shakespeare", by.searchText)

        val field = QueryIntentParser.parse("Hamlet autor: William Shakespeare")
        assertEquals("Hamlet", field.titleText)
        assertEquals("William Shakespeare", field.author)
    }

    @Test
    fun fuzzyMatcher_toleratesTyposButNotShortWords() {
        assertTrue(FuzzyMatcher.tokenSimilarity("piranedi", "piranesi") >= 0.85)
        assertTrue(FuzzyMatcher.tokenSimilarity("piransei", "piranesi") >= 0.85)
        assertEquals(0.0, FuzzyMatcher.tokenSimilarity("casa", "caso"), 0.0)
        assertEquals(1.0, FuzzyMatcher.tokenSimilarity("piranesi", "piranesi"), 0.0)
    }

    @Test
    fun ranker_putsSpanishEditionFirstAndCompanionLast() {
        val english = book("1", "Piranesi")
        val summary = book("2", "Summary of Piranesi: Study Guide")
        val spanish = book("3", "Piranesi (Spanish Edition)", language = "Español")
        val ranked = SearchRanker.rank(listOf(english, summary, spanish), QueryIntentParser.parse("Piranesi español"))
        assertEquals(listOf("3", "1", "2"), ranked.map { it.id })
    }

    @Test
    fun ranker_usesAuthorToTellApartHomonymousBooks() {
        val other = book("1", "Hamlet", author = "Autor Cualquiera")
        val classic = book("2", "Hamlet", author = "Shakespeare, William")
        val ranked = SearchRanker.rank(listOf(other, classic), QueryIntentParser.parse("Hamlet Shakespeare"))
        assertEquals("2", ranked.first().id)
    }

    @Test
    fun ranker_handlesTyposAndKeepsProviderOrderOnTies() {
        val pirates = book("1", "Pirates of the Caribbean", author = "Otro Autor")
        val piranesi = book("2", "Piranesi")
        val ranked = SearchRanker.rank(listOf(pirates, piranesi), QueryIntentParser.parse("Piranedi"))
        assertEquals("2", ranked.first().id)

        val a = book("a", "Dune")
        val b = book("b", "Dune")
        assertEquals(listOf("a", "b"), SearchRanker.rank(listOf(a, b), QueryIntentParser.parse("Dune")).map { it.id })
    }

    @Test
    fun spellCorrector_usesVocabularyAndSuggestions() {
        val vocabulary = QuerySpellCorrector.buildVocabulary(listOf(book("1", "Piranesi")))
        assertEquals("Piranesi", QuerySpellCorrector.correctWithVocabulary("Piranedi", vocabulary))
        assertNull(QuerySpellCorrector.correctWithVocabulary("Piranesi", vocabulary))
        assertEquals(
            "piranesi",
            QuerySpellCorrector.correctWithSuggestions("piranedi", listOf("piranesi susanna clarke", "piranesi libro"))
        )
        assertNull(QuerySpellCorrector.correctWithSuggestions("xyzw", listOf("piranesi")))
    }

    @Test
    fun filterCatalogBooks_understandsIntentAndTypos() {
        val books = listOf(book("1", "Piranesi"), book("2", "Dune", author = "Frank Herbert"))
        assertEquals(listOf("1"), filterCatalogBooks(books, "Piranesi español").map { it.id })
        assertEquals(listOf("1"), filterCatalogBooks(books, "Piranedi").map { it.id })
        assertNotNull(filterCatalogBooks(books, "dune").firstOrNull())
    }

    @Test
    fun repository_preCorrectsTypoAndSendsCleanIntentToServer() = runBlocking {
        val sentQueries = mutableListOf<SearchQuery>()
        val fakeManager = object : SearchManager() {
            override suspend fun search(
                query: SearchQuery,
                zLibSession: ZLibrarySession?,
                enabledProviderIds: Set<SearchProviderId>?,
                includeOpenSourcesInAuto: Boolean
            ): SearchManagerResult {
                sentQueries += query
                return SearchManagerResult(
                    books = listOf(
                        book("en", "Piranesi", language = "Inglés"),
                        book("es", "Piranesi (Spanish Edition)", language = "Español")
                    )
                )
            }
        }
        val repo = ShadowCatalogRepository(fakeManager)
        var correctedLabel: String? = null
        val results = repo.searchCatalog(
            query = SearchQuery(text = "Piranedi español"),
            baseCatalog = listOf(book("local", "Piranesi")),
            onQueryCorrected = { correctedLabel = it }
        )

        assertEquals("Piranesi", sentQueries.first().text)
        assertEquals("es", sentQueries.first().languageHint)
        assertEquals("Piranesi", correctedLabel)
        assertEquals("es", results.first().id)
    }
}
