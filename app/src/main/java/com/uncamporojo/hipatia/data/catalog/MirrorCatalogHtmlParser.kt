package com.uncamporojo.hipatia.data.catalog

import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookUiModel
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Excepción controlada lanzada cuando un proveedor web (Anna's Archive, WeLib o Z-Library web)
 * responde con un reto anti-bot (HTTP 403/429/503 o Cloudflare/DDoS-Guard/DiamWall).
 *
 * La interfaz debe abrir un diálogo visible para que el usuario resuelva manualmente la verificación
 * y capture el HTML resultante en [ChallengeHtmlCache] o el fichero descargado.
 */
class WebVerificationRequiredException(
    val targetUrl: String,
    val providerName: String,
    val fallbackUrls: List<String> = emptyList(),
    override val message: String = "Se requiere verificación manual en el navegador para $providerName."
) : Exception(message)

/**
 * Caché en memoria con TTL de 10 minutos para páginas HTML capturadas por el WebView visible
 * tras completar un reto anti-bot (Cloudflare, DDoS-Guard o DiamWall).
 */
object ChallengeHtmlCache {

    private const val TTL_MS = 10L * 60L * 1000L

    private data class CacheEntry(
        val html: String,
        val capturedAtMs: Long
    )

    private val entries = ConcurrentHashMap<String, CacheEntry>()

    private fun normalizeCacheKey(url: String): String {
        return url.trim()
            .replace("+", "%20")
            .trimEnd('?')
    }

    /**
     * Almacena el HTML capturado asociado a una URL de solicitud exacta y su forma normalizada.
     */
    fun store(url: String, html: String, nowMs: Long = System.currentTimeMillis()) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() || html.isBlank()) return
        val entry = CacheEntry(html = html, capturedAtMs = nowMs)
        entries[cleanUrl] = entry
        val normalized = normalizeCacheKey(cleanUrl)
        if (normalized.isNotEmpty() && normalized != cleanUrl) {
            entries[normalized] = entry
        }
    }

    /**
     * Devuelve el HTML almacenado para [url] si sigue vigente dentro del TTL de 10 minutos.
     */
    fun get(url: String, nowMs: Long = System.currentTimeMillis()): String? {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return null
        evictExpired(nowMs)
        return entries[cleanUrl]?.html ?: entries[normalizeCacheKey(cleanUrl)]?.html
    }

    /**
     * Limpia todas las entradas almacenadas en la caché de verificación.
     */
    fun clear() {
        entries.clear()
    }

    private fun evictExpired(nowMs: Long) {
        entries.entries.removeIf { (_, entry) -> nowMs - entry.capturedAtMs > TTL_MS }
    }
}

/**
 * Parsers HTML defensivos basados en Jsoup para los catálogos web soportados por Hipatia:
 * LibGen (`#tablelibgen` y `table.c` + `ads.php`), Z-Library (`<z-bookcard>` y `/book/...`),
 * Anna's Archive (`div.flex.pt-3.pb-3.border-b` / `/md5/...`) y WeLib (`.book-card` / `/slow_download/...`).
 */
object MirrorCatalogHtmlParser {

