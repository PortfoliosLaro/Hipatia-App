package com.uncamporojo.hipatia.data.local

import com.uncamporojo.hipatia.data.local.EpubBookParser.writeValidEpubStream
import com.uncamporojo.hipatia.ui.model.BookChapterContent
import com.uncamporojo.hipatia.ui.model.BookUiModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalStorageValidationTest {

    @Test
    fun isValidEpubOrPdfHeader_enforcesFourByteZipAndFiveBytePdfSignatures() {
        val validZipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        val weakTwoBytePk = byteArrayOf(0x50, 0x4B, 0x00, 0x00)
        val validPdfHeader = "%PDF-".toByteArray(StandardCharsets.US_ASCII)
        val incompletePdfHeader = "%PDF".toByteArray(StandardCharsets.US_ASCII)
        val htmlPayload = "<html><body>Error</body></html>".toByteArray(StandardCharsets.UTF_8)

        assertTrue(LocalBookStorageManager.isValidEpubOrPdfHeader(validZipHeader, validZipHeader.size))
        assertFalse(LocalBookStorageManager.isValidEpubOrPdfHeader(weakTwoBytePk, weakTwoBytePk.size))
        assertTrue(LocalBookStorageManager.isValidEpubOrPdfHeader(validPdfHeader, validPdfHeader.size))
        assertFalse(LocalBookStorageManager.isValidEpubOrPdfHeader(incompletePdfHeader, incompletePdfHeader.size))
        assertFalse(LocalBookStorageManager.isValidEpubOrPdfHeader(htmlPayload, htmlPayload.size))
        assertFalse(LocalBookStorageManager.isValidEpubOrPdfHeader(byteArrayOf(0x50, 0x4B, 0x03), 3))
    }

    @Test
    fun isValidEpubArchive_requiresContainerOrOpfInsideZip() {
        val validEpub = Files.createTempFile("hipatia_valid_", ".epub").toFile()
        val nonEpubZip = Files.createTempFile("hipatia_plain_", ".zip").toFile()
        val fakeTextFile = Files.createTempFile("hipatia_fake_", ".epub").toFile()
        try {
            val book = BookUiModel(
                id = "test_book",
                title = "Prueba",
                author = "Autor",
                genre = "Novela",
                synopsis = "Sinopsis de prueba suficientemente larga para validación.",
                pages = 10,
                chapters = listOf(BookChapterContent("c1", "Cap 1", listOf("Contenido de prueba.")))
            )
            FileOutputStream(validEpub).use { out -> writeValidEpubStream(book, out) }
            assertTrue(LocalBookStorageManager.isValidEpubArchive(validEpub))

            ZipOutputStream(FileOutputStream(nonEpubZip)).use { zip ->
                zip.putNextEntry(ZipEntry("readme.txt"))
                zip.write("A".repeat(256).toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            assertFalse(LocalBookStorageManager.isValidEpubArchive(nonEpubZip))

            fakeTextFile.writeText("<html>not a zip archive at all</html>".repeat(10))
            assertFalse(LocalBookStorageManager.isValidEpubArchive(fakeTextFile))
        } finally {
            validEpub.delete()
            nonEpubZip.delete()
            fakeTextFile.delete()
        }
    }

    @Test
    fun verifyFileMd5_checksRealDigestAndAllowsMissingOrPlaceholderMd5() {
        val tempFile = Files.createTempFile("hipatia_md5_", ".bin").toFile()
        try {
            val content = "Contenido determinista para verificar MD5 en Hipatia".toByteArray(StandardCharsets.UTF_8)
            tempFile.writeBytes(content)

            val realMd5 = MessageDigest.getInstance("MD5")
                .digest(content)
                .joinToString("") { "%02x".format(it) }

            assertTrue(LocalBookStorageManager.verifyFileMd5(tempFile, realMd5.uppercase()))
            assertFalse(LocalBookStorageManager.verifyFileMd5(tempFile, "0123456789abcdef0123456789abcdef"))
            assertTrue(LocalBookStorageManager.verifyFileMd5(tempFile, "11112222333344445555666677770000"))
            assertTrue(LocalBookStorageManager.verifyFileMd5(tempFile, "1111222233334444555566667777aaaa"))
            assertTrue(LocalBookStorageManager.verifyFileMd5(tempFile, null))
            assertFalse(LocalBookStorageManager.verifyFileMd5(File(tempFile.parentFile, "missing_12345.bin"), realMd5))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun detectZLibraryRefusalMessage_identifiesIpLimitAndSignInPrompts() {
        val ipLimitMsg = LocalBookStorageManager.detectZLibraryRefusalMessage(
            "<div class='alert'>Too many downloads from your IP address today.</div>"
        )
        assertNotNull(ipLimitMsg)
        assertTrue(ipLimitMsg!!.contains("límite diario"))

        val signInMsg = LocalBookStorageManager.detectZLibraryRefusalMessage(
            "<p>Please sign in to your account to download this book.</p>"
        )
        assertNotNull(signInMsg)
        assertTrue(signInMsg!!.contains("iniciar sesión"))

        assertNull(LocalBookStorageManager.detectZLibraryRefusalMessage("<html><body>Normal page</body></html>"))
    }
}
