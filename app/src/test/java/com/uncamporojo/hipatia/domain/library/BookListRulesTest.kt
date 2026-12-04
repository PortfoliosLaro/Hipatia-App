package com.uncamporojo.hipatia.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookListRulesTest {

    @Test
    fun constants_matchExpectedValues() {
        assertEquals("list_future_reads", BookListRules.DEFAULT_FUTURE_READS_ID)
        assertEquals(1000, BookListRules.MAX_REVIEW_NOTE_LENGTH)
        assertEquals(60, BookListRules.MAX_LIST_NAME_LENGTH)
        assertEquals(200, BookListRules.MAX_LIST_ITEMS)
    }

    @Test
    fun normalizeReviewNote_trimsWhitespaceAndLimitsTo1000Chars() {
        assertEquals("", BookListRules.normalizeReviewNote("   \n\t  "))
        assertEquals("Gran lectura", BookListRules.normalizeReviewNote("  Gran lectura  "))

        val longNote = "  " + "a".repeat(1200) + "  "
        val normalized = BookListRules.normalizeReviewNote(longNote)
        assertEquals(1000, normalized.length)
        assertEquals("a".repeat(1000), normalized)
    }

    @Test
    fun normalizeListName_returnsNullWhenBlankAfterTrimAndLimitsTo60Chars() {
        assertNull(BookListRules.normalizeListName(""))
        assertNull(BookListRules.normalizeListName("   \t\n  "))
        assertEquals("Ciencia ficción", BookListRules.normalizeListName("  Ciencia ficción  "))

        val longName = "  " + "b".repeat(80) + "  "
        val normalized = BookListRules.normalizeListName(longName)
        assertEquals("b".repeat(60), normalized)
    }

    @Test
    fun canDeleteList_protectsDefaultFutureReadsList() {
        assertFalse(BookListRules.canDeleteList(isDefaultFutureReads = true))
        assertTrue(BookListRules.canDeleteList(isDefaultFutureReads = false))
    }
}