    private val MD5_REGEX = Regex("""(?:/md5/|/slow_download/|/fast_download/|/auto_download/|md5=)([a-fA-F0-9]{32})""", RegexOption.IGNORE_CASE)
    private val GET_PHP_KEY_REGEX = Regex(
        """(?:https?://[a-z0-9.-]+/)?get\.php\?md5=([a-fA-F0-9]{32})&(?:amp;)?key=([a-zA-Z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val ZLIB_BOOK_ID_REGEX = Regex("""/book/([0-9a-zA-Z]+)""")
    private val LIBGEN_ID_REGEX = Regex("""\bid=(\d+)""")
    private val FILE_SIZE_REGEX = Regex("""(\d+(?:[.,]\d+)?\s*(?:GB|MB|KB|kB|B))""", RegexOption.IGNORE_CASE)
    private val TITLE_TAG_REGEX = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val DIRECT_BOOK_EXT_REGEX = Regex("""\.(epub|pdf|mobi|azw3?|fb2|djvu|cbr|cbz|zip)(\?|$)""", RegexOption.IGNORE_CASE)
    private val UNSUPPORTED_EXT_REGEX = Regex("""^(azw3?|mobi|djvu|cbr|cbz|fb2|txt|doc|docx|rtf|rar|7z)$""", RegexOption.IGNORE_CASE)
    private val EMOJI_NOISE_REGEX = Regex("""[\uD83C-\uDBFF\uDC00-\uDFFF]+|[\u2600-\u27BF]|🔍""")
    private val YEAR_REGEX = Regex("""\b(1[5-9]\d{2}|20[0-3]\d)\b""")

    private val EXTERNAL_MIRROR_DOMAINS = listOf(
        "library.lol",
        "libgen.",
        "ipfs.io",
        "dweb.link",
        "cloudflare-ipfs.com",
        "archive.org"
    )

    // =====================================================================
    // LIBGEN
    // =====================================================================

    /**
     * Parsea resultados de búsqueda de Library Genesis (`#tablelibgen tr` con respaldo `table.c tbody tr`).
     * Soporta tablas con columna de portada (`covers=on`, >=10 celdas) y sin portada (9 celdas).
     */
    fun parseLibgenResults(
        html: String,
        baseUrl: String,
        allRepositoryMirrors: List<String> = emptyList()
    ): List<BookUiModel> {
        if (html.isBlank()) return emptyList()
        if (html.contains("max_user_connections", ignoreCase = true)) return emptyList()

        val normalizedBase = normalizeBaseUrl(baseUrl, "https://libgen.li")
        val document = Jsoup.parse(html, normalizedBase)
        val seenKeys = LinkedHashSet<String>()

        val liRows = document.select("#tablelibgen tr")
            .filter { row -> row.select("> td").size >= 9 }
        if (liRows.isNotEmpty()) {
            return liRows.mapNotNull { row ->
                runCatching {
                    parseLibgenLiRow(row, normalizedBase, allRepositoryMirrors, seenKeys)
                }.getOrNull()
            }
        }

        val legacyRows = document.select("table.c tbody tr, table.c tr")
            .filter { row -> row.select("> td").size >= 5 }
        return legacyRows.mapNotNull { row ->
            runCatching {
                parseLibgenLegacyRow(row, normalizedBase, allRepositoryMirrors, seenKeys)
            }.getOrNull()
        }
    }

    private fun parseLibgenLiRow(
        row: Element,
        normalizedBase: String,
        allRepositoryMirrors: List<String>,
        seenKeys: MutableSet<String>
    ): BookUiModel? {
        val cells = row.select("> td")
        if (cells.size < 9) return null

        val hasCoverColumn = cells.size >= 10 || cells[0].selectFirst("img") != null
        val offset = if (hasCoverColumn) 1 else 0
        if (cells.size < 9 + offset) return null

        val titleCell = cells[offset]
        val authorRaw = LibrarySanitizer.stripHtmlAndNormalize(cells[offset + 1].text(), "")
        val publisherRaw = LibrarySanitizer.stripHtmlAndNormalize(cells[offset + 2].text(), "")
        val yearRaw = LibrarySanitizer.stripHtmlAndNormalize(cells[offset + 3].text(), "")
        val langRaw = cells[offset + 4].text().trim()
        val pagesRaw = cells[offset + 5].text().trim().toIntOrNull()?.takeIf { it in 1..10_000 }
        val sizeRaw = FILE_SIZE_REGEX.find(cells[offset + 6].text())?.value ?: ""
        val extRaw = cells[offset + 7].text().trim().lowercase(Locale.ROOT)
        val mirrorCell = cells[offset + 8]

        val format = resolveSupportedFormat(extRaw) ?: return null

        val titleAnchor = titleCell.select("a[href*='series.php'], a[href*='edition.php'], a[href*='index.php?']")
            .map { LibrarySanitizer.stripHtmlAndNormalize(it.ownText().ifBlank { it.text() }, "") }
            .firstOrNull { text ->
                text.isNotBlank() && !text.all { it.isDigit() || it == ';' || it == ' ' || it == '-' || it == 'X' }
            }
            ?: LibrarySanitizer.stripHtmlAndNormalize(titleCell.selectFirst("a")?.text(), "")
            .ifBlank { LibrarySanitizer.stripHtmlAndNormalize(titleCell.text(), "") }
        if (titleAnchor.isBlank()) return null

        val md5FromMirrors = mirrorCell.select("a[href*='md5=']")
            .mapNotNull { extractMd5(it.attr("href")) }
            .firstOrNull()
        val md5 = md5FromMirrors ?: extractMd5(mirrorCell.html())
        val fallbackId = titleCell.select("a[href*='id=']")
            .mapNotNull { LIBGEN_ID_REGEX.find(it.attr("href"))?.groupValues?.getOrNull(1) }
            .firstOrNull()

        val dedupeKey = md5 ?: fallbackId ?: "${titleAnchor.lowercase()}|$format"
        if (!seenKeys.add(dedupeKey)) return null

        val coverUrl = if (hasCoverColumn) {
            cells[0].selectFirst("img[src], img[data-src]")?.let { img ->
                val rawSrc = img.attr("src").ifBlank { img.attr("data-src") }.trim()
                resolveAbsoluteUrl(rawSrc, normalizedBase)
            }
        } else {
            null
        }

        val fallbackHref = titleCell.selectFirst("a")?.attr("href").orEmpty()
        val primaryAdsUrl = if (md5 != null) {
            "$normalizedBase/ads.php?md5=$md5"
        } else {
            resolveAbsoluteUrl(fallbackHref, normalizedBase) ?: normalizedBase
        }

        val mirrors = buildList {
            add(primaryAdsUrl)
            if (md5 != null) {
                allRepositoryMirrors.forEach { repo ->
                    val clean = repo.trim().trimEnd('/')
                    if (LibrarySanitizer.isSafeHttpsUrl(clean)) {
                        add("$clean/ads.php?md5=$md5")
                    }
                }
            }
        }.distinct()

        val languageLabel = normalizeLanguageLabel(langRaw)
        val details = listOfNotNull(
            publisherRaw.takeIf { it.isNotBlank() },
            yearRaw.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        val synopsis = if (details.isNotBlank()) {
            "Edición digital ($format${if (sizeRaw.isNotBlank()) " · $sizeRaw" else ""}) · $details."
        } else {
            null
        }

        return LibrarySanitizer.normalizeShadowBook(
            id = "lg_${md5 ?: fallbackId ?: titleAnchor.hashCode().toString()}",
            rawTitle = titleAnchor,
            rawAuthor = authorRaw.takeIf { it.isNotBlank() },
            rawGenre = null,
            rawSynopsis = synopsis,
            rawPages = pagesRaw,
            rawFormats = listOf(format),
            md5Hash = md5,
            mirrorUrls = mirrors,
            languageLabel = languageLabel,
            fileSizeLabel = sizeRaw.ifBlank { "1.4 MB" },
            sourceLabel = "LibGen",
            coverUrl = coverUrl
        )
    }

    private fun parseLibgenLegacyRow(
        row: Element,
        normalizedBase: String,
        allRepositoryMirrors: List<String>,
        seenKeys: MutableSet<String>
    ): BookUiModel? {
        val cells = row.select("> td")
        if (cells.size < 5) return null

        val titleCell = cells[2]
        val titleLink = titleCell.selectFirst("a") ?: return null
        val href = titleLink.attr("href").trim()
        val title = LibrarySanitizer.stripHtmlAndNormalize(titleLink.text().ifBlank { titleCell.text() }, "")
        if (title.isBlank() || href.isBlank()) return null

        val extRaw = if (cells.size > 8) cells[8].text().trim().lowercase(Locale.ROOT) else ""
        val format = if (extRaw.isBlank()) "EPUB" else (resolveSupportedFormat(extRaw) ?: return null)

        val authorRaw = LibrarySanitizer.stripHtmlAndNormalize(cells[1].text(), "")
        val publisherRaw = if (cells.size > 3) LibrarySanitizer.stripHtmlAndNormalize(cells[3].text(), "") else ""
        val yearRaw = if (cells.size > 4) LibrarySanitizer.stripHtmlAndNormalize(cells[4].text(), "") else ""
        val pagesRaw = if (cells.size > 5) cells[5].text().trim().toIntOrNull()?.takeIf { it in 1..10_000 } else null
        val langRaw = if (cells.size > 6) cells[6].text().trim() else ""
        val sizeRaw = if (cells.size > 7) FILE_SIZE_REGEX.find(cells[7].text())?.value.orEmpty() else ""

        val mirrorHrefs = cells.drop(9).flatMap { cell ->
            cell.select("a[href]").map { it.attr("href").trim() }
        }
        val md5 = extractMd5(href) ?: mirrorHrefs.firstNotNullOfOrNull { extractMd5(it) }
        val dedupeKey = md5 ?: href
        if (!seenKeys.add(dedupeKey)) return null

        val mirrors = buildList {
            if (md5 != null) {
                add("$normalizedBase/ads.php?md5=$md5")
                allRepositoryMirrors.forEach { repo ->
                    val clean = repo.trim().trimEnd('/')
                    if (LibrarySanitizer.isSafeHttpsUrl(clean)) add("$clean/ads.php?md5=$md5")
                }
            }
            mirrorHrefs.forEach { raw ->
                resolveAbsoluteUrl(raw, normalizedBase)?.let { add(it) }
            }
            resolveAbsoluteUrl(href, normalizedBase)?.let { add(it) }
        }.distinct()

        val languageLabel = normalizeLanguageLabel(langRaw)
        val details = listOfNotNull(
            publisherRaw.takeIf { it.isNotBlank() },
            yearRaw.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        val synopsis = if (details.isNotBlank()) {
            "Edición digital ($format${if (sizeRaw.isNotBlank()) " · $sizeRaw" else ""}) · $details."
        } else {
            null
        }

        return LibrarySanitizer.normalizeShadowBook(
            id = "lg_${md5 ?: title.hashCode().toString()}",
            rawTitle = title,
            rawAuthor = authorRaw.takeIf { it.isNotBlank() },
            rawGenre = null,
            rawSynopsis = synopsis,
            rawPages = pagesRaw,
            rawFormats = listOf(format),
            md5Hash = md5,
            mirrorUrls = mirrors,
            languageLabel = languageLabel,
            fileSizeLabel = sizeRaw.ifBlank { "1.4 MB" },
            sourceLabel = "LibGen"
        )
    }

    /**
     * Extrae los enlaces de descarga (`get.php?md5=...&key=...` y enlaces CDN/IPFS) desde
     * una página `ads.php` de LibGen, rechazando páginas de error de saturación de base de datos.
     */
    fun parseLibgenAdsLinks(
        html: String,
        baseUrl: String
    ): List<String> {
        if (html.isBlank() || html.contains("max_user_connections", ignoreCase = true)) {
            return emptyList()
        }

        val normalizedBase = normalizeBaseUrl(baseUrl, "https://libgen.li")
        val resolvedUrls = LinkedHashSet<String>()

        for (match in GET_PHP_KEY_REGEX.findAll(html)) {
            val md5 = match.groupValues.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()
            val key = match.groupValues.getOrNull(2).orEmpty()
            if (md5.length == 32 && key.isNotBlank()) {
                val rawMatch = match.value.replace("&amp;", "&", ignoreCase = true)
                val absoluteUrl = when {
                    rawMatch.startsWith("https://", ignoreCase = true) -> rawMatch
                    rawMatch.startsWith("http://", ignoreCase = true) -> "https://${rawMatch.removePrefix("http://")}"
                    else -> "$normalizedBase/get.php?md5=$md5&key=$key"
                }
                if (LibrarySanitizer.isSafeHttpsUrl(absoluteUrl)) {
                    resolvedUrls.add(absoluteUrl)
                }
            }
        }

        val document = Jsoup.parse(html, normalizedBase)
        val candidates = linkedSetOf<Element>().apply {
            addAll(document.select("a[href*='get.php']"))
            addAll(document.select("a:containsOwn(GET)"))
            addAll(document.select("a[href*='cdn']"))
            addAll(document.select("a[href*='cloudflare-ipfs']"))
            addAll(document.select("a[href*='ipfs.io']"))
            addAll(document.select("a[href*='dweb.link']"))
            addAll(document.select("a[href$='.epub'], a[href$='.pdf'], a[href*='.epub?'], a[href*='.pdf?']"))
        }

        for (link in candidates) {
            runCatching {
                val rawHref = link.attr("href").trim()
                if (rawHref.isEmpty() || isIgnoredHref(rawHref)) return@runCatching
                val resolved = resolveElementHttpsUrl(link, rawHref, normalizedBase) ?: return@runCatching
                resolvedUrls.add(resolved)
            }
        }

        return orderHttpsBeforeIpfs(resolvedUrls.toList())
    }

    // =====================================================================
    // Z-LIBRARY (HTML)
    // =====================================================================

    /**
     * Parsea los elementos `<z-bookcard>` de una página de resultados HTML de Z-Library,
     * descartando las tarjetas ocultas (`[hidden]` o `[aria-hidden="true"]` en la tarjeta o ancestros).
     */
    fun parseZlibraryHtmlResults(
        html: String,
        baseUrl: String
    ): List<BookUiModel> {
        if (html.isBlank()) return emptyList()
        val normalizedBase = normalizeBaseUrl(baseUrl, "https://es.z-lib.gl")
        val document = Jsoup.parse(html, normalizedBase)
        val results = mutableListOf<BookUiModel>()
        val seenIds = LinkedHashSet<String>()

        for (card in document.select("z-bookcard")) {
            runCatching {
                if (hasHiddenAncestor(card)) return@runCatching

                val href = card.attr("href").trim()
                val rawTitle = card.selectFirst("div[slot=title], [slot=title], h3")?.text().orEmpty().trim()
                if (href.isEmpty() || rawTitle.isEmpty()) return@runCatching

                val bookId = ZLIB_BOOK_ID_REGEX.find(href)?.groupValues?.getOrNull(1)
                    ?: card.attr("id").trim().takeIf { it.isNotEmpty() }
                    ?: href
                if (!seenIds.add(bookId)) return@runCatching

                val extAttr = card.attr("extension").trim().lowercase(Locale.ROOT)
                val format = if (extAttr.isBlank()) "EPUB" else (resolveSupportedFormat(extAttr) ?: return@runCatching)

                val author = card.selectFirst("div[slot=author], [slot=author]")?.text().orEmpty().trim()
                val img = card.selectFirst("img")
                val rawCover = img?.attr("data-src")?.trim().orEmpty()
                    .ifBlank { img?.attr("src")?.trim().orEmpty() }
                val coverUrl = resolveAbsoluteUrl(rawCover, normalizedBase)

                val langAttr = card.attr("language").trim()
                val fileSize = card.attr("filesize").trim()
                val year = card.attr("year").trim()
                val publisher = card.attr("publisher").trim()
                val pages = card.attr("pages").trim().toIntOrNull()?.takeIf { it in 1..10_000 }
                val downloadAttr = card.attr("download").trim()

                val pageUrl = resolveAbsoluteUrl(href, normalizedBase) ?: return@runCatching
                val dlUrl = resolveAbsoluteUrl(downloadAttr, normalizedBase)
                val mirrors = buildList {
                    if (dlUrl != null) add(dlUrl)
                    add(pageUrl)
                }.distinct()

                val languageLabel = normalizeLanguageLabel(langAttr)
                val infoDetails = listOfNotNull(
                    publisher.takeIf { it.isNotBlank() },
                    year.takeIf { it.isNotBlank() && it != "0" },
                    fileSize.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                val synopsis = if (infoDetails.isNotBlank()) {
                    "Edición disponible en Z-Library ($format · $infoDetails)."
                } else {
                    null
                }

                results.add(
                    LibrarySanitizer.normalizeShadowBook(
                        id = "zlib_web_${LibrarySanitizer.sanitizeFileName(bookId)}",
                        rawTitle = rawTitle,
                        rawAuthor = author.takeIf { it.isNotBlank() },
                        rawGenre = null,
                        rawSynopsis = synopsis,
                        rawPages = pages,
                        rawFormats = listOf(format),
                        mirrorUrls = mirrors,
                        languageLabel = languageLabel,
                        fileSizeLabel = fileSize.ifBlank { "1.4 MB" },
                        sourceLabel = "Z-Library",
                        coverUrl = coverUrl
                    )
                )
            }
        }
        return results
    }

    /**
     * Extrae todos los enlaces `/dl/...` de una ficha de libro de Z-Library, priorizando
     * los enlaces visibles frente a los ocultos dentro de `<template>`.
     */
    fun parseZlibraryBookPage(
        html: String,
        baseUrl: String
    ): List<String> {
        if (html.isBlank()) return emptyList()
        val normalizedBase = normalizeBaseUrl(baseUrl, "https://es.z-lib.gl")
        val document = Jsoup.parse(html, normalizedBase)

        val visibleLinks = LinkedHashSet<String>()
        val templateLinks = LinkedHashSet<String>()

        for (anchor in document.select("a[href^='/dl/'], a[href*='/dl/']")) {
            val rawHref = anchor.attr("href").trim()
            if (rawHref.isEmpty() || isIgnoredHref(rawHref)) continue
            val absoluteUrl = resolveAbsoluteUrl(rawHref, normalizedBase) ?: continue
            if (hasAncestorTag(anchor, "template")) {
                templateLinks.add(absoluteUrl)
            } else {
                visibleLinks.add(absoluteUrl)
            }
        }

        return (visibleLinks + templateLinks).distinct()
    }

    // =====================================================================
    // ANNA'S ARCHIVE
    // =====================================================================

    /**
     * Comprueba que el HTML corresponda realmente a Anna's Archive verificando su `<title>`,
     * para descartar espejos que sirven sitios ajenos (p. ej. instancias GitLab en `software.*`).
     */
    fun isArchivePage(html: String): Boolean {
        if (html.isBlank()) return false
        val title = TITLE_TAG_REGEX.find(html)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()
        return title.contains("anna") && title.contains("archive")
    }

    /**
     * Parsea los resultados de búsqueda de Anna's Archive usando `div.flex.pt-3.pb-3.border-b`
     * y el fallback `a[href*='/md5/']`, comprobando primero [isArchivePage].
     */
    fun parseAnnasSearchResults(
        html: String,
        baseUrl: String
    ): List<BookUiModel> {
        if (html.isBlank() || !isArchivePage(html)) return emptyList()

        val normalizedBase = normalizeBaseUrl(baseUrl, "https://annas-archive.se")
        val document = Jsoup.parse(html, normalizedBase)

        var containers = document.select("div.flex.pt-3.pb-3.border-b")
        if (containers.isEmpty()) {
            val fallbackDivs = LinkedHashSet<Element>()
            for (link in document.select("a[href*='/md5/']")) {
                var parent = link.parent()
                while (parent != null && parent.tagName() != "div") {
                    parent = parent.parent()
                }
                if (parent != null) {
                    fallbackDivs.add(parent)
                }
            }
            containers = org.jsoup.select.Elements(fallbackDivs.toList())
        }

        val results = mutableListOf<BookUiModel>()
        val seenMd5 = LinkedHashSet<String>()

        for (container in containers) {
            runCatching {
                val mainLink = container.selectFirst("a.line-clamp-\\[3\\].js-vim-focus")
                    ?: container.selectFirst("a.js-vim-focus[href*='/md5/']")
                    ?: container.selectFirst("a[href*='/md5/']")
                    ?: return@runCatching

                val href = mainLink.attr("href").trim()
                if (href.isEmpty() || isIgnoredHref(href)) return@runCatching

                val md5 = extractMd5(href) ?: return@runCatching
                if (!seenMd5.add(md5)) return@runCatching

                val info = visibleTextWithoutScripts(container.selectFirst("div.text-gray-800"))
                    .ifBlank { visibleTextWithoutScripts(container.selectFirst("div.text-xs, div.meta")) }
                if (isEmptyCloneOrDonation(info, href)) return@runCatching

                val rawTitle = cleanEmojiText(
                    mainLink.selectFirst("h3")?.text().orEmpty().ifBlank { mainLink.text() }
                )
                if (rawTitle.isBlank()) return@runCatching

                val nextEl = mainLink.nextElementSibling()
                val secondEl = nextEl?.nextElementSibling()
                val authorAnchor = nextEl?.takeIf { it.attr("href").startsWith("/search?q=") }
                    ?: container.selectFirst("div.author, a[href^='/search?q=']")
                val publisherAnchor = secondEl?.takeIf { it.attr("href").startsWith("/search?q=") }

                val rawAuthorText = authorAnchor?.text()?.trim().orEmpty()
                val author = if (rawAuthorText.contains("icon-")) {
                    cleanEmojiText(rawAuthorText.split(" ").drop(1).joinToString(" "))
                } else {
                    cleanEmojiText(rawAuthorText)
                }
                val publisher = cleanEmojiText(publisherAnchor?.text().orEmpty())

                val format = detectFormatFromInfo(info) ?: return@runCatching
                val size = FILE_SIZE_REGEX.find(info)?.value ?: "1.4 MB"
                val language = detectLanguageFromInfo(info)

                val thumbImg = container.selectFirst("a[href*='/md5/'] img, img")
                val rawThumb = thumbImg?.attr("src")?.trim().orEmpty()
                    .ifBlank { thumbImg?.attr("data-src")?.trim().orEmpty() }
                val coverUrl = resolveAbsoluteUrl(rawThumb, normalizedBase)

                val detailUrl = resolveAbsoluteUrl(href, normalizedBase) ?: "$normalizedBase/md5/$md5"
                val synopsis = listOfNotNull(
                    publisher.takeIf { it.isNotBlank() },
                    info.takeIf { it.isNotBlank() }
                ).joinToString(" · ").takeIf { it.isNotBlank() }

                results.add(
                    LibrarySanitizer.normalizeShadowBook(
                        id = "aa_$md5",
                        rawTitle = rawTitle,
                        rawAuthor = author.takeIf { it.isNotBlank() },
                        rawGenre = null,
                        rawSynopsis = synopsis,
                        rawPages = null,
                        rawFormats = listOf(format),
                        md5Hash = md5,
                        mirrorUrls = listOf(detailUrl),
                        languageLabel = language,
                        fileSizeLabel = size,
                        sourceLabel = "Anna's Archive",
                        coverUrl = coverUrl
                    )
                )
            }
        }
        return results
    }

    /**
     * Extrae los espejos de descarga de una página `/md5/...` de Anna's Archive:
     * enlaces externos (`libgen`, `library.lol`, `ipfs`, etc.) y rutas `/slow_download/...`.
     */
    fun parseAnnasDetailMirrors(
        html: String,
        pageUrl: String
    ): List<String> {
        if (html.isBlank()) return emptyList()
        val normalizedBase = extractOriginOrFallback(pageUrl, "https://annas-archive.se")
        val document = Jsoup.parse(html, normalizedBase)

        val externalLinks = LinkedHashSet<String>()
        val slowDownloadLinks = LinkedHashSet<String>()

        for (anchor in document.select("a[href]")) {
            val rawHref = anchor.attr("href").trim()
            if (rawHref.isEmpty() || isIgnoredHref(rawHref)) continue

            val resolved = resolveElementHttpsUrl(anchor, rawHref, normalizedBase) ?: continue
            val lower = resolved.lowercase(Locale.ROOT)
            when {
                lower.contains("/slow_download/") -> slowDownloadLinks.add(resolved)
                EXTERNAL_MIRROR_DOMAINS.any { lower.contains(it) } -> externalLinks.add(resolved)
            }
        }

        val orderedExternal = orderHttpsBeforeIpfs(externalLinks.toList())
        return (orderedExternal + slowDownloadLinks).distinct()
    }

    /**
     * Extrae el enlace directo al archivo desde una página `/slow_download/...` de Anna's Archive.
     */
    fun extractAnnasSlowDownloadLink(html: String, pageUrl: String): String? {
        if (html.isBlank()) return null
        val normalizedBase = extractOriginOrFallback(pageUrl, "https://annas-archive.se")
        val document = Jsoup.parse(html, normalizedBase)
        val href = document.selectFirst("p.mb-4.text-xl.font-bold a[href], div.mb-4.text-xl.font-bold a[href]")
            ?.attr("href")
            ?.trim()
            .orEmpty()
        if (href.isEmpty()) return null
        return resolveAbsoluteUrl(href, normalizedBase)
    }

    // =====================================================================
    // WELIB
    // =====================================================================

    /**
     * Parsea tarjetas de resultados de WeLib (`.book-card` con `a[href^='/md5/']`).
     */
    fun parseWelibResults(
        html: String,
        baseUrl: String
    ): List<BookUiModel> {
        if (html.isBlank()) return emptyList()
        val normalizedBase = normalizeBaseUrl(baseUrl, "https://welib.org")
        val document = Jsoup.parse(html, normalizedBase)

        val cards = document.select(".book-card")
        val results = mutableListOf<BookUiModel>()
        val seenMd5 = LinkedHashSet<String>()

        for (card in cards) {
            runCatching {
                val link = card.selectFirst("a[href^='/md5/'], a[href*='/md5/']") ?: return@runCatching
                val href = link.attr("href").trim()
                val md5 = extractMd5(href) ?: return@runCatching
                if (!seenMd5.add(md5)) return@runCatching

                val img = card.selectFirst("img")
                val rawTitle = firstNonBlank(
                    link.selectFirst("h2")?.text(),
                    link.text(),
                    img?.attr("data-title")
                )?.let { cleanEmojiText(it) } ?: return@runCatching

                val author = firstNonBlank(
                    card.selectFirst("a[href^='/search?q=']")?.text(),
                    img?.attr("data-author")
                )?.let { cleanEmojiText(it) }

                val metadataSpans = card.select("div.overflow-x-auto.whitespace-nowrap > span")
                    .map { it.text().replaceFirst(Regex("""^\s*·\s*"""), "").trim() }
                    .filter { it.isNotEmpty() }

                val rawFormat = metadataSpans.firstOrNull().orEmpty()
                val format = if (rawFormat.isBlank()) {
                    "EPUB"
                } else {
                    resolveSupportedFormat(rawFormat) ?: return@runCatching
                }

                val joinedMeta = metadataSpans.joinToString(", ")
                val language = metadataSpans.drop(1)
                    .map { normalizeLanguageLabel(it) }
                    .firstOrNull { it in KNOWN_LANGUAGES }
                    ?: "Sin especificar"
                val size = FILE_SIZE_REGEX.find(joinedMeta)?.value ?: "1.4 MB"
                val year = YEAR_REGEX.find(joinedMeta)?.value

                val rawThumb = img?.attr("data-src")?.trim().orEmpty()
                    .ifBlank { img?.attr("src")?.trim().orEmpty() }
                val coverUrl = resolveAbsoluteUrl(rawThumb, normalizedBase)
                val detailUrl = resolveAbsoluteUrl(href, normalizedBase) ?: "$normalizedBase/md5/$md5"

                val synopsis = listOfNotNull(
                    year?.let { "Año $it" },
                    joinedMeta.takeIf { it.isNotBlank() }
                ).joinToString(" · ").takeIf { it.isNotBlank() }

                results.add(
                    LibrarySanitizer.normalizeShadowBook(
                        id = "wl_$md5",
                        rawTitle = rawTitle,
                        rawAuthor = author,
                        rawGenre = null,
                        rawSynopsis = synopsis,
                        rawPages = null,
                        rawFormats = listOf(format),
                        md5Hash = md5,
                        mirrorUrls = listOf(detailUrl),
                        languageLabel = language,
                        fileSizeLabel = size,
                        sourceLabel = "WeLib",
                        coverUrl = coverUrl
                    )
                )
            }
        }
        return results
    }

    /**
     * Extrae los enlaces directos de descarga desde una página de WeLib
     * (`a.js-partner-download-link[href]`, `/fast_download/`, `/auto_download/` y `.epub`/`.pdf`).
     */
    fun parseWelibDownloadLinks(
        html: String,
        pageUrl: String
    ): List<String> {
        if (html.isBlank()) return emptyList()
        val normalizedBase = extractOriginOrFallback(pageUrl, "https://welib.org")
        val document = Jsoup.parse(html, normalizedBase)
        val md5 = extractMd5(pageUrl)

        val resolvedUrls = LinkedHashSet<String>()

        val partnerAnchor = document.selectFirst("a.js-partner-download-link[href]")
        if (partnerAnchor != null) {
            val href = partnerAnchor.attr("href").trim()
            resolveElementHttpsUrl(partnerAnchor, href, normalizedBase)?.let { resolvedUrls.add(it) }
        }

        for (anchor in document.select("a[href]")) {
            val href = anchor.attr("href").trim()
            if (href.isEmpty() || isIgnoredHref(href)) continue
            val lower = href.lowercase(Locale.ROOT)
            if (lower.contains("/slow_download/")) continue

            val isDirectBinary = DIRECT_BOOK_EXT_REGEX.containsMatchIn(lower)
            val isFastOrAutoRoute = (lower.contains("/fast_download/") || lower.contains("/auto_download/")) &&
                (md5 == null || href.contains(md5, ignoreCase = true))

            if (isDirectBinary || isFastOrAutoRoute) {
                resolveElementHttpsUrl(anchor, href, normalizedBase)?.let { resolvedUrls.add(it) }
            }
        }

        return resolvedUrls.toList()
    }

    // =====================================================================
    // HELPERS COMUNES
    // =====================================================================

    private val LANGUAGE_ALIASES: Map<String, String> = mapOf(
        "en" to "Inglés", "eng" to "Inglés", "english" to "Inglés", "inglés" to "Inglés", "ingles" to "Inglés",
        "es" to "Español", "spa" to "Español", "spanish" to "Español", "español" to "Español", "espanol" to "Español", "castellano" to "Español",
        "fr" to "Francés", "fre" to "Francés", "fra" to "Francés", "french" to "Francés", "francés" to "Francés", "frances" to "Francés",
        "de" to "Alemán", "ger" to "Alemán", "deu" to "Alemán", "german" to "Alemán", "alemán" to "Alemán", "aleman" to "Alemán",
        "it" to "Italiano", "ita" to "Italiano", "italian" to "Italiano", "italiano" to "Italiano",
        "pt" to "Portugués", "por" to "Portugués", "portuguese" to "Portugués", "portugués" to "Portugués", "portugues" to "Portugués",
        "ca" to "Catalán", "cat" to "Catalán", "catalan" to "Catalán", "catalán" to "Catalán", "català" to "Catalán",
        "ru" to "Ruso", "rus" to "Ruso", "russian" to "Ruso", "ruso" to "Ruso",
        "zh" to "Chino", "chi" to "Chino", "zho" to "Chino", "chinese" to "Chino", "chino" to "Chino",
        "ja" to "Japonés", "jpn" to "Japonés", "japanese" to "Japonés", "japonés" to "Japonés", "japones" to "Japonés",
        "ko" to "Coreano", "kor" to "Coreano", "korean" to "Coreano", "coreano" to "Coreano",
        "ar" to "Árabe", "ara" to "Árabe", "arabic" to "Árabe", "árabe" to "Árabe", "arabe" to "Árabe",
        "hi" to "Hindi", "hin" to "Hindi", "hindi" to "Hindi",
        "ml" to "Malayalam", "mal" to "Malayalam", "malayalam" to "Malayalam",
        "nl" to "Neerlandés", "nld" to "Neerlandés", "dut" to "Neerlandés", "dutch" to "Neerlandés", "neerlandés" to "Neerlandés", "neerlandes" to "Neerlandés", "holandés" to "Neerlandés", "holandes" to "Neerlandés",
        "pl" to "Polaco", "pol" to "Polaco", "polish" to "Polaco", "polaco" to "Polaco",
        "tr" to "Turco", "tur" to "Turco", "turkish" to "Turco", "turco" to "Turco",
        "sv" to "Sueco", "swe" to "Sueco", "swedish" to "Sueco", "sueco" to "Sueco",
        "id" to "Indonesio", "ind" to "Indonesio", "indonesian" to "Indonesio", "indonesio" to "Indonesio",
        "vi" to "Vietnamita", "vie" to "Vietnamita", "vietnamese" to "Vietnamita", "vietnamita" to "Vietnamita",
        "cs" to "Checo", "ces" to "Checo", "cze" to "Checo", "czech" to "Checo", "checo" to "Checo",
        "el" to "Griego", "ell" to "Griego", "gre" to "Griego", "greek" to "Griego", "griego" to "Griego",
        "ro" to "Rumano", "ron" to "Rumano", "rum" to "Rumano", "romanian" to "Rumano", "rumano" to "Rumano",
        "hu" to "Húngaro", "hun" to "Húngaro", "hungarian" to "Húngaro", "húngaro" to "Húngaro", "hungaro" to "Húngaro",
        "uk" to "Ucraniano", "ukr" to "Ucraniano", "ukrainian" to "Ucraniano", "ucraniano" to "Ucraniano",
        "he" to "Hebreo", "heb" to "Hebreo", "hebrew" to "Hebreo", "hebreo" to "Hebreo",
        "th" to "Tailandés", "tha" to "Tailandés", "thai" to "Tailandés", "tailandés" to "Tailandés", "tailandes" to "Tailandés",
        "fa" to "Persa", "fas" to "Persa", "per" to "Persa", "persian" to "Persa", "persa" to "Persa",
        "bn" to "Bengalí", "ben" to "Bengalí", "bengali" to "Bengalí", "bengalí" to "Bengalí",
        "fi" to "Finés", "fin" to "Finés", "finnish" to "Finés", "finés" to "Finés", "fines" to "Finés", "finlandés" to "Finés", "finlandes" to "Finés",
        "no" to "Noruego", "nor" to "Noruego", "nob" to "Noruego", "nno" to "Noruego", "norwegian" to "Noruego", "noruego" to "Noruego",
        "da" to "Danés", "dan" to "Danés", "danish" to "Danés", "danés" to "Danés", "danes" to "Danés"
    )

    private val KNOWN_LANGUAGES: Set<String> = LANGUAGE_ALIASES.values.toSet()

    private val LONG_LANGUAGE_KEYWORDS: List<Pair<String, String>> = LANGUAGE_ALIASES.entries
        .filter { it.key.length >= 4 }
        .sortedByDescending { it.key.length }
        .map { it.key to it.value }

    internal fun normalizeLanguageLabel(raw: String?): String {
        val clean = raw.orEmpty().trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return "Sin especificar"
        LANGUAGE_ALIASES[clean]?.let { return it }
        for ((keyword, label) in LONG_LANGUAGE_KEYWORDS) {
            if (clean.contains(keyword)) return label
        }
        return raw!!.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }

    private fun detectLanguageFromInfo(info: String): String {
        if (info.isBlank()) return "Sin especificar"
        val bracketMatch = Regex("""\[([a-z]{2})]""", RegexOption.IGNORE_CASE).find(info)
        if (bracketMatch != null) {
            val code = bracketMatch.groupValues[1].lowercase(Locale.ROOT)
            val normalized = normalizeLanguageLabel(code)
            if (normalized in KNOWN_LANGUAGES) {
                return normalized
            }
        }
        val firstSegment = info.split(',').firstOrNull()?.trim().orEmpty()
        if (firstSegment.isNotEmpty()) {
            val byFirst = normalizeLanguageLabel(firstSegment)
            if (byFirst in KNOWN_LANGUAGES) return byFirst
        }
        return "Sin especificar"
    }

    private fun detectFormatFromInfo(info: String): String? {
        val lower = info.lowercase(Locale.ROOT)
        return when {
            lower.contains("epub") -> "EPUB"
            lower.contains("pdf") -> "PDF"
            lower.contains("azw") || lower.contains("mobi") || lower.contains("djvu") || lower.contains("cbr") || lower.contains("cbz") -> null
            else -> "EPUB"
        }
    }

    private fun resolveSupportedFormat(extRaw: String): String? {
        val clean = extRaw.trim().lowercase(Locale.ROOT)
        return when {
            clean == "epub" || clean.contains("epub") -> "EPUB"
            clean == "pdf" || clean.contains("pdf") -> "PDF"
            UNSUPPORTED_EXT_REGEX.matches(clean) -> null
            else -> null
        }
    }

    private fun isEmptyCloneOrDonation(info: String, href: String): Boolean {
        if (href.contains("/account", ignoreCase = true) || href.contains("/donate", ignoreCase = true)) return true
        val lower = info.lowercase(Locale.ROOT)
        return lower.contains(", 1 b") || lower.endsWith(" 1 b") || lower == "1 b"
    }

    private fun visibleTextWithoutScripts(element: Element?): String {
        if (element == null) return ""
        val clone = element.clone()
        clone.select("script, style").remove()
        return LibrarySanitizer.stripHtmlAndNormalize(clone.text(), "")
    }

    private fun cleanEmojiText(raw: String): String {
        val stripped = EMOJI_NOISE_REGEX.replace(raw, " ")
        return LibrarySanitizer.stripHtmlAndNormalize(stripped, "")
    }

    private fun hasHiddenAncestor(element: Element): Boolean {
        var current: Element? = element
        while (current != null) {
            if (current.hasAttr("hidden") ||
                current.attr("aria-hidden").trim().equals("true", ignoreCase = true)
            ) {
                return true
            }
            current = current.parent()
        }
        return false
    }

    private fun hasAncestorTag(element: Element, tagName: String): Boolean {
        var current: Element? = element
        while (current != null) {
            if (current.tagName().equals(tagName, ignoreCase = true)) return true
            current = current.parent()
        }
        return false
    }

    private fun extractMd5(raw: String): String? {
        val match = MD5_REGEX.find(raw) ?: return null
        return LibrarySanitizer.normalizeMd5(match.groupValues.getOrNull(1))
    }

    private fun orderHttpsBeforeIpfs(urls: List<String>): List<String> {
        val https = mutableListOf<String>()
        val ipfs = mutableListOf<String>()
        for (url in urls.distinct()) {
            if (url.contains("ipfs", ignoreCase = true) || url.contains("dweb.link", ignoreCase = true)) {
                ipfs.add(url)
            } else {
                https.add(url)
            }
        }
        return https + ipfs
    }

    private fun isIgnoredHref(rawHref: String): Boolean {
        val lower = rawHref.lowercase(Locale.ROOT)
        return lower.startsWith("#") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("mailto:") ||
            lower.contains("/account") ||
            lower.contains("/donate")
    }

    private fun resolveElementHttpsUrl(element: Element, rawHref: String, normalizedBase: String): String? {
        val abs = element.absUrl("href").ifBlank { element.absUrl("src") }.ifBlank {
            resolveAbsoluteUrl(rawHref, normalizedBase).orEmpty()
        }
        val upgraded = if (abs.startsWith("http://", ignoreCase = true)) {
            "https://${abs.removePrefix("http://")}"
        } else {
            abs
        }
        return upgraded.takeIf { LibrarySanitizer.isSafeHttpsUrl(it) }
    }

    private fun resolveAbsoluteUrl(rawUrl: String, normalizedBase: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://${trimmed.removePrefix("http://")}"
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$normalizedBase$trimmed"
            else -> "$normalizedBase/$trimmed"
        }
        return candidate.takeIf { LibrarySanitizer.isSafeHttpsUrl(it) }
    }

    private fun normalizeBaseUrl(rawBase: String, fallback: String): String {
        val cleaned = rawBase.trim().trimEnd('/')
        return if (LibrarySanitizer.isSafeHttpsUrl(cleaned)) cleaned else fallback
    }

    private fun extractOriginOrFallback(pageUrl: String, fallback: String): String {
        return runCatching {
            val uri = URI(pageUrl)
            if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
                val port = if (uri.port > 0) ":${uri.port}" else ""
                "https://${uri.host}$port"
            } else {
                fallback
            }
        }.getOrDefault(fallback)
    }

    private fun firstNonBlank(vararg values: String?): String? {
        return values.firstOrNull { !it.isNullOrBlank() }?.trim()
    }
}
