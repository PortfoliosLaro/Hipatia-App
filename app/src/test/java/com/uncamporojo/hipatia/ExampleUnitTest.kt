package com.uncamporojo.hipatia

import com.uncamporojo.hipatia.data.catalog.ChallengeHtmlCache
import com.uncamporojo.hipatia.data.catalog.MirrorCatalogHtmlParser
import com.uncamporojo.hipatia.data.catalog.MirrorService
import com.uncamporojo.hipatia.data.catalog.Protection
import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.data.catalog.SlumCatalogueManager
import com.uncamporojo.hipatia.data.catalog.SlumStatus
import com.uncamporojo.hipatia.data.catalog.ZLibraryEapiClient
import com.uncamporojo.hipatia.data.local.EpubBookParser
import com.uncamporojo.hipatia.data.local.LocalBookStorageManager
import com.uncamporojo.hipatia.data.model.ClubBookDocument
import com.uncamporojo.hipatia.data.model.PollDocument
import com.uncamporojo.hipatia.data.model.PollOptionEmbedded
import com.uncamporojo.hipatia.data.model.UserReadingStateDocument
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import okhttp3.Cookie
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.domain.validation.AuthValidators
import com.uncamporojo.hipatia.ui.mock.HipatiaMockData
import com.uncamporojo.hipatia.ui.model.BookChapterContent
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.KindleBookmark
import com.uncamporojo.hipatia.ui.model.KindleHighlightQuote
import com.uncamporojo.hipatia.ui.model.PollOptionUiModel
import com.uncamporojo.hipatia.ui.model.PollUiModel
import com.uncamporojo.hipatia.ui.model.ProgressDisplayMode
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import com.uncamporojo.hipatia.ui.model.filterCatalogBooks
import com.uncamporojo.hipatia.ui.model.formatReadingProgressBadge
import com.uncamporojo.hipatia.ui.navigation.HipatiaTopLevelDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater

class ExampleUnitTest {

    private fun sampleTestBook(): BookUiModel = BookUiModel(
        id = "book_name_of_rose",
        title = "El nombre de la rosa",
        author = "Umberto Eco",
        genre = "Novela histórica",
        synopsis = "Un monje franciscano investiga crímenes misteriosos en una abadía medieval.",
        pages = 592,
        availableFormats = listOf("EPUB", "PDF"),
        chapters = listOf(
            BookChapterContent(
                id = "ch_1",
                title = "Prólogo",
                paragraphs = listOf(
                    "En el principio era el Verbo y el Verbo estaba en Dios, y el Verbo era Dios.",
                    "Llegamos a la abadía al caer la tarde mientras la niebla cubría los muros de piedra."
                )
            ),
            BookChapterContent(
                id = "ch_2",
                title = "Primer día",
                paragraphs = listOf(
                    "La biblioteca se defendía a sí misma con un laberinto de espejos y corredores silenciosos."
                )
            )
        )
    )

    @Test
    fun bottomBarDestinations_haveExpectedOrderAndSpanishLabels() {
        val destinations = HipatiaTopLevelDestination.entries
        assertEquals(
            listOf(
                HipatiaTopLevelDestination.HOME,
                HipatiaTopLevelDestination.CLUB,
                HipatiaTopLevelDestination.CALENDAR,
                HipatiaTopLevelDestination.LIBRARY
            ),
            destinations
        )
        assertEquals(
            listOf("Inicio", "Club", "Calendario", "Biblioteca"),
            destinations.map { it.label }
        )
    }

    @Test
    fun mockData_containsNoHardcodedSeedListsInProduction() {
        assertTrue(HipatiaMockData.catalogBooks.isEmpty())
        assertTrue(HipatiaMockData.downloadedBooks.isEmpty())
        assertTrue(HipatiaMockData.readBooks.isEmpty())
        assertTrue(HipatiaMockData.clubEvents.isEmpty())
        assertTrue(HipatiaMockData.clubThoughts.isEmpty())
        assertEquals("", HipatiaMockData.bookOfTheMonth.id)
    }

    @Test
    fun pollPercentage_returnsZeroWhenNoVotesExist() {
        val sampleBook = sampleTestBook()
        val emptyPoll = PollUiModel(
            id = "poll_empty",
            title = "Próxima lectura",
            deadlineLabel = "Cierra en 3 días",
            options = listOf(
                PollOptionUiModel(id = "opt_1", book = sampleBook, votes = 0),
                PollOptionUiModel(id = "opt_2", book = sampleBook, votes = 0)
            )
        )
        assertEquals(0, emptyPoll.percentageFor("opt_1"))
    }

    @Test
    fun pollVoteFor_updatesSelectionAndRecalculatesVotes() {
        val sampleBook = sampleTestBook()
        val poll = PollUiModel(
            id = "poll_1",
            title = "Próxima lectura",
            deadlineLabel = "Cierra en 3 días",
            options = listOf(
                PollOptionUiModel(id = "opt_1", book = sampleBook, votes = 3),
                PollOptionUiModel(id = "opt_2", book = sampleBook, votes = 1)
            )
        )

        val votedOnce = poll.voteFor("opt_2")
        assertEquals("opt_2", votedOnce.selectedOptionId)
        assertEquals(2, votedOnce.options.first { it.id == "opt_2" }.votes)
        assertEquals(40, votedOnce.percentageFor("opt_2"))

        val votedTwice = votedOnce.voteFor("opt_1")
        assertEquals(listOf("opt_2", "opt_1"), votedTwice.selectedOptionIds)
        assertEquals(4, votedTwice.options.first { it.id == "opt_1" }.votes)
        assertEquals(2, votedTwice.options.first { it.id == "opt_2" }.votes)

        val removedFirstVote = votedTwice.voteFor("opt_2")
        assertEquals(listOf("opt_1"), removedFirstVote.selectedOptionIds)
        assertEquals("opt_1", removedFirstVote.selectedOptionId)
        assertEquals(4, removedFirstVote.options.first { it.id == "opt_1" }.votes)
        assertEquals(1, removedFirstVote.options.first { it.id == "opt_2" }.votes)
    }

    @Test
    fun filterCatalogBooks_matchesCaseInsensitiveAndHandlesBlankQuery() {
        val allBooks = listOf(
            sampleTestBook(),
            BookUiModel(
                id = "book_piranesi",
                title = "Piranesi",
                author = "Susanna Clarke",
                genre = "Fantasía",
                synopsis = "La Casa infinita de estatuas y mareas.",
                pages = 272
            )
        )
        assertEquals(allBooks.size, filterCatalogBooks(allBooks, "   ").size)

        val filtered = filterCatalogBooks(allBooks, "eco")
        assertEquals(1, filtered.size)
        assertTrue(filtered.any { it.author.contains("Eco", ignoreCase = true) })
    }

    @Test
    fun progressDisplayMode_formatsOnlySingleSelectedMetricWithoutOverlap() {
        val pct = formatReadingProgressBadge(0.5f, 200, ProgressDisplayMode.PERCENTAGE, includeRemaining = false)
        assertEquals("50%", pct)
        assertFalse(pct.contains("Pág."))
        assertFalse(pct.contains("Posición"))

        val page = formatReadingProgressBadge(0.5f, 200, ProgressDisplayMode.PAGE, includeRemaining = true)
        assertEquals("Pág. 100 de 200", page)
        assertFalse(page.contains("%"))
        assertFalse(page.contains("Posición"))

        val loc = formatReadingProgressBadge(0.5f, 200, ProgressDisplayMode.LOCATION, includeRemaining = true)
        assertEquals("Posición 1800 de 3600", loc)
        assertFalse(loc.contains("%"))
        assertFalse(loc.contains("Pág."))
    }

    @Test
    fun passwordValidator_enforcesAllSecurityRules() {
        val weak = AuthValidators.validatePassword("hipatia1", "hipatia1")
        assertFalse(weak.hasUppercase)
        assertFalse(weak.hasSpecialChar)
        assertFalse(weak.isValid)

        val mismatch = AuthValidators.validatePassword("Hipatia#2026", "Hipatia#2027")
        assertTrue(mismatch.hasMinLength)
        assertTrue(mismatch.hasUppercase)
        assertTrue(mismatch.hasLowercase)
        assertTrue(mismatch.hasDigit)
        assertTrue(mismatch.hasSpecialChar)
        assertFalse(mismatch.passwordsMatch)
        assertFalse(mismatch.isValid)

        val strong = AuthValidators.validatePassword("Hipatia#2026", "Hipatia#2026")
        assertTrue(strong.isValid)
    }

