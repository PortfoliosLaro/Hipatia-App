package com.uncamporojo.hipatia.domain.library

import com.uncamporojo.hipatia.ui.model.BookChapterContent
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.KindleReadingMetrics
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Motor de sanitización, normalización de metadatos de catálogo y cálculo de métricas de lectura digital.
 * Diseñado para tolerar campos vacíos, HTML malformado, enlaces rotos y prevenir Path Traversal.
 */
object LibrarySanitizer {

    private val SAFE_FILENAME_REGEX = Regex("[^a-zA-Z0-9._-]")
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val HEX_ENTITY_REGEX = Regex("&#[xX]([0-9a-fA-F]{1,6});")
    private val DEC_ENTITY_REGEX = Regex("&#([0-9]{1,7});")
    private val MULTI_WHITESPACE_REGEX = Regex("\\s+")
    private val NAMED_HTML_ENTITIES = mapOf(
        "&nbsp;" to " ",
        "&ensp;" to " ",
        "&emsp;" to " ",
        "&thinsp;" to " ",
        "&quot;" to "\"",
        "&apos;" to "'",
        "&lsquo;" to "‘",
        "&rsquo;" to "’",
        "&ldquo;" to "“",
        "&rdquo;" to "”",
        "&laquo;" to "«",
        "&raquo;" to "»",
        "&mdash;" to "—",
        "&ndash;" to "–",
        "&hellip;" to "…",
        "&iquest;" to "¿",
        "&iexcl;" to "¡",
        "&aacute;" to "á", "&Aacute;" to "Á",
        "&eacute;" to "é", "&Eacute;" to "É",
        "&iacute;" to "í", "&Iacute;" to "Í",
        "&oacute;" to "ó", "&Oacute;" to "Ó",
        "&uacute;" to "ú", "&Uacute;" to "Ú",
        "&uuml;" to "ü", "&Uuml;" to "Ü",
        "&ntilde;" to "ñ", "&Ntilde;" to "Ñ",
        "&ccedil;" to "ç", "&Ccedil;" to "Ç",
        "&lt;" to "<",
        "&gt;" to ">"
    )
    private val MD5_REGEX = Regex("^[a-fA-F0-9]{32}$")
    private val IPV4_LITERAL_REGEX = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
    private val SECOND_LEVEL_DOMAINS = setOf("co", "com", "org", "net", "edu", "gov", "ac")

