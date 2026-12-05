package com.uncamporojo.hipatia

import com.uncamporojo.hipatia.data.local.LocalBookStorageManager
import com.uncamporojo.hipatia.data.model.UserReadingStateDocument
import com.uncamporojo.hipatia.ui.model.KindleBookmark
import com.uncamporojo.hipatia.ui.model.KindleHighlightQuote
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStatePersistenceTest {

    @Test
    fun readerBookState_jsonRoundTripPreservesReadiumLocatorsAndHighlightColors() {
        val bookLocatorJson = """{"href":"chapter_2.xhtml","type":"application/xhtml+xml","locations":{"progression":0.42,"totalProgression":0.35}}"""
        val bookmarkLocatorJson = """{"href":"chapter_2.xhtml","type":"application/xhtml+xml","locations":{"progression":0.15}}"""
        val highlightLocatorJson = """{"href":"chapter_3.xhtml","type":"application/xhtml+xml","locations":{"progression":0.78},"text":{"highlight":"La biblioteca es infinita"}}"""

        val original = ReaderBookState(
            bookId = "book_borges_01",
            lastPageIndex = 27,
            totalPages = 140,
            personalProgressFraction = 0.35f,
            preferredFormat = "EPUB",
            fontSizeSp = 20,
            useSerifFont = false,
            readerPaperTheme = "PAPYRUS",
            bookmarks = listOf(
                KindleBookmark(
                    id = "bm_readium_1",
                    pageIndex = 12,
                    chapterTitle = "Capítulo II",
                    locNumber = 180,
                    createdAtLabel = "Hoy",
                    locatorJson = bookmarkLocatorJson
                )
            ),
            highlights = listOf(
                KindleHighlightQuote(
                    id = "hl_readium_1",
                    chapterTitle = "Capítulo III",
                    pageIndex = 44,
                    locNumber = 620,
                    quoteText = "La biblioteca es infinita",
                    personalNote = "Tema central",
                    isSharedToClub = true,
                    locatorJson = highlightLocatorJson,
                    highlightColorHex = "#81C784"
                )
            ),
            bookTitle = "Ficciones",
            bookAuthor = "Jorge Luis Borges",
            bookGenre = "Cuento",
            bookSynopsis = "Antología de relatos.",
            bookCoverUrl = "https://example.org/cover.jpg",
            bookSourceLabel = "Gutenberg",
            bookMirrorUrls = listOf("https://example.org/ficciones.epub"),
            readiumLocatorJson = bookLocatorJson,
            fontScale = 1.35f,
            fontFamilyKey = "LITERATA",
            lineHeight = 1.65f,
            pageMargins = 1.25f,
            publisherStyles = false,
            scrollMode = true,
            textAlign = "START"
        )

        val jsonText = LocalBookStorageManager.readerStateToJson(original).toString()
        val restored = LocalBookStorageManager.readerStateFromJson(original.bookId, JSONObject(jsonText))

        assertEquals(original.bookId, restored.bookId)
        assertEquals(original.lastPageIndex, restored.lastPageIndex)
        assertEquals(original.totalPages, restored.totalPages)
        assertEquals(original.personalProgressFraction, restored.personalProgressFraction, 0.0001f)
        assertEquals("PAPYRUS", restored.readerPaperTheme)
        assertEquals(bookLocatorJson, restored.readiumLocatorJson)
        assertEquals(1.35f, restored.fontScale, 0.001f)
        assertEquals("LITERATA", restored.fontFamilyKey)
        assertEquals(1.65f, restored.lineHeight, 0.001f)
        assertEquals(1.25f, restored.pageMargins, 0.001f)
        assertFalse(restored.publisherStyles)
        assertTrue(restored.scrollMode)
        assertEquals("START", restored.textAlign)

        assertEquals(1, restored.bookmarks.size)
        assertEquals(bookmarkLocatorJson, restored.bookmarks.first().locatorJson)

        assertEquals(1, restored.highlights.size)
        assertEquals(highlightLocatorJson, restored.highlights.first().locatorJson)
        assertEquals("#81C784", restored.highlights.first().highlightColorHex)
        assertTrue(restored.highlights.first().isSharedToClub)

        // Also verify Firestore DTO round-trip preserves the new fields
        val firestoreRestored = UserReadingStateDocument.fromUiModel(original).toUiModel()
        assertEquals(bookLocatorJson, firestoreRestored.readiumLocatorJson)
        assertEquals(bookmarkLocatorJson, firestoreRestored.bookmarks.first().locatorJson)
        assertEquals(highlightLocatorJson, firestoreRestored.highlights.first().locatorJson)
        assertEquals("#81C784", firestoreRestored.highlights.first().highlightColorHex)
    }

    @Test
    fun readerBookState_legacyJsonWithoutReadiumFieldsDeserializesWithSafeDefaults() {
        val legacyJson = JSONObject().apply {
            put("bookId", "legacy_book_99")
            put("lastPageIndex", 9)
            put("totalPages", 90)
            put("personalProgressFraction", 0.1)
            put("preferredFormat", "PDF")
            put("fontSizeSp", 18)
            put("useSerifFont", true)
            put("readerPaperTheme", "NIGHT")
            put(
                "bookmarks",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", "bm_legacy")
                        put("pageIndex", 5)
                        put("chapterTitle", "Cap. 1")
                        put("locNumber", 75)
                        put("createdAtLabel", "Ayer")
                    }
                )
            )
            put(
                "highlights",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", "hl_legacy")
                        put("chapterTitle", "Cap. 1")
                        put("pageIndex", 6)
                        put("locNumber", 90)
                        put("quoteText", "Cita antigua sin locator")
                        put("personalNote", "Nota")
                        put("isSharedToClub", false)
                    }
                )
            )
        }

        val restored = LocalBookStorageManager.readerStateFromJson("legacy_book_99", legacyJson)

        assertEquals("legacy_book_99", restored.bookId)
        assertEquals(9, restored.lastPageIndex)
        assertEquals(90, restored.totalPages)
        assertEquals("PDF", restored.preferredFormat)
        assertEquals("NIGHT", restored.readerPaperTheme)
        assertNull(restored.readiumLocatorJson)
        assertEquals(1.0f, restored.fontScale, 0.001f)
        assertEquals("ORIGINAL", restored.fontFamilyKey)
        assertEquals(1.4f, restored.lineHeight, 0.001f)
        assertEquals(1.0f, restored.pageMargins, 0.001f)
        assertTrue(restored.publisherStyles)
        assertFalse(restored.scrollMode)
        assertEquals("JUSTIFY", restored.textAlign)

        assertEquals(1, restored.bookmarks.size)
        assertNull(restored.bookmarks.first().locatorJson)

        assertEquals(1, restored.highlights.size)
        assertNull(restored.highlights.first().locatorJson)
        assertEquals("#F6D55C", restored.highlights.first().highlightColorHex)
    }

    @Test
    fun readerBookState_manualProgressClearsPreviousLocatorAndPreservesUpdatedAtMs() {
        val previous = ReaderBookState(
            bookId = "book_manual_01",
            lastPageIndex = 9,
            totalPages = 200,
            personalProgressFraction = 0.05f,
            readiumLocatorJson = """{"href":"ch1.xhtml"}""",
            updatedAtMs = 1_000L
        )
        val manualUpdate = previous.copy(
            lastPageIndex = 99,
            personalProgressFraction = 0.50f,
            readiumLocatorJson = null,
            updatedAtMs = 5_000L
        )

        val json = LocalBookStorageManager.readerStateToJson(manualUpdate, existing = previous)
        val restored = LocalBookStorageManager.readerStateFromJson("book_manual_01", json)

        assertNull(restored.readiumLocatorJson)
        assertEquals(99, restored.lastPageIndex)
        assertEquals(0.50f, restored.personalProgressFraction, 0.001f)
        assertEquals(5_000L, restored.updatedAtMs)
    }
}
