package com.uncamporojo.hipatia.data.local

import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookChapterContent
import com.uncamporojo.hipatia.ui.model.BookUiModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Parser y generador nativo de archivos `.epub` (estándar OEBPS / IDPF / EPUB2 / EPUB3)
 * y textos completos (`_djvu.txt`) para la biblioteca digital de Hipatia.
 *
 * Características:
 * - Resuelve el orden exacto de lectura desde `<spine>` y `<manifest>` del archivo `.opf`.
 * - Extrae los nombres reales de los capítulos/partes desde la tabla de contenidos (`toc.ncx` en EPUB2
 *   y `nav.xhtml` en EPUB3) y desde encabezados semánticos (`<h1>..<h4>`), filtrando nombres de plantilla
 *   internos de Calibre/Sigil (`index_split_001`, `part0002`, `Section0001.xhtml`, etc.).
 * - Extrae imágenes incrustadas (`.jpg`, `.jpeg`, `.png`, `.webp`) y limpia artefactos OCR de escaneos
 *   de Internet Archive.
 */
object EpubBookParser {

    const val IMAGE_PARAGRAPH_PREFIX = "[EPUB_IMAGE:"
    const val IMAGE_PARAGRAPH_SUFFIX = "]"
    private const val MAX_TOTAL_DECOMPRESSED_TEXT_BYTES = 24_000_000
    private const val MAX_TOTAL_MEDIA_BYTES = 40_000_000L

