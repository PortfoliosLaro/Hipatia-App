package com.uncamporojo.hipatia.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookRatingKeyTest {

    @Test
    fun from_usesLowercaseMd5PrefixWhenMd5IsValid32Hex() {
        val key = BookRatingKey.from(
            md5Hash = "  A1B2C3D4E5F60718293A4B5C6D7E8F90 ",
            title = "El nombre de la rosa",
            author = "Umberto Eco"
        )

        assertEquals("md5_a1b2c3d4e5f60718293a4b5c6d7e8f90", key)
    }

    @Test
    fun from_fallsBackToDeterministicBkHashWhenMd5IsMissingOrInvalid() {
        val expectedPattern = Regex("^bk_[0-9a-f]{20}$")

        val keyBase = BookRatingKey.from(
            md5Hash = "",
            title = "El nombre de la rosa",
            author = "Umberto Eco"
        )
        val keyExtraWhitespaceAndCase = BookRatingKey.from(
            md5Hash = "not-a-valid-md5",
            title = "  EL   NOMBRE   DE LA   ROSA  ",
            author = "  umberto   eco "
        )

        assertTrue("Clave esperada con formato bk_<20 hex>, fue: $keyBase", expectedPattern.matches(keyBase))
        assertEquals(keyBase, keyExtraWhitespaceAndCase)
    }

    @Test
    fun from_producesDistinctKeysForDifferentBooksWithoutMd5() {
        val first = BookRatingKey.from("", "Dune", "Frank Herbert")
        val second = BookRatingKey.from("", "Dune Messiah", "Frank Herbert")
        val third = BookRatingKey.from("", "Dune", "Otro Autor")

        assertNotEquals(first, second)
        assertNotEquals(first, third)
    }
}