    @Test
    fun handleValidator_normalizesAndRejectsInvalidHandles() {
        assertEquals("elena.lectora", AuthValidators.normalizeHandle(" @Elena.Lectora "))
        assertTrue(AuthValidators.isValidHandle("@Elena.Lectora_1"))
        assertFalse(AuthValidators.isValidHandle("ab"))
        assertFalse(AuthValidators.isValidHandle("con espacios"))
    }

    @Test
    fun pollDocument_computesConflictFreeVotesFromUserMap() {
        val pollDoc = PollDocument(
            id = "poll_dec",
            title = "Elección Diciembre",
            deadlineLabel = "Domingo 28",
            options = listOf(
                PollOptionEmbedded(id = "opt_a", title = "Piranesi", author = "Clarke", pages = 272),
                PollOptionEmbedded(id = "opt_b", title = "Babel", author = "Borges", pages = 216)
            ),
            votesByUser = mapOf(
                "uid_1" to "opt_a",
                "uid_2" to "opt_a",
                "uid_3" to "opt_b"
            )
        )

        val uiModel = pollDoc.toUiModel(currentUid = "uid_2")
        assertEquals("opt_a", uiModel.selectedOptionId)
        assertEquals(2, uiModel.options.first { it.id == "opt_a" }.votes)
        assertEquals(1, uiModel.options.first { it.id == "opt_b" }.votes)
        assertEquals(67, uiModel.percentageFor("opt_a"))
    }

    @Test
    fun clubRole_resolvesAdminSupervisorAndMember() {
        assertEquals(ClubRole.ADMIN, ClubRole.fromWireName("admin"))
        assertEquals(ClubRole.SUPERVISOR, ClubRole.fromWireName("SUPERVISOR"))
        assertEquals(ClubRole.MEMBER, ClubRole.fromWireName("Member"))
    }

    @Test
    fun librarySanitizer_preventsPathTraversalAndHandlesMissingMetadata() {
        val safeName = LibrarySanitizer.sanitizeFileName("../../etc/passwd;rm -rf")
        assertFalse(safeName.contains(".."))
        assertFalse(safeName.contains("/"))

        val partialBook = LibrarySanitizer.normalizeShadowBook(
            id = "../malicious_id",
            rawTitle = "<b>Códice Perdido</b> &amp; Fragmentos",
            rawAuthor = "Ni idea",
            rawGenre = null,
            rawSynopsis = "<script></script>",
            rawPages = 0,
            rawFormats = emptyList(),
            md5Hash = "8f9c2e1b4a7d6e5f3c2b1a0987654321",
            mirrorUrls = listOf(
                "javascript:alert(1)",
                "http://insecure.mirror/book",
                "https://annas-archive.org/md5/8f9c2e1b4a7d6e5f3c2b1a0987654321"
            )
        )

        assertEquals("Códice Perdido & Fragmentos", partialBook.title)
        assertEquals("Autor no especificado en origen", partialBook.author)
        assertEquals(0, partialBook.pages)
        assertEquals(listOf("EPUB", "PDF"), partialBook.availableFormats)
        assertEquals(1, partialBook.mirrorUrls.size)
        assertFalse(partialBook.hasCompleteMetadata)
        assertTrue(partialBook.chapters.isEmpty())
    }

    @Test
    fun librarySanitizer_calculatesReadingMetricsSafelyIncludingExactRemainingWords() {
        val zeroMetrics = LibrarySanitizer.calculateKindleMetrics(currentPageIndex = 0, totalPages = 0)
        assertEquals(1, zeroMetrics.currentPage)
        assertEquals(1, zeroMetrics.totalPages)
        assertEquals(100, zeroMetrics.completedPercent)
        assertEquals(0, zeroMetrics.remainingPercent)
        assertEquals(0, zeroMetrics.estimatedRemainingMinutes)

        val midMetrics = LibrarySanitizer.calculateKindleMetrics(
            currentPageIndex = 4,
            totalPages = 10,
            exactRemainingWords = 2150,
            readingSpeedWpm = 215
        )
        assertEquals(5, midMetrics.currentPage)
        assertEquals(10, midMetrics.totalPages)
        assertEquals(50, midMetrics.completedPercent)
        assertEquals(50, midMetrics.remainingPercent)
        assertEquals(10, midMetrics.estimatedRemainingMinutes)

        val lastPageMetrics = LibrarySanitizer.calculateKindleMetrics(
            currentPageIndex = 9,
            totalPages = 10,
            exactRemainingWords = 150,
            readingSpeedWpm = 215
        )
        assertEquals(0, lastPageMetrics.estimatedRemainingMinutes)
    }

    @Test
    fun clubBookDocument_calculatesBothPersonalAndCollectiveProgress() {
        val doc = ClubBookDocument(
            id = "book_name_of_rose",
            title = "El nombre de la rosa",
            author = "Umberto Eco",
            pages = 592,
            progressByUser = mapOf(
                "uid_elena" to 0.80f,
                "uid_marco" to 0.40f
            )
        )

        val uiModel = doc.toUiModel(currentUid = "uid_elena")
        assertEquals(0.80f, uiModel.personalProgressFraction, 0.001f)
        assertEquals(0.60f, uiModel.progressFraction, 0.001f)
    }

    @Test
    fun epubBookParser_writesAndParsesValidOebpsEpubRoundTrip() {
        val originalBook = sampleTestBook()
        val buffer = ByteArrayOutputStream()

        EpubBookParser.writeValidEpubStream(originalBook, buffer)
        val epubBytes = buffer.toByteArray()
        assertTrue(epubBytes.size > 300)

        val parsedChapters = EpubBookParser.parseEpubStream(
            java.io.ByteArrayInputStream(epubBytes)
        )
        assertEquals(originalBook.chapters.size, parsedChapters.size)
        assertEquals(originalBook.chapters.first().title, parsedChapters.first().title)
        assertTrue(parsedChapters.first().paragraphs.first().contains("En el principio era el Verbo"))
    }

    @Test
    fun epubBookParser_filtersTechnicalFilenamesFromChapterHeadings() {
        assertTrue(EpubBookParser.isGenericOrTechnicalHeading("index_split_004"))
        assertTrue(EpubBookParser.isGenericOrTechnicalHeading("Section0012.xhtml"))
        assertTrue(EpubBookParser.isGenericOrTechnicalHeading("part0001"))
        assertTrue(EpubBookParser.isGenericOrTechnicalHeading("calibre_toc"))
        assertFalse(EpubBookParser.isGenericOrTechnicalHeading("Capítulo 4: La sombra del viento"))
        assertFalse(EpubBookParser.isGenericOrTechnicalHeading("Prólogo"))
    }

    @Test
    fun pdfTextExtractor_decompressesFlateDecodeStreamsForQuoteSelection() {
        val contentStream = """
            BT
            /F1 12 Tf
            (En un lugar de la Mancha de cuyo nombre no quiero acordarme vivia un hidalgo.) Tj
            [(No ha mucho tiempo que vivia un hidalgo de los de lanza en astillero.)] TJ
            ET
        """.trimIndent().toByteArray(StandardCharsets.ISO_8859_1)

        val deflater = Deflater()
        deflater.setInput(contentStream)
        deflater.finish()
        val compressedOut = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            compressedOut.write(buf, 0, n)
        }
        deflater.end()

        val fakePdf = ByteArrayOutputStream().apply {
            write("%PDF-1.4\n1 0 obj << /Filter /FlateDecode >>\nstream\n".toByteArray(StandardCharsets.ISO_8859_1))
            write(compressedOut.toByteArray())
            write("\nendstream\nendobj\n%%EOF".toByteArray(StandardCharsets.ISO_8859_1))
        }.toByteArray()