    /**
     * Sanitiza un identificador o nombre de archivo para evitar ataques de Path Traversal (`../`)
     * al guardar o exportar EPUB/PDF en el almacenamiento del dispositivo.
     */
    fun sanitizeFileName(raw: String, fallback: String = "hipatia_book"): String {
        val cleaned = raw
            .replace("..", "_")
            .replace("/", "_")
            .replace("\\", "_")
            .replace(SAFE_FILENAME_REGEX, "_")
            .trim('_', '.')
            .take(80)
            .trim('_', '.')
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") {
            return fallback
        }
        return cleaned
    }

    /**
     * Limpia etiquetas HTML, scripts y entidades comunes provenientes de fichas de bibliotecas abiertas,
     * devolviendo un valor de respaldo seguro si el campo viene vacío o corrupto.
     */
    fun stripHtmlAndNormalize(raw: String?, fallback: String): String {
        if (raw.isNullOrBlank()) return fallback
        val withoutTags = HTML_TAG_REGEX.replace(raw, " ")
        var decoded = withoutTags.replace("&amp;", "&", ignoreCase = true)
        NAMED_HTML_ENTITIES.forEach { (entity, replacement) ->
            if (decoded.contains(entity, ignoreCase = true)) {
                decoded = decoded.replace(entity, replacement, ignoreCase = true)
            }
        }
        decoded = HEX_ENTITY_REGEX.replace(decoded) { match ->
            decodeCodePointEntity(match.groupValues[1].toIntOrNull(16))
        }
        decoded = DEC_ENTITY_REGEX.replace(decoded) { match ->
            decodeCodePointEntity(match.groupValues[1].toIntOrNull(10))
        }
        val normalized = MULTI_WHITESPACE_REGEX.replace(decoded.replace('\u00A0', ' '), " ").trim()
        return normalized.ifBlank { fallback }
    }

    private fun decodeCodePointEntity(codePoint: Int?): String {
        if (codePoint == null || codePoint <= 0 || codePoint > 0x10FFFF) return " "
        if (codePoint == 0x00A0 || Character.isISOControl(codePoint)) return " "
        return runCatching { String(Character.toChars(codePoint)) }.getOrDefault(" ")
    }

    /**
     * Valida y normaliza un hash MD5 de biblioteca digital.
     */
    fun normalizeMd5(raw: String?): String? {
        val candidate = raw?.trim()?.lowercase() ?: return null
        return if (MD5_REGEX.matches(candidate)) candidate else null
    }

    /**
     * Valida que un enlace sea estrictamente HTTPS público, sin credenciales embebidas,
     * sin caracteres de control ni hosts internos/privados (prevención de SSRF y esquemas inseguros).
     */
    fun isSafeHttpsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        if (trimmed.length <= 12) return false
        if (trimmed.any { it.isISOControl() || it.isWhitespace() } ||
            trimmed.contains('<') ||
            trimmed.contains('>')
        ) {
            return false
        }

        val httpUrl = trimmed.toHttpUrlOrNull() ?: return false
        if (!httpUrl.isHttps) return false
        if (httpUrl.username.isNotEmpty() || httpUrl.password.isNotEmpty()) return false

        val host = httpUrl.host.lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty() || !host.contains('.')) return false
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal")
        ) {
            return false
        }

        if (isPrivateOrReservedIpLiteral(host)) return false
        return true
    }

    /**
     * Extrae el dominio registrable aproximado (eTLD+1) de un host o URL.
     */
    fun extractRegistrableDomain(hostOrUrl: String?): String? {
        if (hostOrUrl.isNullOrBlank()) return null
        val trimmed = hostOrUrl.trim()
        val host = if (trimmed.contains("://")) {
            trimmed.toHttpUrlOrNull()?.host
        } else {
            trimmed.substringBefore('/').substringBefore(':')
        }?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
        if (host.isEmpty()) return null
        if (isIpLiteral(host)) return host

        val labels = host.split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2) return host
        val last = labels.last()
        val secondLast = labels[labels.size - 2]
        val takeLabels = if (last.length == 2 && secondLast in SECOND_LEVEL_DOMAINS && labels.size >= 3) 3 else 2
        return labels.takeLast(takeLabels).joinToString(".")
    }

    /**
     * Comprueba si dos URLs comparten el mismo host o dominio registrable (eTLD+1).
     */
    fun isSameRegistrableDomain(urlA: String?, urlB: String?): Boolean {
        val domA = extractRegistrableDomain(urlA) ?: return false
        val domB = extractRegistrableDomain(urlB) ?: return false
        return domA.equals(domB, ignoreCase = true)
    }

    private fun isIpLiteral(host: String): Boolean =
        IPV4_LITERAL_REGEX.matches(host) || host.contains(':')

    private fun isPrivateOrReservedIpLiteral(host: String): Boolean {
        if (!isIpLiteral(host)) return false
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return true
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0 || b0 == 10 || b0 == 127) return true
            if (b0 == 100 && (b1 and 0xC0) == 64) return true // CGNAT 100.64.0.0/10
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 172 && b1 in 16..31) return true
            if (b0 == 192 && b1 == 168) return true
            if (b0 >= 224) return true
        } else if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            if ((b0 and 0xFE) == 0xFC) return true // Unique Local fc00::/7
        }
        return false
    }

    private val PLACEHOLDER_AUTHORS = setOf(
        "ni idea",
        "unknown",
        "desconocido",
        "anonimo",
        "anónimo",
        "sin autor",
        "n/a",
        "na",
        "none",
        "null",
        "autor",
        "varios",
        "autor no especificado en origen",
        "klv biblioteca",
        "biblioteca",
        "internet archive",
        "google",
        "archive.org"
    )

    private val RAW_CATALOG_METADATA_REGEX = Regex(
        """(?::\|[a-z]|;\|[a-z]|\bsignatures:\s|folded leaf of plates|\bleaves,\s*\[\d+]|m[áa]s detalles\s+publicaci[óo]n|digitized by google)""",
        RegexOption.IGNORE_CASE
    )
    private val MOJIBAKE_SEQUENCE_REGEX = Regex(
        """(?:Ã[\u0080-\u00BF]|â€[™“”œ\u009d\u009c—–]|Â[¿¡\u00A0-\u00BF]|ï¿½|\uFFFD)""",
    )

    fun isPlaceholderAuthor(author: String?): Boolean {
        if (author.isNullOrBlank()) return true
        val cleaned = author.trim().lowercase()
        return cleaned.length < 2 ||
            PLACEHOLDER_AUTHORS.contains(cleaned) ||
            cleaned.startsWith("http://") ||
            cleaned.startsWith("https://")
    }

    /**
     * Detecta textos con caracteres corruptos, mojibake UTF-8/Latin-1, caracteres de reemplazo (`\uFFFD`)
     * o ruido OCR excesivo que hacen ilegible una sinopsis.
     */
    fun isCorruptOrIllegibleText(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val trimmed = text.trim()
        if (trimmed.contains('\uFFFD')) return true
        val mojibakeMatches = MOJIBAKE_SEQUENCE_REGEX.findAll(trimmed).count()
        if (mojibakeMatches >= 2 || (trimmed.length < 120 && mojibakeMatches >= 1)) return true

        var letters = 0
        var weirdChars = 0
        for (ch in trimmed) {
            when {
                ch.isLetter() -> letters++
                ch.isDigit() || ch.isWhitespace() -> Unit
                ch in ".,;:!?¿¡()[]{}\"'-—–/«»°%€$+&*" -> Unit
                else -> weirdChars++
            }
        }
        if (trimmed.length >= 20) {
            val letterRatio = letters.toDouble() / trimmed.length
            val weirdRatio = weirdChars.toDouble() / trimmed.length
            if (letterRatio < 0.45 || weirdRatio > 0.12) return true
        }
        return false
    }

    fun isPlaceholderSynopsis(synopsis: String?, title: String?): Boolean {
        if (synopsis.isNullOrBlank()) return true
        val cleanSyn = synopsis.trim()
        if (cleanSyn.length < 36) return true
        if (cleanSyn.startsWith("Sinopsis no disponible", ignoreCase = true)) return true
        if (cleanSyn.startsWith("Edición disponible en ", ignoreCase = true)) return true
        if (cleanSyn.startsWith("Edición indexada en ", ignoreCase = true)) return true
        if (cleanSyn.startsWith("Obra descargada en ", ignoreCase = true)) return true
        if (RAW_CATALOG_METADATA_REGEX.containsMatchIn(cleanSyn)) return true
        if (isCorruptOrIllegibleText(cleanSyn)) return true
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isNotEmpty() && cleanSyn.equals(cleanTitle, ignoreCase = true)) return true
        return false
    }

    /**
     * Normaliza un `BookUiModel` proveniente de una librería fantasma cuando faltan campos como sinopsis,
     * autor, género, páginas, portada o formatos.
     */
    fun normalizeShadowBook(
        id: String,
        rawTitle: String?,
        rawAuthor: String?,
        rawGenre: String?,
        rawSynopsis: String?,
        rawPages: Int?,
        rawFormats: List<String>?,
        md5Hash: String? = null,
        mirrorUrls: List<String> = emptyList(),
        languageLabel: String? = null,
        fileSizeLabel: String? = null,
        sourceLabel: String = "Archivo Federado",
        coverUrl: String? = null,
        chapters: List<BookChapterContent> = emptyList()
    ): BookUiModel {
        val safeTitle = stripHtmlAndNormalize(rawTitle, "Obra sin título catalogado")
        val cleanedAuthor = stripHtmlAndNormalize(rawAuthor, "")
        val hasRealAuthor = !isPlaceholderAuthor(cleanedAuthor)
        val safeAuthor = if (hasRealAuthor) cleanedAuthor else "Autor no especificado en origen"
        val safeGenre = stripHtmlAndNormalize(rawGenre, "Literatura General")

        val cleanedSynopsis = stripHtmlAndNormalize(rawSynopsis, "")
        val hasRealSynopsis = !isPlaceholderSynopsis(cleanedSynopsis, safeTitle)
        val safeSynopsis = if (hasRealSynopsis) {
            cleanedSynopsis
        } else {
            "Sinopsis no disponible en la ficha original. Puedes descargar la edición digital o abrirla directamente en el lector integrado."
        }

        val safePages = when {
            rawPages != null && rawPages > 0 -> rawPages
            chapters.isNotEmpty() -> (chapters.sumOf { ch -> ch.paragraphs.size } * 3).coerceAtLeast(0)
            else -> 0
        }
        val safeFormats = rawFormats
            ?.map { it.trim().uppercase() }
            ?.filter { it == "EPUB" || it == "PDF" }
            ?.distinct()
            ?.ifEmpty { listOf("EPUB", "PDF") }
            ?: listOf("EPUB", "PDF")

        val safeMirrors = mirrorUrls
            .map { it.trim() }
            .filter { isSafeHttpsUrl(it) || it.startsWith("zlibrary://book/", ignoreCase = true) }
            .distinct()
        val safeMd5 = normalizeMd5(md5Hash) ?: ""
        val safeCoverUrl = coverUrl?.trim()?.takeIf { isSafeHttpsUrl(it) }

        return BookUiModel(
            id = sanitizeFileName(id.ifBlank { safeMd5.ifBlank { safeTitle } }),
            title = safeTitle,
            author = safeAuthor,
            genre = safeGenre,
            synopsis = safeSynopsis,
            pages = safePages,
            availableFormats = safeFormats,
            sourceLabel = sourceLabel,
            md5Hash = safeMd5,
            mirrorUrls = safeMirrors,
            languageLabel = stripHtmlAndNormalize(languageLabel, "Sin especificar"),
            fileSizeLabel = stripHtmlAndNormalize(fileSizeLabel, "1.2 MB"),
            hasCompleteMetadata = hasRealAuthor && hasRealSynopsis && safePages > 0,
            coverUrl = safeCoverUrl,
            chapters = chapters
        )
    }

    /**
     * Calcula las métricas del lector digital (`Página X de Y`, `Loc N de M`, `% leído`, `% restante`,
     * `progressFraction` y minutos estimados restantes con recuento real de palabras restantes o velocidad WPM adaptativa).
     *
     * @param currentPageIndex Índice 0-based de la página actual.
     * @param totalPages Total de páginas del volumen.
     * @param wordsPerPageEstimate Estimación de palabras por página cuando no se dispone de `exactRemainingWords`.
     * @param exactRemainingWords Suma exacta de palabras restantes en las páginas posteriores a la actual (EPUB).
     * @param readingSpeedWpm Velocidad media de lectura en palabras por minuto (por defecto 215 WPM para lectura literaria).
     */
    fun calculateKindleMetrics(
        currentPageIndex: Int,
        totalPages: Int,
        wordsPerPageEstimate: Int = 210,
        exactRemainingWords: Int? = null,
        readingSpeedWpm: Int = 215
    ): KindleReadingMetrics {
        val safeTotalPages = totalPages.coerceAtLeast(1)
        val safeCurrentIndex = currentPageIndex.coerceIn(0, safeTotalPages - 1)
        val currentPageNumber = safeCurrentIndex + 1

        // 1 página equivale aproximadamente a 18 localizaciones (Loc)
        val locMultiplier = 18
        val totalLoc = (safeTotalPages * locMultiplier).coerceAtLeast(1)
        val currentLoc = ((safeCurrentIndex * locMultiplier) + 1).coerceIn(1, totalLoc)

        val fraction = if (safeTotalPages <= 1) {
            1f
        } else {
            (currentPageNumber.toFloat() / safeTotalPages.toFloat()).coerceIn(0f, 1f)
        }
        val completedPercent = (fraction * 100f).roundToInt().coerceIn(0, 100)
        val remainingPercent = (100 - completedPercent).coerceIn(0, 100)

        val remainingPages = (safeTotalPages - currentPageNumber).coerceAtLeast(0)
        val safeWpm = readingSpeedWpm.coerceIn(110, 420).toDouble()
        val remainingWords = when {
            remainingPages <= 0 -> 0
            exactRemainingWords != null && exactRemainingWords > 0 -> exactRemainingWords
            else -> remainingPages * wordsPerPageEstimate.coerceIn(35, 380)
        }
        val estimatedMinutes = if (remainingPages <= 0 || remainingWords <= 0) {
            0
        } else {
            ceil(remainingWords / safeWpm).toInt().coerceAtLeast(1)
        }

        return KindleReadingMetrics(
            currentPage = currentPageNumber,
            totalPages = safeTotalPages,
            currentLoc = currentLoc,
            totalLoc = totalLoc,
            completedPercent = completedPercent,
            remainingPercent = remainingPercent,
            progressFraction = fraction,
            estimatedRemainingMinutes = estimatedMinutes
        )
    }
}
