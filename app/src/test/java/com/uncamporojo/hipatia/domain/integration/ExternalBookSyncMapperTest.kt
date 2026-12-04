package com.uncamporojo.hipatia.domain.integration

import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.ui.model.BookListItemUiModel
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserBookRatingUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalBookSyncMapperTest {

    @Test
    fun parseAndPreview_csvMistbookFormat_detectsNewAndDuplicates() {
        val csv = """
            Title,Author,ISBN,Status,My Rating,My Review,Bookshelves
            "Dune","Frank Herbert",9780441172719,read,4.5,"Obra maestra de ciencia ficción",scifi
            "El nombre del viento","Patrick Rothfuss",,to-read,0,,pendientes
            "1984","George Orwell",,read,5,"Imprescindible",clasicos
        """.trimIndent()

        val existingRatings = listOf(
            UserBookRatingUiModel(
                ratingKey = BookRatingKey.from("", "1984", "George Orwell"),
                bookId = "1984",
                title = "1984",
                author = "George Orwell",
                rating = 5f
            )
        )

        val preview = ExternalBookSyncMapper.parseAndPreview(
            rawContent = csv,
            existingRatings = existingRatings,
            existingLists = emptyList(),
            existingReadBooks = emptyList()
        )

        assertEquals("CSV", preview.detectedFormat)
        assertEquals(3, preview.totalParsed)
        assertEquals(2, preview.newEntries.size)
        assertEquals(1, preview.duplicateEntries.size)
        assertEquals("Dune", preview.newEntries[0].title)
        assertEquals(4.5f, preview.newEntries[0].rating)
        assertEquals(ExternalReadingStatus.READ, preview.newEntries[0].status)
        assertEquals(ExternalReadingStatus.TO_READ, preview.newEntries[1].status)
        assertEquals(null, preview.newEntries[1].rating)
    }

    @Test
    fun exportAndReimportJson_roundTripsBooksAndRatings() {
        val ratings = listOf(
            UserBookRatingUiModel(
                ratingKey = BookRatingKey.from("", "Solaris", "Stanislaw Lem"),
                bookId = "solaris",
                title = "Solaris",
                author = "Stanislaw Lem",
                rating = 4.5f,
                reviewNote = "Inquietante y filosófico"
            )
        )
        val lists = listOf(
            UserBookListUiModel(
                id = "list_future_reads",
                name = "Futuras lecturas",
                visibility = BookListVisibility.PRIVATE,
                isDefaultFutureReads = true,
                items = listOf(
                    BookListItemUiModel(
                        ratingKey = BookRatingKey.from("", "Fundación", "Isaac Asimov"),
                        bookId = "fundacion",
                        title = "Fundación",
                        author = "Isaac Asimov"
                    )
                )
            )
        )

        val json = ExternalBookSyncMapper.exportToJson(ratings, lists, emptyList())
        val preview = ExternalBookSyncMapper.parseAndPreview(
            rawContent = json,
            existingRatings = emptyList(),
            existingLists = emptyList(),
            existingReadBooks = emptyList()
        )

        assertEquals("JSON", preview.detectedFormat)
        assertEquals(2, preview.newEntries.size)
        assertTrue(preview.newEntries.any { it.title == "Solaris" && it.rating == 4.5f })
        assertTrue(preview.newEntries.any { it.title == "Fundación" && it.status == ExternalReadingStatus.TO_READ })
    }
}
