package com.uncamporojo.hipatia.domain.library

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * Genera claves deterministas y seguras para identificar libros en valoraciones y propuestas.
 */
object BookRatingKey {

    private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Devuelve `md5_<hex32>` si [md5Hash] es un MD5 válido; en caso contrario deriva `bk_<sha256_20hex>`
     * a partir de [title] y [author] normalizados.
     */
    fun from(md5Hash: String, title: String, author: String): String {
        val normalizedMd5 = LibrarySanitizer.normalizeMd5(md5Hash)
        if (normalizedMd5 != null) {
            return "md5_$normalizedMd5"
        }
        val payload = "${normalizeComponent(title)}|${normalizeComponent(author)}"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(StandardCharsets.UTF_8))
        val hexPrefix = digest.joinToString(separator = "") { byte ->
            "%02x".format(Locale.ROOT, byte.toInt() and 0xFF)
        }.take(20)
        return "bk_$hexPrefix"
    }

    private fun normalizeComponent(raw: String): String =
        MULTI_WHITESPACE_REGEX.replace(raw.trim(), " ").lowercase(Locale.ROOT)
}
