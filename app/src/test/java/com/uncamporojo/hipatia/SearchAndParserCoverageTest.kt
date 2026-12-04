package com.uncamporojo.hipatia.data.catalog

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchAndParserCoverageTest {

    @Test
    fun mirrorCatalogHtmlParser_normalizesExtendedLanguagesAndPrioritizesBracketCodes() {
        val samples = mapOf(
            "zh" to "Chino",
            "chinese" to "Chino",
            "jpn" to "Japonés",
            "ko" to "Coreano",
            "arabic" to "Árabe",
            "hi" to "Hindi",
            "ml" to "Malayalam",
            "dut" to "Neerlandés",
            "pl" to "Polaco",
            "turkish" to "Turco",
            "sv" to "Sueco",
            "id" to "Indonesio",
            "vi" to "Vietnamita",
            "cze" to "Checo",
            "el" to "Griego",
            "ro" to "Rumano",
            "hu" to "Húngaro",
            "uk" to "Ucraniano",
            "heb" to "Hebreo",
            "th" to "Tailandés",
            "fas" to "Persa",
            "bn" to "Bengalí",
            "fin" to "Finés",
            "nob" to "Noruego",
            "dan" to "Danés",
            "ca" to "Catalán"
        )
        samples.forEach { (raw, expected) ->
            assertEquals(expected, MirrorCatalogHtmlParser.normalizeLanguageLabel(raw))
        }

        val annasHtml = """
            <html>
                <head><title>Search - Anna's Archive</title></head>
                <body>
                    <div class="flex pt-3 pb-3 border-b">
                        <a href="/md5/1234567890abcdef1234567890abcdef" class="js-vim-focus">
                            <h3>Spanish Grammar for Beginners</h3>
                        </a>
                        <a href="/search?q=John+Doe">John Doe</a>
                        <div class="text-gray-800">Spanish edition [en], .epub, 2.0 MB</div>
                    </div>
                </body>
            </html>
        """.trimIndent()
        val annasBooks = MirrorCatalogHtmlParser.parseAnnasSearchResults(annasHtml, "https://annas-archive.se")
        assertEquals(1, annasBooks.size)
        assertEquals("Inglés", annasBooks.first().languageLabel)
    }

    @Test
    fun mirrorCatalogHtmlParser_parsesLibgenNineColumnsWithoutCoverAndWelibSecondSpanLanguage() {
        val libgen9ColHtml = """
            <table id="tablelibgen">
                <tbody>
                    <tr>
                        <td><a href="edition.php?id=555123">Rayuela</a></td>
                        <td>Julio Cortázar</td>
                        <td>Alfaguara</td>
                        <td>1963</td>
                        <td>Spanish</td>
                        <td>600</td>
                        <td>1.8 MB</td>
                        <td>epub</td>
                        <td><a href="/ads.php?md5=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa">1</a></td>
                    </tr>
                </tbody>
            </table>
        """.trimIndent()

        val libgenBooks = MirrorCatalogHtmlParser.parseLibgenResults(libgen9ColHtml, "https://libgen.li")
        assertEquals(1, libgenBooks.size)
        assertEquals("Rayuela", libgenBooks[0].title)
        assertEquals("Julio Cortázar", libgenBooks[0].author)
        assertEquals("Español", libgenBooks[0].languageLabel)
        assertEquals(600, libgenBooks[0].pages)
        assertNull(libgenBooks[0].coverUrl)
        assertEquals(listOf("EPUB"), libgenBooks[0].availableFormats)

        val welibHtml = """
            <div class="book-card">
                <a href="/md5/bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb">
                    <h2>Der Prozess</h2>
                </a>
                <a href="/search?q=Franz+Kafka">Franz Kafka</a>
                <div class="overflow-x-auto whitespace-nowrap">
                    <span>PDF</span>
                    <span>· German</span>
                    <span>· 950 KB</span>
                    <span>· 1925</span>
                </div>
            </div>
        """.trimIndent()

        val welibBooks = MirrorCatalogHtmlParser.parseWelibResults(welibHtml, "https://welib.org")
        assertEquals(1, welibBooks.size)
        assertEquals("Alemán", welibBooks[0].languageLabel)
        assertEquals(listOf("PDF"), welibBooks[0].availableFormats)
    }

    @Test
    fun challengeHtmlCache_expiresEntriesAfterTenMinutes() {
        ChallengeHtmlCache.clear()
        try {
            val url = "https://annas-archive.se/search?q=rayuela"
            val t0 = 1_000_000L
            ChallengeHtmlCache.store(url, "<html>Cached</html>", nowMs = t0)
            assertNotNull(ChallengeHtmlCache.get(url, nowMs = t0 + 600_000L))
            assertNull(ChallengeHtmlCache.get(url, nowMs = t0 + 600_001L))
        } finally {
            ChallengeHtmlCache.clear()
        }
    }

    @Test
    fun searchProviders_buildExpectedQueriesAndParseGoogleSuggestions() {
        val suggestionsWithBlank = """["dune", ["dune", "", "dune messiah", "dune 3"]]"""
        assertEquals(
            listOf("dune", "dune messiah", "dune 3"),
            GoogleSuggestApi.parseSuggestionsJson(suggestionsWithBlank)
        )
        val twelveSuggestions = (1..12).joinToString(",") { "\"item $it\"" }
        val cappedSuggestions = GoogleSuggestApi.parseSuggestionsJson("""["item", [$twelveSuggestions]]""")
        assertEquals(10, cappedSuggestions.size)
        assertEquals("item 1", cappedSuggestions.first())
        assertEquals("item 10", cappedSuggestions.last())
        assertTrue(GoogleSuggestApi.parseSuggestionsJson("invalid-json").isEmpty())

        val libgenParams = LibgenProvider().buildLibgenQueryParams(
            SearchQuery(
                text = "Dune",
                author = "Frank Herbert",
                publisher = "Ace",
                fileType = "EPUB",
                language = "Español",
                year = "1965",
                page = 2,
                filtersEnabled = true
            )
        )
        assertTrue(libgenParams.contains("covers=on"))
        assertTrue(libgenParams.contains("res=100"))
        assertTrue(libgenParams.contains("columns[]=a"))
        assertTrue(libgenParams.contains("columns[]=p"))
        assertTrue(libgenParams.contains("extension=epub"))
        assertTrue(libgenParams.contains("language=Spanish"))
        assertTrue(libgenParams.contains("year=1965"))
        assertTrue(libgenParams.contains("page=2"))

        val annasUrl = AnnasArchiveProvider().buildSearchUrl(
            baseUrl = "https://annas-archive.se",
            query = SearchQuery(
                text = "Dune",
                author = "Frank Herbert",
                fileType = "EPUB",
                language = "Español",
                year = "1960-1970",
                sort = "newest",
                page = 2,
                filtersEnabled = true
            )
        )
        assertTrue(annasUrl.startsWith("https://annas-archive.se/search?"))
        assertTrue(annasUrl.contains("lang=es"))
        assertTrue(annasUrl.contains("ext=epub"))
        assertTrue(annasUrl.contains("sort=newest"))
        assertTrue(annasUrl.contains("year_from=1960&year_end=1970"))
        assertTrue(annasUrl.contains("page=2"))
    }

    @Test
    fun searchManager_handlesEmptyAutoCascadeAndLanguageFilteringWithoutNetwork() = runBlocking {
        SlumCatalogueManager.resetForTests()
        ChallengeHtmlCache.clear()
        try {
            val manager = SearchManager()

            val emptyResult = manager.search(SearchQuery(text = "   "))
            assertTrue(emptyResult.books.isEmpty())

            SlumCatalogueManager.seedCacheForTests(
                mapOf(
                    MirrorService.ZLIBRARY to listOf(
                        SlumSite(MirrorService.ZLIBRARY, "https://z-lib.gl", "z-lib.gl", SlumStatus.UP, Protection.NONE)
                    ),
                    MirrorService.WELIB to listOf(
                        SlumSite(MirrorService.WELIB, "https://welib.org", "welib.org", SlumStatus.UP, Protection.NONE)
                    ),
                    MirrorService.ANNAS_ARCHIVE to listOf(
                        SlumSite(MirrorService.ANNAS_ARCHIVE, "https://annas-archive.se", "annas-archive.se", SlumStatus.UP, Protection.NONE)
                    )
                )
            )

            val zLibHtml = """
                <div>
                    <z-bookcard id="1001" href="/book/1001/hash1/dune.html" extension="epub" language="Spanish">
                        <div slot="title">Dune</div>
                        <div slot="author">Frank Herbert</div>
                    </z-bookcard>
                </div>
            """.trimIndent()
            ChallengeHtmlCache.store("https://z-lib.gl/s/Dune", zLibHtml)

            val autoZLibResult = manager.search(
                query = SearchQuery(text = "Dune", source = SearchProviderId.AUTO),
                enabledProviderIds = setOf(SearchProviderId.ZLIBRARY, SearchProviderId.WELIB),
                includeOpenSourcesInAuto = false
            )
            assertEquals(1, autoZLibResult.books.size)
            assertEquals("Z-Library", autoZLibResult.resultSource)

            val welibHtml = """
                <div class="book-card">
                    <a href="/md5/cccccccccccccccccccccccccccccccc"><h2>Dune</h2></a>
                    <a href="/search?q=Frank+Herbert">Frank Herbert</a>
                    <div class="overflow-x-auto whitespace-nowrap"><span>EPUB</span><span>· Spanish</span></div>
                </div>
            """.trimIndent()
            ChallengeHtmlCache.store("https://welib.org/search?q=Dune", welibHtml)

            val autoWelibFallback = manager.search(
                query = SearchQuery(text = "Dune", source = SearchProviderId.AUTO),
                enabledProviderIds = setOf(SearchProviderId.WELIB, SearchProviderId.ANNAS_ARCHIVE),
                includeOpenSourcesInAuto = false
            )
            assertEquals(1, autoWelibFallback.books.size)
            assertEquals("WeLib", autoWelibFallback.resultSource)

            val annasMultiLangHtml = """
                <html>
                    <head><title>Search - Anna's Archive</title></head>
                    <body>
                        <div class="flex pt-3 pb-3 border-b">
                            <a href="/md5/dddddddddddddddddddddddddddddddd" class="js-vim-focus"><h3>Dune ES</h3></a>
                            <div class="text-gray-800">Spanish [es], .epub, 1.5 MB</div>
                        </div>
                        <div class="flex pt-3 pb-3 border-b">
                            <a href="/md5/eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee" class="js-vim-focus"><h3>Dune EN</h3></a>
                            <div class="text-gray-800">English [en], .epub, 1.5 MB</div>
                        </div>
                    </body>
                </html>
            """.trimIndent()
            val annasFilteredUrl = AnnasArchiveProvider().buildSearchUrl(
                "https://annas-archive.se",
                SearchQuery(text = "Dune", language = "Español", filtersEnabled = true)
            )
            ChallengeHtmlCache.store(annasFilteredUrl, annasMultiLangHtml)

            val filteredAnnas = manager.search(
                query = SearchQuery(
                    text = "Dune",
                    language = "Español",
                    source = SearchProviderId.ANNAS_ARCHIVE,
                    filtersEnabled = true
                )
            )
            assertEquals(1, filteredAnnas.books.size)
            assertEquals("Dune ES", filteredAnnas.books.first().title)
            assertEquals("Anna's Archive", filteredAnnas.resultSource)
        } finally {
            ChallengeHtmlCache.clear()
            SlumCatalogueManager.resetForTests()
        }
    }
}
