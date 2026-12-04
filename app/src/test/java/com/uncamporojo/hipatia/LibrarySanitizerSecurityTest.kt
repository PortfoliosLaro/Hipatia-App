package com.uncamporojo.hipatia.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySanitizerSecurityTest {

    @Test
    fun isSafeHttpsUrl_blocksPrivateIpsCredentialsControlCharsAndInsecureSchemes() {
        val blocked = listOf(
            null,
            "",
            "https://a.es",
            "http://annas-archive.se/md5/1234",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "https://127.0.0.1/book.epub",
            "https://10.0.0.1/book.epub",
            "https://172.16.0.5/book.epub",
            "https://192.168.1.10/book.epub",
            "https://169.254.169.254/latest/meta-data",
            "https://100.64.0.1/internal",
            "https://[::1]/book.epub",
            "https://[fc00::1]/book.epub",
            "https://localhost/book.epub",
            "https://service.local/book.epub",
            "https://metadata.internal/book.epub",
            "https://user:pass@annas-archive.se/md5/1234",
            "https://annas-archive.se/book\r\nInjected: true",
            "https://annas-archive.se/book\u0000.epub",
            "https://annas-archive.se/book with spaces.epub",
            "https://annas-archive.se/<script>"
        )
        blocked.forEach { candidate ->
            assertFalse("Debe bloquear URL insegura: $candidate", LibrarySanitizer.isSafeHttpsUrl(candidate))
        }

        assertTrue(LibrarySanitizer.isSafeHttpsUrl("https://annas-archive.se/md5/8f9c2e1b4a7d6e5f3c2b1a0987654321"))
        assertTrue(LibrarySanitizer.isSafeHttpsUrl("https://z-lib.gl/s/dune"))
    }

    @Test
    fun sanitizeFileName_rejectsDotSegmentsAndBoundsLength() {
        assertEquals("hipatia_book", LibrarySanitizer.sanitizeFileName("."))
        assertEquals("hipatia_book", LibrarySanitizer.sanitizeFileName(".."))
        assertEquals("hipatia_book", LibrarySanitizer.sanitizeFileName("..."))
        assertEquals("hipatia_book", LibrarySanitizer.sanitizeFileName("   "))
        assertEquals("hidden", LibrarySanitizer.sanitizeFileName(".hidden."))
        assertEquals("etc_passwd", LibrarySanitizer.sanitizeFileName("../../etc/passwd"))

        val oversized = "${"a".repeat(79)}.ext"
        val sanitized = LibrarySanitizer.sanitizeFileName(oversized)
        assertTrue(sanitized.length <= 80)
        assertFalse(sanitized.endsWith("."))
        assertFalse(sanitized.endsWith("_"))
    }

    @Test
    fun registrableDomainAndMd5Helpers_behaveConsistently() {
        assertEquals("z-lib.gl", LibrarySanitizer.extractRegistrableDomain("https://es.z-lib.gl/book/1"))
        assertEquals("example.co.uk", LibrarySanitizer.extractRegistrableDomain("https://cdn.example.co.uk/file.epub"))
        assertTrue(
            LibrarySanitizer.isSameRegistrableDomain(
                "https://z-lib.gl/s/dune",
                "https://es.z-lib.gl/book/123"
            )
        )
        assertFalse(
            LibrarySanitizer.isSameRegistrableDomain(
                "https://z-lib.gl/s/dune",
                "https://evil-mirror.example/file.epub"
            )
        )

        assertEquals(
            "8f9c2e1b4a7d6e5f3c2b1a0987654321",
            LibrarySanitizer.normalizeMd5("  8F9C2E1B4A7D6E5F3C2B1A0987654321 ")
        )
        assertNull(LibrarySanitizer.normalizeMd5("not-an-md5"))
    }
}