        val chapters = LocalBookStorageManager.extractReadableParagraphsFromPdfBytes(fakePdf, "Don Quijote")
        assertTrue(chapters.isNotEmpty())
        val allText = chapters.flatMap { it.paragraphs }.joinToString(" ")
        assertTrue(allText.contains("En un lugar de la Mancha"))
    }

    @Test
    fun userReadingStateDocument_preservesQuotesBookmarksAndProgressRoundTrip() {
        val original = ReaderBookState(
            bookId = "ia_test_book",
            lastPageIndex = 14,
            totalPages = 120,
            personalProgressFraction = 0.25f,
            preferredFormat = "PDF",
            readerPaperTheme = "NIGHT",
            bookmarks = listOf(
                KindleBookmark("bm_1", 14, "Cap. 2", 253, "Pág. 15")
            ),
            highlights = listOf(
                KindleHighlightQuote("hl_1", "Cap. 2", 14, 253, "Cita importante", "Nota personal", true)
            ),
            bookTitle = "Libro de prueba",
            bookAuthor = "Autor real"
        )

        val restored = UserReadingStateDocument.fromUiModel(original).toUiModel()
        assertEquals(original.bookId, restored.bookId)
        assertEquals(original.lastPageIndex, restored.lastPageIndex)
        assertEquals(original.personalProgressFraction, restored.personalProgressFraction, 0.0001f)
        assertEquals("NIGHT", restored.readerPaperTheme)
        assertEquals(1, restored.bookmarks.size)
        assertEquals(1, restored.highlights.size)
        assertEquals("Cita importante", restored.highlights.first().quoteText)
        assertEquals("Nota personal", restored.highlights.first().personalNote)
    }

    @Test
    fun epubBookParser_convertsFullBookPlainTextIntoPaginatedChapters() {
        val samplePlainText = buildString {
            appendLine("CAPÍTULO I")
            appendLine()
            repeat(6) { idx ->
                appendLine(
                    "Vine a Comala porque me dijeron que acá vivía mi padre, un tal Pedro Páramo. " +
                        "Mi madre me lo dijo. Y yo le prometí que vendría a verlo en cuanto ella muriera ($idx)."
                )
                appendLine()
            }
            appendLine("CAPÍTULO II")
            appendLine()
            repeat(6) { idx ->
                appendLine(
                    "Era ese tiempo de la canícula, cuando el aire de agosto sopla caliente, " +
                        "envenenado por el olor podrido de las saponarias ($idx)."
                )
                appendLine()
            }
        }

        val chapters = EpubBookParser.parsePlainTextToChapters(
            rawText = samplePlainText,
            bookTitle = "Pedro Páramo"
        )
        assertEquals(2, chapters.size)
        assertEquals("CAPÍTULO I", chapters[0].title)
        assertEquals("CAPÍTULO II", chapters[1].title)
    }

    @Test
    fun shadowCatalogRepository_detectsLanguageAndSubjectTagsAccurately() {
        val englishRpg = ShadowCatalogRepository.resolveLanguageLabel(
            rawLanguage = null,
            collections = listOf("opensource"),
            title = "Mistborn RPG books",
            identifier = "cosmere-mistborn-handbook"
        )
        assertEquals("Inglés", englishRpg)

        val spanishBook = ShadowCatalogRepository.resolveLanguageLabel(
            rawLanguage = "",
            collections = listOf("opensource"),
            title = "El Héroe de las Eras - Nacidos de la Bruma",
            identifier = "el-heroe-de-las-eras"
        )
        assertEquals("Español", spanishBook)

        val romanianBook = ShadowCatalogRepository.resolveLanguageLabel(
            rawLanguage = null,
            collections = listOf("sisi_papi_archive"),
            title = "Sanderson, Brandon Nascuti Din Ceata 1. Ultimul Imperiu",
            identifier = "sanderson-brandon-nascuti-din-ceata-1"
        )
        assertEquals("Rumano", romanianBook)

        val translatedTags = ShadowCatalogRepository.formatSubjectTags(
            rawSubjects = listOf("Fantasy", "Epic", "Adventure", "OpenLibrary_Staff"),
            title = "El Camino de los Reyes"
        ).orEmpty()
        assertTrue(translatedTags.contains("Fantasía"))
        assertFalse(translatedTags.contains("OpenLibrary", ignoreCase = true))
    }

    @Test
    fun shadowCatalogRepository_cleansBracketedArchiveTitlesAndChecksCompleteMetadata() {
        val (cleanTitle, extractedAuthor) = ShadowCatalogRepository.cleanRawArchiveTitleAndAuthor(
            rawTitle = "[IA] Isabel Allende (2023) El viento conoce mi nombre",
            rawAuthor = "Ni idea"
        )
        assertEquals("El viento conoce mi nombre", cleanTitle)
        assertEquals("Isabel Allende", extractedAuthor)

        val exactBook = LibrarySanitizer.normalizeShadowBook(
            id = "ia_el-nombre-del-viento_202504",
            rawTitle = "El Nombre Del Viento",
            rawAuthor = "Patrick Rothfuss",
            rawGenre = "Fantasía",
            rawSynopsis = "Atípica, profunda y sincera, El nombre del viento es una novela de aventuras y magia.",
            rawPages = 643,
            rawFormats = listOf("PDF", "EPUB"),
            mirrorUrls = listOf("https://archive.org/metadata/el-nombre-del-viento_202504"),
            coverUrl = "https://archive.org/services/img/el-nombre-del-viento_202504"
        )
        val partialBook = LibrarySanitizer.normalizeShadowBook(
            id = "ia_other",
            rawTitle = "El viento en los sauces",
            rawAuthor = "Ni idea",
            rawGenre = null,
            rawSynopsis = "Corto",
            rawPages = 0,
            rawFormats = listOf("EPUB")
        )

        assertTrue(exactBook.hasCompleteMetadata)
        assertFalse(partialBook.hasCompleteMetadata)
    }

    @Test
    fun epubBookParser_cleansTesseractOcrDotLeadersAndExtractsEmbeddedImages() {
        val rawOcrToc = "30. UNO PARA ENEMISTARSE .......ooooooooooooo... 459 32. CUATRO REYES EN TINIEBLAS .......ooooooooooooo... 485"
        val cleanedLines = EpubBookParser.cleanOcrAndFormatParagraphs(rawOcrToc)
        assertEquals(2, cleanedLines.size)
        assertFalse(cleanedLines[0].contains("oooo", ignoreCase = true))
        assertTrue(cleanedLines[0].contains("30. UNO PARA ENEMISTARSE"))
        assertTrue(cleanedLines[1].contains("32. CUATRO REYES EN TINIEBLAS"))
    }

    @Test
    fun shadowCatalogRepository_findsJuneFarrowAndRejectsSingleTokenFalsePositives() {
        val query = "La maldición de June Farrow"
        val normQuery = ShadowCatalogRepository.normalizeForMatch(query)
        val tokens = ShadowCatalogRepository.extractSearchTokens(query)
        val authorTokens = ShadowCatalogRepository.extractSearchTokens("Adrienne Young")

        assertEquals(listOf("maldicion", "june", "farrow"), tokens)

        val lucene = ShadowCatalogRepository.buildInternetArchiveLuceneQuery(
            query = query,
            spanishOnly = false,
            fastDiscoveryMode = false
        )
        assertTrue(lucene.contains("maldicion AND june AND farrow"))
        assertTrue(lucene.contains("june AND farrow"))

        val spanishJuneFarrow = LibrarySanitizer.normalizeShadowBook(
            id = "ed_la_maldicion_de_june_farrow",
            rawTitle = "La maldición de June Farrow",
            rawAuthor = "Adrienne Young",
            rawGenre = "Fantasía · Misterio",
            rawSynopsis = "En el pequeño pueblo de Jasper, June Farrow espera a que se cumpla la maldición familiar.",
            rawPages = 384,
            rawFormats = listOf("EPUB", "PDF")
        )
        val englishJuneFarrow = LibrarySanitizer.normalizeShadowBook(
            id = "ia_unmaking_june_farrow",
            rawTitle = "The Unmaking of June Farrow",
            rawAuthor = "Adrienne Young",
            rawGenre = "Fantasía",
            rawSynopsis = "A mystery in Jasper, North Carolina.",
            rawPages = 352,
            rawFormats = listOf("EPUB"),
            languageLabel = "Inglés"
        )
        val unrelatedMaldicion = LibrarySanitizer.normalizeShadowBook(
            id = "ia_maldicion_faraones",
            rawTitle = "La maldición de los faraones",
            rawAuthor = "Zahi Hawass",
            rawGenre = "Historia",
            rawSynopsis = "Crónica arqueológica del antiguo Egipto y sus tumbas.",
            rawPages = 240,
            rawFormats = listOf("PDF")
        )

        assertTrue(
            ShadowCatalogRepository.isBookRelevantToQuery(
                book = spanishJuneFarrow,
                normalizedQuery = normQuery,
                queryTokens = tokens,
                authorTokens = authorTokens,
                fastDiscoveryMode = false
            )
        )
        assertTrue(
            ShadowCatalogRepository.isBookRelevantToQuery(
                book = englishJuneFarrow,
                normalizedQuery = normQuery,
                queryTokens = tokens,
                authorTokens = authorTokens,
                fastDiscoveryMode = false
            )
        )
        assertFalse(
            ShadowCatalogRepository.isBookRelevantToQuery(
                book = unrelatedMaldicion,
                normalizedQuery = normQuery,
                queryTokens = tokens,
                authorTokens = authorTokens,
                fastDiscoveryMode = false
            )
        )

        val localFiltered = filterCatalogBooks(
            books = listOf(spanishJuneFarrow, unrelatedMaldicion),
            query = "la maldicion de june farrow"
        )
        assertEquals(1, localFiltered.size)
        assertEquals("La maldición de June Farrow", localFiltered.first().title)
    }

    @Test
    fun mirrorCatalogHtmlParser_parsesModernAnnasArchiveSearchResults() {
        val modernMirrorHtml = """
            <html>
                <head><title>Search - Anna's Archive</title></head>
                <body>
                    <div class="flex pt-3 pb-3 border-b">
                        <a href="/md5/9f8e7d6c5b4a3f2e1d0c9b8a7f6e5d4c" class="thumb">
                            <img src="https://mirror.example.org/covers/june_farrow.jpg" />
                        </a>
                        <div>
                            <a href="/md5/9f8e7d6c5b4a3f2e1d0c9b8a7f6e5d4c" class="js-vim-focus">
                                <h3>La maldición de June Farrow</h3>
                            </a>
                            <a href="/search?q=Adrienne+Young">Adrienne Young</a>
                            <div class="text-gray-800">Spanish [es], .epub, 1.5 MB</div>
                        </div>
                    </div>
                </body>
            </html>
        """.trimIndent()

        val mirrorBooks = MirrorCatalogHtmlParser.parseAnnasSearchResults(
            html = modernMirrorHtml,
            baseUrl = "https://mirror.example.org"
        )
        assertEquals(1, mirrorBooks.size)
        assertEquals("La maldición de June Farrow", mirrorBooks.first().title)
        assertEquals("Adrienne Young", mirrorBooks.first().author)
        assertEquals(listOf("EPUB"), mirrorBooks.first().availableFormats)
        assertEquals("https://mirror.example.org/covers/june_farrow.jpg", mirrorBooks.first().coverUrl)
        assertEquals("9f8e7d6c5b4a3f2e1d0c9b8a7f6e5d4c", mirrorBooks.first().md5Hash)
    }

    @Test
    fun shadowCatalogRepository_blocksHistoricalAntiqueLeakAndCoverContaminationForCulpaNuestra() {
        val query = "Culpa nuestra"
        val normQuery = ShadowCatalogRepository.normalizeForMatch(query)
        val tokens = ShadowCatalogRepository.extractSearchTokens(query)
        val authorTokens = ShadowCatalogRepository.extractSearchTokens("Mercedes Ron")

        val realBook = LibrarySanitizer.normalizeShadowBook(
            id = "ed_culpa_nuestra",
            rawTitle = "Culpa nuestra",
            rawAuthor = "Mercedes Ron",
            rawGenre = "Novela Romántica · Juvenil",
            rawSynopsis = "¿Hasta dónde están dispuestos a llegar Nick y Noah? Descúbrelo en el desenlace de la trilogía Culpables.",
            rawPages = 448,
            rawFormats = listOf("EPUB", "PDF")
        )
        val antique1820 = LibrarySanitizer.normalizeShadowBook(
            id = "ia_A11102505",
            rawTitle = "Noticia del origen y establecimiento increible de las lanas finas de España en el Extrangero, por culpa nuestra en no haber impedido mejor su extraccion",
            rawAuthor = "Zapata, Baltasar Antonio",
            rawGenre = "Fondo Antiguo · Libros del Siglo XIX",
            rawSynopsis = "Más detalles PUBLICACIÓN Madrid : Imprenta de don Jose del Collado, 1820 DESCRIPCIÓN 89 p.",
            rawPages = 89,
            rawFormats = listOf("EPUB", "PDF")
        )
        val antique1670Clarin = LibrarySanitizer.normalizeShadowBook(
            id = "ia_clarin_aurora",
            rawTitle = "Clarin de la aurora y excelencias de la purissima reyna de los angeles Maria Señora nuestra preservada de culpa original",
            rawAuthor = "Sarmiento de los Salvadores, Agustin",
            rawGenre = "Mary · Blessed Virgin",
            rawSynopsis = "[10], 280, [4] leaves, [1] folded leaf of plates :| bport. ;|c21 cm. (4to) Signatures: pi1 [par.]",
            rawPages = 600,
            rawFormats = listOf("EPUB", "PDF")
        )
        val antique1670Mystica = LibrarySanitizer.normalizeShadowBook(
            id = "ia_mystica_ciudad",
            rawTitle = "Mystica ciudad de Dios milagro de su omnipotencia historia divina de la Virgen Madre de Dios Señora nuestra restauradora de la culpa de Eva",
            rawAuthor = "María de Jesús de Ágreda",
            rawGenre = "Fondo Antiguo · Siglo XVII",
            rawSynopsis = "Digitized by Google. Madrid, Imprenta de Bernardo de Villa-Diego, 1670.",
            rawPages = 510,
            rawFormats = listOf("PDF")
        )

        assertTrue(ShadowCatalogRepository.isBookRelevantToQuery(realBook, normQuery, tokens, authorTokens))
        assertFalse(ShadowCatalogRepository.isBookRelevantToQuery(antique1820, normQuery, tokens, authorTokens))
        assertFalse(ShadowCatalogRepository.isBookRelevantToQuery(antique1670Clarin, normQuery, tokens, authorTokens))
        assertFalse(ShadowCatalogRepository.isBookRelevantToQuery(antique1670Mystica, normQuery, tokens, authorTokens))

        assertFalse(
            ShadowCatalogRepository.titlesMatchClosely(
                ShadowCatalogRepository.normalizeForMatch(realBook.title),
                ShadowCatalogRepository.normalizeForMatch(antique1820.title)
            )
        )
        assertFalse(ShadowCatalogRepository.authorsAreCompatible("Mercedes Ron", "Zapata, Baltasar Antonio"))

        assertFalse(LocalBookStorageManager.isArchiveCandidateSafeForBook(antique1820, "Culpa nuestra", "Mercedes Ron"))
        assertFalse(LocalBookStorageManager.isArchiveCandidateSafeForBook(antique1670Clarin, "Culpa nuestra", "Mercedes Ron"))
        assertFalse(LocalBookStorageManager.isArchiveCandidateSafeForBook(antique1670Mystica, "Culpa nuestra", "Mercedes Ron"))

        assertTrue(
            LibrarySanitizer.isPlaceholderSynopsis(
                "[10], 280, [4] leaves, [1] folded leaf of plates :| bport. ;|c21 cm. (4to) Signatures: pi1",
                antique1670Clarin.title
            )
        )
        assertTrue(
            LibrarySanitizer.isPlaceholderSynopsis(
                "Más detalles PUBLICACIÓN Madrid : Imprenta de don Jose del Collado, 1820",
                antique1820.title
            )
        )
    }

    @Test
    fun shadowCatalogRepository_cleansLibroAndOceanOfPdfArchiveTitlesAndDisambiguatesHomonyms() {
        assertTrue(LibrarySanitizer.isPlaceholderAuthor("Klv Biblioteca"))

        val (princessTitle, princessAuthor) = ShadowCatalogRepository.cleanRawArchiveTitleAndAuthor(
            rawTitle = "Libro: (1973) La Princesa Prometida (William Goldman)",
            rawAuthor = "Klv Biblioteca"
        )
        assertEquals("La Princesa Prometida", princessTitle)
        assertEquals("William Goldman", princessAuthor)

        val (hazelTitle, _) = ShadowCatalogRepository.cleanRawArchiveTitleAndAuthor(
            rawTitle = "Oceanof PDF.com The Hazel Wood A Novel",
            rawAuthor = "Melissa Albert"
        )
        assertEquals("The Hazel Wood A Novel", hazelTitle)

        val modernPiranesi = LibrarySanitizer.normalizeShadowBook(
            id = "ia_piranesi_202604",
            rawTitle = "Piranesi",
            rawAuthor = "Susanna Clarke",
            rawGenre = "Fantasía",
            rawSynopsis = "La casa de Piranesi es infinita y sus salones encierran un océano entero.",
            rawPages = 272,
            rawFormats = listOf("EPUB", "PDF")
        )
        val antiquePiranesi = LibrarySanitizer.normalizeShadowBook(
            id = "ia_giovanni_piranesi_1761",
            rawTitle = "Le antichita romane opera di Giambattista Piranesi architetto veneziano divisa in quattro tomi",
            rawAuthor = "Piranesi, Giovanni Battista",
            rawGenre = "Fondo Antiguo · Siglo XVIII",
            rawSynopsis = "Digitized by Google. Roma, 1756.",
            rawPages = 320,
            rawFormats = listOf("PDF")
        )

        assertTrue(LocalBookStorageManager.isArchiveCandidateSafeForBook(modernPiranesi, "Piranesi", "Susanna Clarke"))
        assertFalse(LocalBookStorageManager.isArchiveCandidateSafeForBook(antiquePiranesi, "Piranesi", "Susanna Clarke"))
    }

    @Test
    fun localBookStorageManager_rejectsCorruptHistoricalOcrAndPlansFullFlowPdfWithoutTruncation() {
        val corrupt1670Ocr = """
            Digitized by Google
            MYSTICA CIUDAD DE DIOS MILAGRO DE SU OMNIPOTENCIA
            feñora nueftra Madre de Dios reftauradora de la culpa de Eva
            jg» ^» ¿fe 36? nueftra ${'$'}cnora l;iuiii¿c\j i fobre la fanta
            efcr^to en efta perfona ^■|¦£™ mefmo defde hafta fiempre
        """.trimIndent()

        val cleanSpanishProse = """
            Capítulo 1. El regreso a la casa junto al acantilado.
            «¿De verdad crees que no iba a darme cuenta? —preguntó Noah mirando el horizonte—.»
            El viento salado entraba por los ventanales abiertos mientras las olas rompían con calma abajo.
            Habían pasado cuatro años desde aquella última conversación, pero cada palabra seguía viva.
        """.trimIndent()

        assertTrue(LocalBookStorageManager.isCorruptOcrText(corrupt1670Ocr))
        assertFalse(LocalBookStorageManager.isCorruptOcrText(cleanSpanishProse))

        val denseChapter = BookChapterContent(
            id = "ch_dense",
            title = "Capítulo 1",
            paragraphs = (1..12).map { idx -> "Párrafo breve número $idx con contenido literario limpio." }
        )
        val densePages = LocalBookStorageManager.planFlowPdfPages(
            chapters = listOf(denseChapter),
            fallbackTitle = "Prueba densa",
            wrapLine = { text, _ -> listOf(text) }
        )
        assertEquals(1, densePages.size)
        assertEquals(13, densePages.first().lines.size)

        val longChapters = (1..185).map { chIdx ->
            BookChapterContent(
                id = "ch_$chIdx",
                title = "Capítulo $chIdx",
                paragraphs = (1..26).map { pIdx -> "Línea de texto del capítulo $chIdx, párrafo $pIdx." }
            )
        }
        val longBookPages = LocalBookStorageManager.planFlowPdfPages(
            chapters = longChapters,
            fallbackTitle = "Novela extensa",
            wrapLine = { text, _ -> listOf(text) }
        )
        assertTrue("No debe truncar libros largos en 160 páginas", longBookPages.size > 170)
        val totalRenderedBodyLines = longBookPages.sumOf { page -> page.lines.count { !it.isChapterTitle } }
        assertEquals(185 * 26, totalRenderedBodyLines)
    }

    @Test
    fun hipatiaHttpClient_detectsAntiBotChallengesAndPersistsHostCookies() {
        assertTrue(HipatiaHttpClient.isAntiBotResponse(403, "<html><title>DDoS-Guard</title></html>"))
        assertTrue(
            HipatiaHttpClient.isAntiBotResponse(
                503,
                "<html><body><div class=\"cf-browser-verification\">Just a moment...</div></body></html>"
            )
        )
        assertFalse(HipatiaHttpClient.isAntiBotResponse(200, "<html>DDoS-Guard</html>"))
        assertFalse(HipatiaHttpClient.isAntiBotResponse(404, "Not Found"))
        assertFalse(HipatiaHttpClient.isAntiBotResponse(403, null))

        assertTrue(HipatiaHttpClient.isCloudflareOrDdosBlock(429, "challenge", "rate limit"))
        assertTrue(HipatiaHttpClient.isCloudflareOrDdosBlock(403, null, "<html><title>Just a moment...</title></html>"))
        assertFalse(HipatiaHttpClient.isCloudflareOrDdosBlock(200, null, "<html>OK</html>"))

        HipatiaHttpClient.clearCookies()
        try {
            val futureExpiry = System.currentTimeMillis() + 3_600_000L
            val pastExpiry = System.currentTimeMillis() - 60_000L

            val validCookie = Cookie.Builder()
                .name("cf_clearance")
                .value("valid_token_123")
                .domain("annas-archive.org")
                .path("/")
                .expiresAt(futureExpiry)
                .secure()
                .build()

            val expiredCookie = Cookie.Builder()
                .name("stale_session")
                .value("expired_456")
                .domain("annas-archive.org")
                .path("/")
                .expiresAt(pastExpiry)
                .build()

            HipatiaHttpClient.saveCookiesForUrl(
                "https://annas-archive.org/search?q=dune",
                listOf(validCookie, expiredCookie)
            )

            val matching = HipatiaHttpClient.getCookiesForUrl("https://annas-archive.org/md5/1234")
            assertEquals(1, matching.size)
            assertEquals("cf_clearance", matching.first().name)
            assertEquals("valid_token_123", matching.first().value)

            val otherHostCookies = HipatiaHttpClient.getCookiesForUrl("https://other-mirror.example/md5/1234")
            assertTrue(otherHostCookies.isEmpty())
        } finally {
            HipatiaHttpClient.clearCookies()
        }
    }

    @Test
    fun slumCatalogueManager_parsesCardsProtectionsLatencyAndSortsExcludingDown() {
        val slumZlibHtml = """
            <html><body>
                <div class="card" id="card-cf">
                    <a class="card-title" href="https://cf.z-lib.gl/">cf.z-lib.gl</a>
                    <span class="status-badge status-protected">PROTECTED</span>
                    <div><strong>Protected Site</strong><span>Cloudflare</span></div>
                    <div>Status: 403</div>
                    <div>Latency: 90 ms</div>
                </div>
                <div class="card" id="card-down">
                    <a class="card-title" href="https://down.z-lib.gl/">down.z-lib.gl</a>
                    <span class="status-badge status-down">DOWN</span>
                    <div>Status: 502</div>
                    <div>Latency: 25 ms</div>
                </div>
                <div class="card" id="card-diamwall">
                    <a class="card-title" href="https://dw.z-lib.gl/">dw.z-lib.gl</a>
                    <span class="status-badge status-protected">PROTECTED</span>
                    <div><strong>Protected Site</strong><span>DiamWall</span></div>
                    <div>Status: 307</div>
                    <div>Latency: 140 ms</div>
                </div>
                <div class="card" id="card-ddg">
                    <a class="card-title" href="https://ddg.z-lib.gl/">ddg.z-lib.gl</a>
                    <span class="status-badge status-protected">PROTECTED</span>
                    <div><strong>Protected Site</strong><span>DDoS-Guard</span></div>
                    <div>Status: 403</div>
                    <div>Latency: 75 ms</div>
                </div>
                <div class="card" id="card-up-slow">
                    <a class="card-title" href="https://slow.z-lib.gl/">slow.z-lib.gl</a>
                    <span class="status-badge status-up">UP</span>
                    <div>Status: 200</div>
                    <div>Latency: 310 ms</div>
                </div>
                <div class="card" id="card-up-fast">
                    <a class="card-title" href="https://fast.z-lib.gl/">fast.z-lib.gl</a>
                    <span class="status-badge status-up">UP</span>
                    <div>Status: 200</div>
                    <div>Latency: 110 ms</div>
                </div>
            </body></html>
        """.trimIndent()

        val parsed = SlumCatalogueManager.parseSlumPageHtml(slumZlibHtml, MirrorService.ZLIBRARY)
        assertEquals(6, parsed.size)

        val cf = parsed.first { it.host == "cf.z-lib.gl" }
        assertEquals(SlumStatus.PROTECTED, cf.status)
        assertEquals(Protection.CLOUDFLARE, cf.protection)
        assertEquals(403, cf.httpStatus)
        assertEquals(90, cf.latencyMs)
        assertFalse(cf.protection.solvableHeadless)

        val dw = parsed.first { it.host == "dw.z-lib.gl" }
        assertEquals(SlumStatus.PROTECTED, dw.status)
        assertEquals(Protection.DIAMWALL, dw.protection)
        assertTrue(dw.protection.solvableHeadless)

        val ddg = parsed.first { it.host == "ddg.z-lib.gl" }
        assertEquals(Protection.DDOS_GUARD, ddg.protection)

        val down = parsed.first { it.host == "down.z-lib.gl" }
        assertEquals(SlumStatus.DOWN, down.status)
        assertTrue(down.isDown)

        val sorted = SlumCatalogueManager.sortAuto(parsed)
        assertEquals(
            listOf(
                "fast.z-lib.gl",
                "slow.z-lib.gl",
                "dw.z-lib.gl",
                "ddg.z-lib.gl",
                "cf.z-lib.gl",
                "down.z-lib.gl"
            ),
            sorted.map { it.host }
        )

        val otherHtml = """
            <html><body>
                <div class="card" id="o1">
                    <a class="card-title" href="https://welib.org/">welib.org</a>
                    <span class="status-badge status-up">UP</span>
                    <div>Status: 200</div>
                    <div>Latency: 180 ms</div>
                </div>
                <div class="card" id="o2">
                    <a class="card-title" href="https://libstc.nexus/">libstc.nexus</a>
                    <span class="status-badge status-up">UP</span>
                </div>
                <div class="card" id="o3">
                    <a class="card-title" href="https://liber3.eth.limo/">liber3.eth.limo</a>
                    <span class="status-badge status-up">UP</span>
                </div>
                <div class="card" id="o4">
                    <a class="card-title" href="https://library.memoryoftheworld.org/">motw</a>
                    <span class="status-badge status-up">UP</span>
                </div>
            </body></html>
        """.trimIndent()
        val welibSites = SlumCatalogueManager.parseSlumPageHtml(otherHtml, MirrorService.WELIB)
        assertEquals(listOf("welib.org"), welibSites.map { it.host })

        SlumCatalogueManager.resetForTests()
        try {
            SlumCatalogueManager.seedCacheForTests(mapOf(MirrorService.ZLIBRARY to parsed))
            val allEnabled = SlumCatalogueManager.enabledUrls(MirrorService.ZLIBRARY)
            assertEquals(
                listOf(
                    "https://fast.z-lib.gl",
                    "https://slow.z-lib.gl",
                    "https://dw.z-lib.gl",
                    "https://ddg.z-lib.gl",
                    "https://cf.z-lib.gl"
                ),
                allEnabled
            )
            assertFalse(allEnabled.contains("https://down.z-lib.gl"))

            val headlessOnly = SlumCatalogueManager.enabledUrls(
                service = MirrorService.ZLIBRARY,
                headlessOnly = true
            )
            assertEquals(
                listOf(
                    "https://fast.z-lib.gl",
                    "https://slow.z-lib.gl",
                    "https://dw.z-lib.gl"
                ),
                headlessOnly
            )
        } finally {
            SlumCatalogueManager.resetForTests()
        }
    }

    @Test
    fun mirrorCatalogHtmlParser_parsesLibgenTablesAndAdsDownloadLinks() {
        val tableLibgenHtml = """
            <table id="tablelibgen" class="table table-striped">
                <tbody>
                    <tr>
                        <td><a href="edition.php?id=207151774"><img src="/fictioncovers/9532000/babd26a51056fda3f8ca378fd173fab9_small.jpg" /></a></td>
                        <td><a href="edition.php?id=207151774">The Unmaking of June Farrow</a><br><a href="edition.php?id=207151774"><i><font color="green">9780593598672</font></i></a></td>
                        <td>Young, Adrienne</td>
                        <td>Delacorte Press</td>
                        <td>2023</td>
                        <td>English</td>
                        <td>352</td>
                        <td><a href="/file.php?id=114503231">924 kB</a></td>
                        <td>epub</td>
                        <td><a href="/ads.php?md5=babd26a51056fda3f8ca378fd173fab9"><span class="badge">1</span></a></td>
                    </tr>
                    <tr>
                        <td><a href="edition.php?id=149908661"><img src="/fictioncovers/7577000/0afbbb02880f7c268425769cdd7bd864_small.jpg" /></a></td>
                        <td><a href="edition.php?id=149908661">The Unmaking of June Farrow</a></td>
                        <td>Adrienne Young</td>
                        <td>Delacorte Press</td>
                        <td>2023</td>
                        <td>English</td>
                        <td>0</td>
                        <td>1 MB</td>
                        <td>azw3</td>
                        <td><a href="/ads.php?md5=0afbbb02880f7c268425769cdd7bd864"><span class="badge">1</span></a></td>
                    </tr>
                    <tr>
                        <td><a href="edition.php?id=300001"><img src="/fictioncovers/1000/4d33856ac8e15596886595dc39fa4392_small.jpg" /></a></td>
                        <td><a href="edition.php?id=300001">Culpa nuestra (Culpables 3)</a></td>
                        <td>Mercedes Ron</td>
                        <td>Montena</td>
                        <td>2024</td>
                        <td>Spanish</td>
                        <td>448</td>
                        <td>692 kB</td>
                        <td>epub</td>
                        <td><a href="/ads.php?md5=4d33856ac8e15596886595dc39fa4392"><span class="badge">1</span></a></td>
                    </tr>
                </tbody>
            </table>
        """.trimIndent()

        val liBooks = MirrorCatalogHtmlParser.parseLibgenResults(
            html = tableLibgenHtml,
            baseUrl = "https://libgen.gl",
            allRepositoryMirrors = listOf("https://libgen.gl", "https://libgen.li")
        )
        assertEquals(2, liBooks.size)
        assertEquals("The Unmaking of June Farrow", liBooks[0].title)
        assertEquals("Young, Adrienne", liBooks[0].author)
        assertEquals(listOf("EPUB"), liBooks[0].availableFormats)
        assertEquals("babd26a51056fda3f8ca378fd173fab9", liBooks[0].md5Hash)
        assertTrue(liBooks[0].mirrorUrls.contains("https://libgen.gl/ads.php?md5=babd26a51056fda3f8ca378fd173fab9"))
        assertTrue(liBooks[0].mirrorUrls.contains("https://libgen.li/ads.php?md5=babd26a51056fda3f8ca378fd173fab9"))
        assertEquals("Culpa nuestra (Culpables 3)", liBooks[1].title)
        assertEquals("Español", liBooks[1].languageLabel)
        assertEquals(448, liBooks[1].pages)

        assertTrue(
            LocalBookStorageManager.isRepositoryCandidateSafeForBook(
                candidate = liBooks[0],
                targetTitle = "La maldición de June Farrow",
                targetAuthor = "Adrienne Young"
            )
        )

        val legacyTableHtml = """
            <table class="c">
                <tbody>
                    <tr>
                        <td>101</td>
                        <td>Frank Herbert</td>
                        <td><a href="book/index.php?md5=11112222333344445555666677778888">Dune</a></td>
                        <td>Ace</td>
                        <td>1965</td>
                        <td>412</td>
                        <td>English</td>
                        <td>1.4 MB</td>
                        <td>pdf</td>
                        <td><a href="/ads.php?md5=11112222333344445555666677778888">[1]</a></td>
                    </tr>
                </tbody>
            </table>
        """.trimIndent()
        val legacyBooks = MirrorCatalogHtmlParser.parseLibgenResults(
            html = legacyTableHtml,
            baseUrl = "https://libgen.is"
        )
        assertEquals(1, legacyBooks.size)
        assertEquals("Dune", legacyBooks[0].title)
        assertEquals("Frank Herbert", legacyBooks[0].author)
        assertEquals(listOf("PDF"), legacyBooks[0].availableFormats)
        assertEquals("11112222333344445555666677778888", legacyBooks[0].md5Hash)

        val adsHtml = """
            <div id="download">
                <h2><a href="get.php?md5=8f9c2e1b4a7d6e5f3c2b1a0987654321&key=abc123">GET</a></h2>
                <ul>
                    <li><a href="https://cloudflare-ipfs.com/ipfs/QmCloudflare789">Cloudflare</a></li>
                    <li><a href="https://cdn.example.org/files/book.epub">CDN Direct</a></li>
                </ul>
            </div>
        """.trimIndent()
        val adsLinks = MirrorCatalogHtmlParser.parseLibgenAdsLinks(
            html = adsHtml,
            baseUrl = "https://libgen.gl"
        )
        assertTrue(adsLinks.contains("https://libgen.gl/get.php?md5=8f9c2e1b4a7d6e5f3c2b1a0987654321&key=abc123"))
        assertTrue(adsLinks.contains("https://cdn.example.org/files/book.epub"))
        assertTrue(adsLinks.contains("https://cloudflare-ipfs.com/ipfs/QmCloudflare789"))
        assertTrue(
            adsLinks.indexOf("https://libgen.gl/get.php?md5=8f9c2e1b4a7d6e5f3c2b1a0987654321&key=abc123") <
                adsLinks.indexOf("https://cloudflare-ipfs.com/ipfs/QmCloudflare789")
        )

        val dbErrorHtml = """<div class="alert alert-danger">User 'libgen_get' exceeded max_user_connections</div>"""
        assertTrue(MirrorCatalogHtmlParser.parseLibgenAdsLinks(dbErrorHtml, "https://libgen.gl").isEmpty())

        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        val pdfHeader = "%PDF-1.7\n".toByteArray(StandardCharsets.US_ASCII)
        val htmlDbError = "<div class=\"alert alert-danger\">max_user_connections</div>".toByteArray(StandardCharsets.UTF_8)
        assertTrue(LocalBookStorageManager.isValidEpubOrPdfHeader(zipHeader, zipHeader.size))
        assertTrue(LocalBookStorageManager.isValidEpubOrPdfHeader(pdfHeader, pdfHeader.size))
        assertFalse(LocalBookStorageManager.isValidEpubOrPdfHeader(htmlDbError, htmlDbError.size))
    }

    @Test
    fun mirrorCatalogHtmlParser_parsesZlibraryBookcardsIgnoringHiddenAndParsesAnnasAndWelib() {
        val zLibSearchHtml = """
            <div>
                <z-bookcard id="3210099" href="/book/3210099/abcdef/la-maldicion-de-june-farrow.html"
                    extension="epub" filesize="1.4 MB" language="Spanish" pages="368"
                    download="/dl/3210099/token123">
                    <div slot="title">La maldición de June Farrow</div>
                    <div slot="author">Adrienne Young</div>
                    <img src="/covers/3210099.jpg" />
                </z-bookcard>
                <z-bookcard hidden id="9990001" href="/book/9990001/zzz/hidden-direct.html"
                    extension="epub" filesize="1.0 MB" language="Spanish">
                    <div slot="title">Tarjeta Oculta Directa</div>
                    <div slot="author">Fantasma</div>
                </z-bookcard>
                <div aria-hidden="true">
                    <z-bookcard id="9990002" href="/book/9990002/yyy/hidden-ancestor.html"
                        extension="pdf" filesize="2.0 MB" language="Spanish">
                        <div slot="title">Tarjeta Oculta Ancestro</div>
                        <div slot="author">Fantasma</div>
                    </z-bookcard>
                </div>
            </div>
        """.trimIndent()

        val zLibBooks = MirrorCatalogHtmlParser.parseZlibraryHtmlResults(
            html = zLibSearchHtml,
            baseUrl = "https://es.z-lib.gl"
        )
        assertEquals(1, zLibBooks.size)
        assertEquals("La maldición de June Farrow", zLibBooks[0].title)
        assertEquals("Adrienne Young", zLibBooks[0].author)
        assertEquals("Español", zLibBooks[0].languageLabel)
        assertEquals(368, zLibBooks[0].pages)
        assertTrue(zLibBooks[0].mirrorUrls.contains("https://es.z-lib.gl/dl/3210099/token123"))
        assertTrue(zLibBooks[0].mirrorUrls.contains("https://es.z-lib.gl/book/3210099/abcdef/la-maldicion-de-june-farrow.html"))

        val zLibDetailHtml = """
            <div>
                <a class="btn btn-primary dlButton" href="/dl/3210099/visible987?type=epub">Descargar EPUB</a>
                <template><a href="/dl/3210099/template111?type=epub">Oculto</a></template>
            </div>
        """.trimIndent()
        val zLibDlLinks = MirrorCatalogHtmlParser.parseZlibraryBookPage(zLibDetailHtml, "https://es.z-lib.gl")
        assertEquals(
            listOf(
                "https://es.z-lib.gl/dl/3210099/visible987?type=epub",
                "https://es.z-lib.gl/dl/3210099/template111?type=epub"
            ),
            zLibDlLinks
        )

        val nonAnnaHtml = """<html><head><title>GitLab Community Edition</title></head><body><a href="/md5/11112222333344445555666677778888">Fake</a></body></html>"""
        assertTrue(MirrorCatalogHtmlParser.parseAnnasSearchResults(nonAnnaHtml, "https://annas-archive.se").isEmpty())

        val annasHtml = """
            <html>
                <head><title>Search - Anna's Archive</title></head>
                <body>
                    <div class="flex pt-3 pb-3 border-b">
                        <a href="/md5/11112222333344445555666677778888" class="js-vim-focus">
                            <img src="/covers/dune.jpg" />
                            <h3>Dune</h3>
                        </a>
                        <a href="/search?q=Frank+Herbert">Frank Herbert</a>
                        <div class="text-gray-800">Spanish [es], .epub, 1.4 MB</div>
                    </div>
                    <div class="flex pt-3 pb-3 border-b">
                        <a href="/md5/aaaabbbbccccddddeeeeffff00001111" class="js-vim-focus">
                            <h3>Clon vacío</h3>
                        </a>
                        <div class="text-gray-800">Spanish [es], .epub, 1 B</div>
                    </div>
                    <div class="flex pt-3 pb-3 border-b">
                        <a href="/md5/99998888777766665555444433332222" class="js-vim-focus">
                            <img data-src="https://cdn.example.org/fundacion.jpg" />
                            <h3>Fundación</h3>
                        </a>
                        <a href="/search?q=Isaac+Asimov">Isaac Asimov</a>
                        <div class="text-gray-800">Spanish [es], .pdf, 2.1 MB</div>
                    </div>
                </body>
            </html>
        """.trimIndent()
        val annasBooks = MirrorCatalogHtmlParser.parseAnnasSearchResults(annasHtml, "https://annas-archive.se")
        assertEquals(2, annasBooks.size)
        assertEquals("Dune", annasBooks[0].title)
        assertEquals("Frank Herbert", annasBooks[0].author)
        assertEquals("11112222333344445555666677778888", annasBooks[0].md5Hash)
        assertEquals(listOf("EPUB"), annasBooks[0].availableFormats)
        assertEquals("https://annas-archive.se/covers/dune.jpg", annasBooks[0].coverUrl)
        assertEquals("Fundación", annasBooks[1].title)
        assertEquals(listOf("PDF"), annasBooks[1].availableFormats)

        val welibSearchHtml = """
            <div class="grid">
                <div class="book-card">
                    <a href="/md5/abcdef1234567890abcdef1234567890">
                        <img data-src="/covers/el_aleph.jpg" />
                        <h2>El Aleph</h2>
                    </a>
                    <a href="/search?q=Jorge+Luis+Borges">Jorge Luis Borges</a>
                    <div class="overflow-x-auto whitespace-nowrap">
                        <span>EPUB</span>
                        <span>· Spanish</span>
                        <span>· 1.3 MB</span>
                        <span>· 1949</span>
                    </div>
                </div>
                <div class="book-card">
                    <a href="/md5/00001111222233334444555566667777">
                        <h2>Formato no soportado</h2>
                    </a>
                    <div class="overflow-x-auto whitespace-nowrap">
                        <span>DJVU</span>
                    </div>
                </div>
            </div>
        """.trimIndent()
        val welibBooks = MirrorCatalogHtmlParser.parseWelibResults(welibSearchHtml, "https://welib.org")
        assertEquals(1, welibBooks.size)
        assertEquals("El Aleph", welibBooks[0].title)
        assertEquals("Jorge Luis Borges", welibBooks[0].author)
        assertEquals("Español", welibBooks[0].languageLabel)
        assertEquals(listOf("EPUB"), welibBooks[0].availableFormats)
        assertEquals("1.3 MB", welibBooks[0].fileSizeLabel)
        assertEquals("WeLib", welibBooks[0].sourceLabel)
        assertEquals("https://welib.org/covers/el_aleph.jpg", welibBooks[0].coverUrl)

        val welibDetailHtml = """
            <div>
                <a class="js-partner-download-link" href="https://cdn.welib.org/dl/el_aleph.epub">Partner</a>
                <a href="/fast_download/abcdef1234567890abcdef1234567890/0/0">Fast</a>
                <a href="/slow_download/abcdef1234567890abcdef1234567890/0/0">Slow</a>
            </div>
        """.trimIndent()
        val welibLinks = MirrorCatalogHtmlParser.parseWelibDownloadLinks(
            html = welibDetailHtml,
            pageUrl = "https://welib.org/md5/abcdef1234567890abcdef1234567890"
        )
        assertEquals(
            listOf(
                "https://cdn.welib.org/dl/el_aleph.epub",
                "https://welib.org/fast_download/abcdef1234567890abcdef1234567890/0/0"
            ),
            welibLinks
        )
        assertFalse(welibLinks.any { it.contains("/slow_download/") })
    }

    @Test
    fun zLibraryEapiClient_parsesSearchAndFileDownloadJsonCleanly() {
        val searchJson = """
            {
              "success": 1,
              "books": [
                {
                  "id": 456123,
                  "hash": "a1b2c3",
                  "title": "Los pilares de la Tierra",
                  "author": "Ken Follett",
                  "year": "1989",
                  "language": "spanish",
                  "extension": "epub",
                  "pages": 1040,
                  "filesizeString": "2.8 MB",
                  "cover": "https://covers.z-lib.gl/456123.jpg",
                  "description": "Novela histórica ambientada en la Inglaterra medieval."
                },
                {
                  "id": 456123,
                  "hash": "a1b2c3",
                  "title": "Los pilares de la Tierra (duplicado)"
                },
                {
                  "id": 789012,
                  "hash": "d4e5f6",
                  "title": "El túnel",
                  "author": "Ernesto Sabato",
                  "year": "0",
                  "language": "es",
                  "extension": "pdf",
                  "filesize": 524288
                }
              ]
            }
        """.trimIndent()

        val books = ZLibraryEapiClient.parseSearchResponseJson(searchJson)
        assertEquals(2, books.size)
        assertEquals("zlib-456123-a1b2c3", books[0].id)
        assertEquals("Los pilares de la Tierra", books[0].title)
        assertEquals("Ken Follett", books[0].author)
        assertEquals(listOf("EPUB"), books[0].availableFormats)
        assertEquals("Español", books[0].languageLabel)
        assertEquals("2.8 MB", books[0].fileSizeLabel)
        assertEquals(listOf("zlibrary://book/456123/a1b2c3"), books[0].mirrorUrls)
        assertEquals("Z-Library", books[0].sourceLabel)
        assertTrue(books[0].hasCompleteMetadata)

        assertEquals("El túnel", books[1].title)
        assertEquals(listOf("PDF"), books[1].availableFormats)
        assertEquals("512 KB", books[1].fileSizeLabel)

        assertTrue(ZLibraryEapiClient.parseSearchResponseJson("""{"success": 0, "books": []}""").isEmpty())

        val downloadJson = """
            {
              "success": 1,
              "file": {
                "downloadLink": "https://cdn.z-lib.gl/dl/456123/token.epub",
                "extension": "epub",
                "filename": "Los pilares de la Tierra",
                "allowDownload": true
              }
            }
        """.trimIndent()
        val resolution = ZLibraryEapiClient.parseFileDownloadJson(downloadJson)
        assertNotNull(resolution)
        assertEquals("https://cdn.z-lib.gl/dl/456123/token.epub", resolution!!.downloadUrl)
        assertEquals("epub", resolution.extension)
        assertEquals("Los pilares de la Tierra.epub", resolution.fileName)

        val deniedJson = """
            {
              "success": 1,
              "file": {
                "downloadLink": "https://cdn.z-lib.gl/dl/456123/token.epub",
                "allowDownload": false
              }
            }
        """.trimIndent()
        assertNull(ZLibraryEapiClient.parseFileDownloadJson(deniedJson))
    }

    @Test
    fun zLibraryMirrorsAndChallengeCache_prioritizeActiveHostsAndNormalizeKeys() {
        SlumCatalogueManager.resetForTests()
        ChallengeHtmlCache.clear()
        try {
            val zLibUrlPlus = "https://z-lib.gl/s/La+maldicion+de+June+Farrow"
            val zLibUrlPercent = "https://z-lib.gl/s/La%20maldicion%20de%20June%20Farrow"
            ChallengeHtmlCache.store(zLibUrlPlus, "<html><z-bookcard href='/book/1/hash'>Ok</z-bookcard></html>")
            assertNotNull(ChallengeHtmlCache.get(zLibUrlPercent))

            SlumCatalogueManager.setEnabled(MirrorService.ZLIBRARY, "es.z-lib.gl", false)
            val mirrors = ZLibraryEapiClient.preferredBrowserMirrors()
            assertTrue(mirrors.isNotEmpty())
            assertTrue(mirrors.first().startsWith("https://"))
            assertFalse(mirrors.any { it.contains("es.z-lib.gl") })
            val foIdx = SlumCatalogueManager.ZLIBRARY_EAPI_FALLBACK.indexOf("https://z-lib.fo")
            val glIdx = SlumCatalogueManager.ZLIBRARY_EAPI_FALLBACK.indexOf("https://z-lib.gl")
            assertTrue(foIdx in 0 until glIdx)

            if (mirrors.size >= 2) {
                val firstMirror = mirrors.first()
                val secondMirror = mirrors[1]
                repeat(SlumCatalogueManager.FAILURE_THRESHOLD) {
                    SlumCatalogueManager.recordMirrorFailure(firstMirror)
                }
                val mirrorsAfterCooldown = ZLibraryEapiClient.preferredBrowserMirrors()
                val firstIdxAfter = mirrorsAfterCooldown.indexOf(firstMirror)
                val secondIdxAfter = mirrorsAfterCooldown.indexOf(secondMirror)
                assertTrue(secondIdxAfter >= 0)
                assertTrue(firstIdxAfter == -1 || secondIdxAfter < firstIdxAfter)
            }

            assertEquals("Sin especificar", MirrorCatalogHtmlParser.normalizeLanguageLabel(""))
            assertEquals("Español", MirrorCatalogHtmlParser.normalizeLanguageLabel("spanish"))
            assertEquals("Inglés", MirrorCatalogHtmlParser.normalizeLanguageLabel("en"))
        } finally {
            ChallengeHtmlCache.clear()
            SlumCatalogueManager.resetForTests()
        }
    }
}