    private val HEADING_TAG_REGEX = Regex(
        "<(h1|h2|h3|h4)[^>]*>(.*?)</\\1>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val HTML_TITLE_TAG_REGEX = Regex(
        "<title[^>]*>(.*?)</title>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val BODY_TAG_REGEX = Regex(
        "<body[^>]*>(.*?)</body>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val SCRIPT_STYLE_HEAD_REGEX = Regex(
        "<(script|style|head|svg:style)[^>]*>.*?</\\1>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val IMG_TAG_SRC_REGEX = Regex(
        """<(?:img|image)\b[^>]*?(?:src|xlink:href|href)\s*=\s*["']([^"']+)["'][^>]*>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val BLOCK_OR_IMAGE_REGEX = Regex(
        """<(p|blockquote|h1|h2|h3|h4|li|div)\b[^>]*>(.*?)</\1>|<(?:img|image)\b[^>]*?(?:src|xlink:href|href)\s*=\s*["']([^"']+)["'][^>]*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val NESTED_BLOCK_TAG_REGEX = Regex(
        "<(p|div|blockquote|h1|h2|h3|h4|ul|ol|table)\\b",
        RegexOption.IGNORE_CASE
    )
    private val OPF_MANIFEST_ITEM_REGEX = Regex(
        """<item\b[^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val OPF_SPINE_ITEMREF_REGEX = Regex(
        """<itemref\b[^>]*?\bidref\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val XML_ID_ATTR_REGEX = Regex("""\bid\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val XML_HREF_ATTR_REGEX = Regex("""\bhref\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val NCX_NAVPOINT_REGEX = Regex(
        """<navLabel[^>]*>\s*<text[^>]*>(.*?)</text>\s*</navLabel>\s*<content[^>]*\bsrc\s*=\s*["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val XHTML_TOC_LINK_REGEX = Regex(
        """<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val NATURAL_NUMBER_CHUNK_REGEX = Regex("(\\d+)|(\\D+)")
    private val GENERIC_PAGE_TITLE_REGEX = Regex("""^(?:Page|P[áa]gina)\s+(\d+)$""", RegexOption.IGNORE_CASE)
    private val TECHNICAL_CHAPTER_TITLE_REGEX = Regex(
        """^(?:unknown|untitled|sin\s+t[íi]tulo|cubierta|cover|titlepage|portada|copyright|cr[ée]ditos|colof[óo]n|index(?:_split_\d+)?|part\d+|ch\d+|chapter\d+|sec\d+|section\d+|split_\d+|page_\d+|doc\d+|text\d+|\d+|[a-z0-9_-]+\.(?:xhtml|html|htm|xml))$""",
        RegexOption.IGNORE_CASE
    )

    // Artefactos típicos de OCR de Tesseract sobre líneas punteadas de índices (".......ooooooooooooo... 485")
    private val OCR_DOT_CHAIN_REGEX = Regex(
        """(?:[.,·•]\s*){2,}[o0c°º.,·•\s]{3,}(?=\s*\d)""",
        RegexOption.IGNORE_CASE
    )
    private val LONG_DOT_LEADER_REGEX = Regex("""[.,·•]{4,}""")
    private val INLINE_TOC_ENTRY_REGEX = Regex("""(?<=\s\d{1,4})\s+(?=(?:\d{1,2}|[IVXLCDM]{1,6})\.\s+[A-ZÁÉÍÓÚÑ])""")

    private val CHAPTER_HEADING_LINE_REGEX = Regex(
        pattern = "^(?:CAP[ÍI]TULO|PARTE|LIBRO|CHAPTER|PART|BOOK|ACTO|CANTO|PR[ÓO]LOGO|EP[ÍI]LOGO|PREFACIO|INTRODUCCI[ÓO]N)(?:\\s+[0-9IVXLCDM]+|\\s*[:.\\-–—].*)?$",
        option = RegexOption.IGNORE_CASE
    )

    fun isImageParagraph(paragraph: String): Boolean {
        return paragraph.startsWith(IMAGE_PARAGRAPH_PREFIX) && paragraph.endsWith(IMAGE_PARAGRAPH_SUFFIX)
    }

    fun extractImagePath(paragraph: String): String? {
        if (!isImageParagraph(paragraph)) return null
        return paragraph
            .removePrefix(IMAGE_PARAGRAPH_PREFIX)
            .removeSuffix(IMAGE_PARAGRAPH_SUFFIX)
            .trim()
            .takeIf { it.isNotBlank() }
    }

    /**
     * Comprueba si un título de capítulo/sección es un identificador técnico de maquetación
     * (`index_split_000`, `Section0002.xhtml`, `part0001`, `Unknown`, etc.) que no debe mostrarse al lector.
     */
    fun isGenericOrTechnicalHeading(rawHeading: String?): Boolean {
        if (rawHeading.isNullOrBlank()) return true
        val cleaned = rawHeading.trim()
        if (cleaned.length <= 1 || cleaned.length > 110) return true
        if (TECHNICAL_CHAPTER_TITLE_REGEX.matches(cleaned)) return true
        if (cleaned.contains("_split_", ignoreCase = true) ||
            cleaned.contains("calibre", ignoreCase = true) ||
            cleaned.endsWith(".xhtml", ignoreCase = true) ||
            cleaned.endsWith(".html", ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    /**
     * Limpia artefactos de OCR en textos extraídos de EPUBs derivados de escaneos (ej. índices con
     * `.......ooooooooooooo... 485`, palabras partidas por guion de fin de línea y espacios duplicados).
     */
    fun cleanOcrAndFormatParagraphs(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        if (isImageParagraph(rawText)) return listOf(rawText)

        val cleaned = rawText
            .replace(Regex("(?<=\\p{L})-\\s+(?=\\p{Ll})"), "")
            .replace(OCR_DOT_CHAIN_REGEX, " … ")
            .replace(LONG_DOT_LEADER_REGEX, " … ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (cleaned.length <= 2) return emptyList()
        if (cleaned.matches(Regex("^(?:Page|P[áa]gina)\\s+\\d+$", RegexOption.IGNORE_CASE))) {
            return emptyList()
        }

        val tocParts = cleaned.split(INLINE_TOC_ENTRY_REGEX)
            .map { it.trim() }
            .filter { it.length > 2 }

        return tocParts.flatMap { part -> splitLongParagraph(part) }
    }

    /**
     * Genera un paquete `.epub` válido conforme al estándar OEBPS en el `OutputStream` indicado.
     */
    fun writeValidEpubStream(book: BookUiModel, outputStream: OutputStream) {
        val chapters = book.chapters
        require(chapters.isNotEmpty()) {
            "No se puede generar un archivo EPUB sin capítulos reales de la obra."
        }

        ZipOutputStream(outputStream).use { zip ->
            zip.putNextEntry(ZipEntry("mimetype"))
            zip.write("application/epub+zip".toByteArray(StandardCharsets.US_ASCII))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            val containerXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
            """.trimIndent()
            zip.write(containerXml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
            val manifestItems = chapters.indices.joinToString("\n") { idx ->
                val num = (idx + 1).toString().padStart(3, '0')
                """<item id="ch_$num" href="chapter_$num.xhtml" media-type="application/xhtml+xml"/>"""
            }
            val spineItems = chapters.indices.joinToString("\n") { idx ->
                val num = (idx + 1).toString().padStart(3, '0')
                """<itemref idref="ch_$num"/>"""
            }
            val opfXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" unique-identifier="BookId" version="2.0">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>${escapeXml(book.title)}</dc:title>
                    <dc:creator>${escapeXml(book.author)}</dc:creator>
                    <dc:language>es</dc:language>
                    <dc:description>${escapeXml(book.synopsis)}</dc:description>
                    <dc:identifier id="BookId">${escapeXml(book.id)}</dc:identifier>
                  </metadata>
                  <manifest>
                    $manifestItems
                  </manifest>
                  <spine>
                    $spineItems
                  </spine>
                </package>
            """.trimIndent()
            zip.write(opfXml.toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            chapters.forEachIndexed { idx, chapter ->
                val num = (idx + 1).toString().padStart(3, '0')
                zip.putNextEntry(ZipEntry("OEBPS/chapter_$num.xhtml"))
                val paragraphsHtml = chapter.paragraphs
                    .filterNot { isImageParagraph(it) }
                    .joinToString("\n") { p -> "    <p>${escapeXml(p)}</p>" }
                val xhtml = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <!DOCTYPE html>
                    <html xmlns="http://www.w3.org/1999/xhtml" xml:lang="es">
                    <head>
                      <title>${escapeXml(chapter.title)}</title>
                    </head>
                    <body>
                      <h2>${escapeXml(chapter.title)}</h2>
                    $paragraphsHtml
                    </body>
                    </html>
                """.trimIndent()
                zip.write(xhtml.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    /**
     * Lee un archivo `.epub` real desde un `InputStream`, respetando el orden del `<spine>` del `.opf`,
     * extrayendo títulos reales desde `toc.ncx` / `nav.xhtml` / `<h1>..<h3>`, extrayendo imágenes en `mediaOutputDir`
     * y evitando duplicación de párrafos cuando existen contenedores `<div>` anidados.
     */
    fun parseEpubStream(
        inputStream: InputStream,
        mediaOutputDir: File? = null
    ): List<BookChapterContent> {
        val rawHtmlEntries = LinkedHashMap<String, String>()
        val rawOpfEntries = LinkedHashMap<String, String>()
        val rawTocEntries = LinkedHashMap<String, String>()
        val extractedImagesByZipPath = mutableMapOf<String, String>()
        val extractedImagesByBaseName = mutableMapOf<String, String>()

        if (mediaOutputDir != null && !mediaOutputDir.exists()) {
            mediaOutputDir.mkdirs()
        }

        runCatching {
            ZipInputStream(inputStream).use { zip ->
                var entry = zip.nextEntry
                var imageCounter = 0
                var entryCount = 0
                var totalTextBytes = 0
                var totalMediaBytes = 0L
                val mediaRootPrefix = mediaOutputDir?.canonicalPath?.let { root ->
                    if (root.endsWith(File.separator)) root else "$root${File.separator}"
                }
                while (entry != null && entryCount < 1500) {
                    entryCount++
                    val name = entry.name.replace('\\', '/')
                    val normalizedPath = normalizeZipPath(name)
                    val lower = normalizedPath.lowercase()

                    if (!entry.isDirectory) {
                        when {
                            lower.endsWith(".opf") -> {
                                val budget = minOf(400_000, MAX_TOTAL_DECOMPRESSED_TEXT_BYTES - totalTextBytes)
                                if (budget > 0) {
                                    val text = readZipTextEntry(zip, maxBytes = budget)
                                    totalTextBytes += text.toByteArray(StandardCharsets.UTF_8).size
                                    rawOpfEntries[normalizedPath] = text
                                }
                            }

                            lower.endsWith(".ncx") ||
                                lower.endsWith("nav.xhtml") ||
                                lower.endsWith("nav.html") ||
                                lower.endsWith("toc.xhtml") ||
                                lower.endsWith("toc.html") -> {
                                val budget = minOf(400_000, MAX_TOTAL_DECOMPRESSED_TEXT_BYTES - totalTextBytes)
                                if (budget > 0) {
                                    val text = readZipTextEntry(zip, maxBytes = budget)
                                    totalTextBytes += text.toByteArray(StandardCharsets.UTF_8).size
                                    rawTocEntries[normalizedPath] = text
                                }
                            }

                            (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".xml")) &&
                                !lower.contains("meta-inf/") &&
                                !lower.endsWith("container.xml") &&
                                !lower.endsWith("notice.html") -> {
                                val budget = minOf(750_000, MAX_TOTAL_DECOMPRESSED_TEXT_BYTES - totalTextBytes)
                                if (budget > 0) {
                                    val text = readZipTextEntry(zip, maxBytes = budget)
                                    totalTextBytes += text.toByteArray(StandardCharsets.UTF_8).size
                                    rawHtmlEntries[normalizedPath] = text
                                }
                            }

                            mediaOutputDir != null &&
                                imageCounter < 120 &&
                                totalMediaBytes < MAX_TOTAL_MEDIA_BYTES &&
                                (lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                                    lower.endsWith(".png") || lower.endsWith(".webp")) -> {
                                val baseName = name.substringAfterLast('/')
                                val safeFileName = "${imageCounter}_${LibrarySanitizer.sanitizeFileName(baseName, "img.jpg")}"
                                val outFile = File(mediaOutputDir, safeFileName)
                                if (mediaRootPrefix != null && !outFile.canonicalPath.startsWith(mediaRootPrefix)) {
                                    zip.closeEntry()
                                    entry = zip.nextEntry
                                    continue
                                }
                                val entryMaxBytes = minOf(6_000_000L, MAX_TOTAL_MEDIA_BYTES - totalMediaBytes)
                                if (!outFile.exists() || outFile.length() < 256L) {
                                    FileOutputStream(outFile).use { out ->
                                        val chunk = ByteArray(8192)
                                        var entryBytes = 0L
                                        while (entryBytes < entryMaxBytes) {
                                            val toRead = minOf(chunk.size.toLong(), entryMaxBytes - entryBytes).toInt()
                                            val read = zip.read(chunk, 0, toRead)
                                            if (read == -1) break
                                            out.write(chunk, 0, read)
                                            entryBytes += read
                                        }
                                    }
                                }
                                if (outFile.exists() && outFile.length() > 256L) {
                                    imageCounter++
                                    totalMediaBytes += outFile.length()
                                    extractedImagesByZipPath[normalizedPath] = outFile.absolutePath
                                    extractedImagesByBaseName[baseName.lowercase()] = outFile.absolutePath
                                } else {
                                    outFile.delete()
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        // 1. Extraer el mapa de títulos reales de capítulos desde toc.ncx / nav.xhtml
        val tocTitlesByZipPath = parseTocTitlesMap(rawTocEntries)

        // 2. Determinar el orden exacto de lectura usando el <spine> del archivo .opf (o orden natural como respaldo)
        val orderedHtmlPaths = resolveOrderedSpinePaths(
            rawOpfEntries = rawOpfEntries,
            availableHtmlKeys = rawHtmlEntries.keys
        )

        val extractedChapters = mutableListOf<BookChapterContent>()
        var lastKnownValidChapterTitle: String? = null

        orderedHtmlPaths.forEachIndexed { idx, entryPath ->
            val rawHtml = rawHtmlEntries[entryPath].orEmpty()
            if (rawHtml.isBlank()) return@forEachIndexed
            val entryParentDir = entryPath.substringBeforeLast('/', "")

            val bodyRaw = BODY_TAG_REGEX.find(rawHtml)?.groupValues?.getOrNull(1) ?: rawHtml
            val sanitizedBodyHtml = SCRIPT_STYLE_HEAD_REGEX.replace(bodyRaw, " ")

            // Resolver el nombre real del capítulo priorizando:
            // (a) Tabla de contenidos (toc.ncx / nav.xhtml)
            // (b) Encabezados explícitos dentro del cuerpo (<h1>, <h2>, <h3>, <h4>)
            // (c) Línea inicial que coincida con patrón de capítulo ("CAPÍTULO I", "PARTE II", etc.)
            // (d) <title> del documento solo si no es un identificador técnico ni el mismo título repetido
            val tocTitle = tocTitlesByZipPath[entryPath]
            val bodyHeading = extractFirstCleanBodyHeading(sanitizedBodyHtml)
            val htmlDocTitle = HTML_TITLE_TAG_REGEX.find(rawHtml)?.groupValues?.getOrNull(1)
                ?.let { LibrarySanitizer.stripHtmlAndNormalize(it, "") }
                ?.takeIf { !isGenericOrTechnicalHeading(it) }

            val chapterItems = mutableListOf<String>()
            val seenImagesInChapter = mutableSetOf<String>()

            fun appendResolvedImage(rawSrc: String) {
                val cleanSrc = rawSrc.substringBefore('#').substringBefore('?').trim()
                if (cleanSrc.isBlank()) return
                val resolvedZipPath = resolveRelativeZipPath(entryParentDir, cleanSrc)
                val localImagePath = extractedImagesByZipPath[resolvedZipPath]
                    ?: extractedImagesByBaseName[cleanSrc.substringAfterLast('/').lowercase()]
                if (localImagePath != null && seenImagesInChapter.add(localImagePath)) {
                    chapterItems.add("$IMAGE_PARAGRAPH_PREFIX$localImagePath$IMAGE_PARAGRAPH_SUFFIX")
                }
            }

            // Pre-convertir saltos <br/> dentro de bloques en saltos de párrafo para conservar diálogos y poemas
            val normalizedBlocksHtml = sanitizedBodyHtml.replace(
                Regex("<br\\s*/?>\\s*<br\\s*/?>", RegexOption.IGNORE_CASE),
                "</p><p>"
            )

            for (match in BLOCK_OR_IMAGE_REGEX.findAll(normalizedBlocksHtml)) {
                val tagName = match.groupValues.getOrNull(1).orEmpty().lowercase()
                val blockInnerHtml = match.groupValues.getOrNull(2).orEmpty()
                val directImgSrc = match.groupValues.getOrNull(3).orEmpty()

                if (directImgSrc.isNotBlank()) {
                    appendResolvedImage(directImgSrc)
                } else if (blockInnerHtml.isNotBlank()) {
                    // Si es un <div> contenedor que envuelve otros <p>, <div> o <h1..h4>, no extraerlo como un
                    // único bloque plano gigante para evitar duplicar texto o romper los saltos de párrafo.
                    if (tagName == "div" && NESTED_BLOCK_TAG_REGEX.containsMatchIn(blockInnerHtml)) {
                        for (imgMatch in IMG_TAG_SRC_REGEX.findAll(blockInnerHtml)) {
                            appendResolvedImage(imgMatch.groupValues.getOrNull(1).orEmpty())
                        }
                        continue
                    }

                    for (imgMatch in IMG_TAG_SRC_REGEX.findAll(blockInnerHtml)) {
                        val nestedSrc = imgMatch.groupValues.getOrNull(1).orEmpty()
                        appendResolvedImage(nestedSrc)
                    }

                    val subLines = blockInnerHtml
                        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                        .lines()

                    for (subLine in subLines) {
                        val blockText = LibrarySanitizer.stripHtmlAndNormalize(subLine, "")
                        if (blockText.length > 2) {
                            chapterItems.addAll(cleanOcrAndFormatParagraphs(blockText))
                        }
                    }
                }
            }

            if (chapterItems.isEmpty()) {
                for (imgMatch in IMG_TAG_SRC_REGEX.findAll(sanitizedBodyHtml)) {
                    appendResolvedImage(imgMatch.groupValues.getOrNull(1).orEmpty())
                }
                val fallbackLines = sanitizedBodyHtml
                    .replace(Regex("<br\\s*/?>|</div>|</p>|</li>|</h[1-6]>", RegexOption.IGNORE_CASE), "\n")
                    .lines()
                    .map { LibrarySanitizer.stripHtmlAndNormalize(it, "") }
                    .filter { it.length > 2 }
                fallbackLines.forEach { line ->
                    chapterItems.addAll(cleanOcrAndFormatParagraphs(line))
                }
            }

            val firstTextParagraph = chapterItems.firstOrNull { !isImageParagraph(it) }
            val paragraphChapterHeading = firstTextParagraph?.takeIf {
                it.length in 3..85 && CHAPTER_HEADING_LINE_REGEX.matches(it)
            }

            val resolvedTitle = when {
                !tocTitle.isNullOrBlank() && !isGenericOrTechnicalHeading(tocTitle) -> tocTitle
                !bodyHeading.isNullOrBlank() && !isGenericOrTechnicalHeading(bodyHeading) -> bodyHeading
                !paragraphChapterHeading.isNullOrBlank() -> paragraphChapterHeading
                !htmlDocTitle.isNullOrBlank() -> htmlDocTitle
                !lastKnownValidChapterTitle.isNullOrBlank() -> lastKnownValidChapterTitle!!
                else -> "Capítulo ${extractedChapters.size + 1}"
            }.let { candidate ->
                val pageMatch = GENERIC_PAGE_TITLE_REGEX.matchEntire(candidate)
                if (pageMatch != null) "Página ${pageMatch.groupValues[1]}" else candidate
            }

            if (!GENERIC_PAGE_TITLE_REGEX.matches(resolvedTitle)) {
                lastKnownValidChapterTitle = resolvedTitle
            }

            val dedupedItems = mutableListOf<String>()
            for (item in chapterItems) {
                if (dedupedItems.isEmpty() && !isImageParagraph(item) && item.equals(resolvedTitle, ignoreCase = true)) {
                    continue
                }
                if (dedupedItems.lastOrNull() != item) {
                    dedupedItems.add(item)
                }
            }

            if (dedupedItems.isNotEmpty()) {
                // Si este archivo XHTML es una continuación (`_split_001`) del mismo capítulo anterior,
                // fusionamos sus párrafos en el mismo capítulo para no fragmentar artificialmente la lectura.
                val previous = extractedChapters.lastOrNull()
                if (previous != null &&
                    previous.title == resolvedTitle &&
                    !GENERIC_PAGE_TITLE_REGEX.matches(resolvedTitle) &&
                    previous.paragraphs.size + dedupedItems.size <= 140
                ) {
                    extractedChapters[extractedChapters.lastIndex] = previous.copy(
                        paragraphs = previous.paragraphs + dedupedItems
                    )
                } else {
                    extractedChapters.add(
                        BookChapterContent(
                            id = "epub_ch_${extractedChapters.size + 1}",
                            title = resolvedTitle,
                            paragraphs = dedupedItems
                        )
                    )
                }
            }
        }

        // Si el EPUB proviene de un derivado de Internet Archive con 1 archivo por página ("Página 1".."Página 300"),
        // agruparlos en capítulos limpios de ~12 páginas.
        if (extractedChapters.size > 40 &&
            extractedChapters.count {
                it.title.startsWith("Página ", ignoreCase = true) ||
                    it.title.startsWith("Page ", ignoreCase = true)
            } > 20
        ) {
            return extractedChapters.chunked(12).mapIndexed { groupIdx, group ->
                val startPage = groupIdx * 12 + 1
                val endPage = startPage + group.size - 1
                BookChapterContent(
                    id = "epub_part_${groupIdx + 1}",
                    title = "Capítulo ${groupIdx + 1} · Págs. $startPage–$endPage",
                    paragraphs = group.flatMap { it.paragraphs }
                )
            }
        }

        return extractedChapters
    }

    private fun readZipTextEntry(zip: ZipInputStream, maxBytes: Int): String {
        if (maxBytes <= 0) return ""
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(4096)
        while (buffer.size() < maxBytes) {
            val read = zip.read(chunk, 0, minOf(chunk.size, maxBytes - buffer.size()))
            if (read == -1) break
            buffer.write(chunk, 0, read)
        }
        return buffer.toString(StandardCharsets.UTF_8.name())
    }

    private fun extractFirstCleanBodyHeading(bodyHtml: String): String? {
        val headings = HEADING_TAG_REGEX.findAll(bodyHtml)
            .map { LibrarySanitizer.stripHtmlAndNormalize(it.groupValues.getOrNull(2), "") }
            .filter { !isGenericOrTechnicalHeading(it) }
            .toList()
        if (headings.isEmpty()) return null
        if (headings.size >= 2 && headings[0].length <= 24 && headings[1].length <= 64) {
            val combined = "${headings[0]} · ${headings[1]}"
            if (!headings[1].contains(headings[0], ignoreCase = true)) {
                return combined
            }
        }
        return headings.first()
    }

    private fun parseTocTitlesMap(rawTocEntries: Map<String, String>): Map<String, String> {
        val titlesByZipPath = LinkedHashMap<String, String>()
        for ((tocPath, content) in rawTocEntries) {
            val parentDir = tocPath.substringBeforeLast('/', "")
            for (match in NCX_NAVPOINT_REGEX.findAll(content)) {
                val rawLabel = LibrarySanitizer.stripHtmlAndNormalize(match.groupValues.getOrNull(1), "")
                val rawSrc = match.groupValues.getOrNull(2).orEmpty().substringBefore('#').trim()
                if (rawSrc.isNotBlank() && !isGenericOrTechnicalHeading(rawLabel)) {
                    val resolved = resolveRelativeZipPath(parentDir, rawSrc)
                    titlesByZipPath.putIfAbsent(resolved, rawLabel)
                }
            }
            for (match in XHTML_TOC_LINK_REGEX.findAll(content)) {
                val rawSrc = match.groupValues.getOrNull(1).orEmpty().substringBefore('#').trim()
                val rawLabel = LibrarySanitizer.stripHtmlAndNormalize(match.groupValues.getOrNull(2), "")
                if (rawSrc.isNotBlank() && !isGenericOrTechnicalHeading(rawLabel)) {
                    val resolved = resolveRelativeZipPath(parentDir, rawSrc)
                    titlesByZipPath.putIfAbsent(resolved, rawLabel)
                }
            }
        }
        return titlesByZipPath
    }

    private fun resolveOrderedSpinePaths(
        rawOpfEntries: Map<String, String>,
        availableHtmlKeys: Set<String>
    ): List<String> {
        for ((opfPath, opfXml) in rawOpfEntries) {
            val opfDir = opfPath.substringBeforeLast('/', "")
            val manifestById = LinkedHashMap<String, String>()
            for (itemMatch in OPF_MANIFEST_ITEM_REGEX.findAll(opfXml)) {
                val tag = itemMatch.value
                val id = XML_ID_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val href = XML_HREF_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)
                    ?.substringBefore('#')
                    ?.trim()
                    .orEmpty()
                if (id.isNotBlank() && href.isNotBlank()) {
                    manifestById[id] = resolveRelativeZipPath(opfDir, href)
                }
            }

            val spinePaths = mutableListOf<String>()
            for (spineMatch in OPF_SPINE_ITEMREF_REGEX.findAll(opfXml)) {
                val idref = spineMatch.groupValues.getOrNull(1)?.trim().orEmpty()
                val resolvedPath = manifestById[idref]
                if (resolvedPath != null && availableHtmlKeys.contains(resolvedPath)) {
                    spinePaths.add(resolvedPath)
                }
            }

            if (spinePaths.isNotEmpty()) {
                val remaining = availableHtmlKeys
                    .filterNot { spinePaths.contains(it) }
                    .sortedWith { a, b -> compareNaturalPaths(a, b) }
                return (spinePaths + remaining).distinct()
            }
        }
        return availableHtmlKeys.sortedWith { a, b -> compareNaturalPaths(a, b) }
    }

    private fun resolveRelativeZipPath(parentDir: String, relativeHref: String): String {
        val decodedHref = relativeHref
            .replace("%20", " ")
            .replace("%2c", ",", ignoreCase = true)
        val combined = if (parentDir.isBlank()) decodedHref else "$parentDir/$decodedHref"
        return normalizeZipPath(combined)
    }

    private fun normalizeZipPath(path: String): String {
        val segments = path.replace('\\', '/').split('/')
        val stack = ArrayDeque<String>()
        for (seg in segments) {
            when {
                seg.isEmpty() || seg == "." -> Unit
                seg == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(seg)
            }
        }
        return stack.joinToString("/").lowercase()
    }

    /**
     * Convierte un archivo de texto plano completo de un libro (`_djvu.txt`) en capítulos y párrafos
     * estructurados para el lector digital y para empaquetar un `.epub` completo con la obra íntegra.
     */
    fun parsePlainTextToChapters(rawText: String, bookTitle: String): List<BookChapterContent> {
        if (rawText.isBlank()) return emptyList()

        val cleanLines = rawText
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }

        val paragraphs = mutableListOf<String>()
        val currentParagraph = StringBuilder()

        fun flushCurrentParagraph() {
            val text = currentParagraph.toString().trim()
            if (text.length >= 2) {
                paragraphs.addAll(cleanOcrAndFormatParagraphs(text))
            }
            currentParagraph.clear()
        }

        for (line in cleanLines) {
            if (line.isBlank()) {
                flushCurrentParagraph()
            } else if (CHAPTER_HEADING_LINE_REGEX.matches(line)) {
                flushCurrentParagraph()
                paragraphs.add(line)
            } else {
                if (currentParagraph.isNotEmpty()) {
                    if (currentParagraph.endsWith("-")) {
                        currentParagraph.setLength(currentParagraph.length - 1)
                        currentParagraph.append(line)
                    } else {
                        currentParagraph.append(' ').append(line)
                    }
                } else {
                    currentParagraph.append(line)
                }
            }
        }
        flushCurrentParagraph()

        if (paragraphs.isEmpty()) return emptyList()

        val explicitChapters = mutableListOf<BookChapterContent>()
        var currentTitle = "$bookTitle · Parte 1"
        var currentChunk = mutableListOf<String>()

        for (p in paragraphs) {
            if (CHAPTER_HEADING_LINE_REGEX.matches(p)) {
                if (currentChunk.isNotEmpty()) {
                    explicitChapters.add(
                        BookChapterContent(
                            id = "txt_ch_${explicitChapters.size + 1}",
                            title = currentTitle,
                            paragraphs = currentChunk.toList()
                        )
                    )
                    currentChunk = mutableListOf()
                }
                currentTitle = p
            } else {
                currentChunk.add(p)
                if (currentChunk.size >= 24) {
                    explicitChapters.add(
                        BookChapterContent(
                            id = "txt_ch_${explicitChapters.size + 1}",
                            title = currentTitle,
                            paragraphs = currentChunk.toList()
                        )
                    )
                    currentChunk = mutableListOf()
                    currentTitle = "$bookTitle · Parte ${explicitChapters.size + 1}"
                }
            }
        }
        if (currentChunk.isNotEmpty()) {
            explicitChapters.add(
                BookChapterContent(
                    id = "txt_ch_${explicitChapters.size + 1}",
                    title = currentTitle,
                    paragraphs = currentChunk.toList()
                )
            )
        }

        return explicitChapters
    }

    private fun splitLongParagraph(paragraph: String, maxChars: Int = 460): List<String> {
        val trimmed = paragraph.trim()
        if (trimmed.length <= maxChars || isImageParagraph(trimmed)) return listOf(trimmed)

        val sentences = trimmed.split(Regex("(?<=[.!?»])\\s+"))
        val result = mutableListOf<String>()
        val current = StringBuilder()

        for (sentence in sentences) {
            if (current.length + sentence.length + 1 <= maxChars) {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            } else {
                if (current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                }
                if (sentence.length > maxChars) {
                    sentence.chunked(maxChars).forEach { result.add(it) }
                } else {
                    current.append(sentence)
                }
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    private fun compareNaturalPaths(a: String, b: String): Int {
        val partsA = NATURAL_NUMBER_CHUNK_REGEX.findAll(a).map { it.value }.toList()
        val partsB = NATURAL_NUMBER_CHUNK_REGEX.findAll(b).map { it.value }.toList()
        val limit = minOf(partsA.size, partsB.size)
        for (i in 0 until limit) {
            val chunkA = partsA[i]
            val chunkB = partsB[i]
            val numA = chunkA.toLongOrNull()
            val numB = chunkB.toLongOrNull()
            val cmp = if (numA != null && numB != null) {
                numA.compareTo(numB)
            } else {
                chunkA.compareTo(chunkB, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return partsA.size.compareTo(partsB.size)
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
