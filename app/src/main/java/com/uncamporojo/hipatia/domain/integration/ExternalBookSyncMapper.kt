package com.uncamporojo.hipatia.domain.integration

import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserBookRatingUiModel
import kotlin.math.roundToInt

/**
 * Motor puro de importación/exportación para plataformas literarias externas (Mistbook, Goodreads,
 * The StoryGraph y CSV/JSON portables) sin dependencias de Android ni de red.
 */
object ExternalBookSyncMapper {

    fun parseAndPreview(
        rawContent: String,
        existingRatings: List<UserBookRatingUiModel>,
        existingLists: List<UserBookListUiModel>,
        existingReadBooks: List<BookUiModel>,
        platform: ExternalBookPlatform = ExternalBookPlatform.MISTBOOK
    ): ExternalImportPreview {
        val clean = rawContent.removePrefix("\uFEFF").trim()
        if (clean.isEmpty()) {
            return ExternalImportPreview(
                detectedFormat = "Vacío",
                totalParsed = 0,
                newEntries = emptyList(),
                duplicateEntries = emptyList(),
                skippedInvalidRows = 0
            )
        }

        val (format, parsed, skipped) = if (clean.startsWith("[") || clean.startsWith("{")) {
            val (entries, invalid) = parseJson(clean, platform)
            Triple("JSON", entries, invalid)
        } else {
            val (entries, invalid) = parseCsv(clean, platform)
            Triple("CSV", entries, invalid)
        }

        val existingKeys = buildSet {
            existingRatings.forEach { add(it.ratingKey) }
            existingLists.flatMap { it.items }.forEach { add(it.ratingKey) }
            existingReadBooks.forEach { add(BookRatingKey.from(it.md5Hash, it.title, it.author)) }
        }

        val seenInImport = hashSetOf<String>()
        val newEntries = mutableListOf<ExternalBookEntry>()
        val duplicateEntries = mutableListOf<ExternalBookEntry>()

        parsed.forEach { entry ->
            val key = BookRatingKey.from("", entry.title, entry.author)
            if (!seenInImport.add(key)) return@forEach
            if (key in existingKeys) {
                duplicateEntries += entry
            } else {
                newEntries += entry
            }
        }

        return ExternalImportPreview(
            detectedFormat = format,
            totalParsed = newEntries.size + duplicateEntries.size,
            newEntries = newEntries,
            duplicateEntries = duplicateEntries,
            skippedInvalidRows = skipped
        )
    }

    fun exportToCsv(
        ratings: List<UserBookRatingUiModel>,
        lists: List<UserBookListUiModel>,
        readBooks: List<BookUiModel>
    ): String {
        val rows = linkedMapOf<String, ExternalBookEntry>()

        readBooks.forEach { book ->
            val key = BookRatingKey.from(book.md5Hash, book.title, book.author)
            rows[key] = ExternalBookEntry(
                title = book.title,
                author = book.author,
                status = ExternalReadingStatus.READ,
                rating = book.userRating
            )
        }

        lists.forEach { list ->
            val inferredStatus = if (list.isDefaultFutureReads) {
                ExternalReadingStatus.TO_READ
            } else {
                ExternalReadingStatus.READ
            }
            list.items.forEach { item ->
                val existing = rows[item.ratingKey]
                if (existing == null) {
                    rows[item.ratingKey] = ExternalBookEntry(
                        title = item.title,
                        author = item.author,
                        status = inferredStatus,
                        shelfOrList = list.name
                    )
                } else if (existing.shelfOrList.isBlank()) {
                    rows[item.ratingKey] = existing.copy(shelfOrList = list.name)
                }
            }
        }

        ratings.forEach { rating ->
            val existing = rows[rating.ratingKey]
            rows[rating.ratingKey] = if (existing == null) {
                ExternalBookEntry(
                    title = rating.title,
                    author = rating.author,
                    status = ExternalReadingStatus.READ,
                    rating = rating.rating,
                    reviewNote = rating.reviewNote
                )
            } else {
                existing.copy(
                    rating = rating.rating,
                    reviewNote = rating.reviewNote.ifBlank { existing.reviewNote }
                )
            }
        }

        val sb = StringBuilder()
        sb.appendLine("Title,Author,ISBN,Status,My Rating,My Review,Bookshelves")
        rows.values.forEach { entry ->
            sb.append(csvEscape(entry.title)).append(',')
            sb.append(csvEscape(entry.author)).append(',')
            sb.append(csvEscape(entry.isbn)).append(',')
            sb.append(csvEscape(entry.status.wireName)).append(',')
            sb.append(entry.rating?.let { formatRating(it) } ?: "").append(',')
            sb.append(csvEscape(entry.reviewNote)).append(',')
            sb.appendLine(csvEscape(entry.shelfOrList))
        }
        return sb.toString()
    }

    fun exportToJson(
        ratings: List<UserBookRatingUiModel>,
        lists: List<UserBookListUiModel>,
        readBooks: List<BookUiModel>
    ): String {
        val entries = parseCsv(exportToCsv(ratings, lists, readBooks), ExternalBookPlatform.MISTBOOK).first
        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"source\": \"Hipatia\",")
        sb.appendLine("  \"compatibleWith\": [\"Mistbook\", \"Goodreads\", \"The StoryGraph\"],")
        sb.appendLine("  \"books\": [")
        entries.forEachIndexed { index, entry ->
            val comma = if (index < entries.lastIndex) "," else ""
            sb.append("    {")
            sb.append("\"title\": ").append(jsonString(entry.title)).append(", ")
            sb.append("\"author\": ").append(jsonString(entry.author)).append(", ")
            sb.append("\"isbn\": ").append(jsonString(entry.isbn)).append(", ")
            sb.append("\"status\": ").append(jsonString(entry.status.wireName)).append(", ")
            sb.append("\"rating\": ").append(entry.rating?.let { formatRating(it) } ?: "null").append(", ")
            sb.append("\"review\": ").append(jsonString(entry.reviewNote)).append(", ")
            sb.append("\"shelf\": ").append(jsonString(entry.shelfOrList))
            sb.appendLine("}$comma")
        }
        sb.appendLine("  ]")
        sb.append("}")
        return sb.toString()
    }

    internal fun parseCsv(
        raw: String,
        platform: ExternalBookPlatform
    ): Pair<List<ExternalBookEntry>, Int> {
        val records = splitCsvRecords(raw)
        if (records.size < 2) return emptyList<ExternalBookEntry>() to 0

        val headerLine = records.first()
        val delimiter = detectDelimiter(headerLine)
        val headers = parseCsvRow(headerLine, delimiter).map { it.trim().lowercase() }

        val titleIdx = findColumnIndex(headers, "title", "título", "titulo", "book", "book title", "nombre")
        val authorIdx = findColumnIndex(headers, "author", "autor", "authors", "author l-f")
        val isbnIdx = findColumnIndex(headers, "isbn13", "isbn", "isbn/uid")
        val statusIdx = findColumnIndex(headers, "status", "estado", "exclusive shelf", "read status", "reading status")
        val ratingIdx = findColumnIndex(headers, "my rating", "rating", "star rating", "valoración", "valoracion", "puntuación")
        val reviewIdx = findColumnIndex(headers, "my review", "review", "reseña", "resena", "notes", "notas", "review/thoughts")
        val shelfIdx = findColumnIndex(headers, "bookshelves", "shelf", "shelves", "lista", "listas", "tags")

        if (titleIdx < 0) return emptyList<ExternalBookEntry>() to records.size - 1

        val result = mutableListOf<ExternalBookEntry>()
        var skipped = 0
        for (i in 1 until records.size) {
            val cols = parseCsvRow(records[i], delimiter)
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isEmpty()) {
                skipped++
                continue
            }
            val author = cols.getOrNull(authorIdx)?.trim().orEmpty().ifBlank { "Autor desconocido" }
            val isbn = cols.getOrNull(isbnIdx)?.trim().orEmpty().replace("=", "").replace("\"", "")
            val status = ExternalReadingStatus.fromRaw(cols.getOrNull(statusIdx))
            val rating = normalizeHalfStar(cols.getOrNull(ratingIdx))
            val review = cols.getOrNull(reviewIdx)?.trim().orEmpty()
            val shelf = cols.getOrNull(shelfIdx)?.trim().orEmpty()
                .split(',', ';')
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()

            result += ExternalBookEntry(
                title = title.take(300),
                author = author.take(200),
                isbn = isbn.take(32),
                status = status,
                rating = rating,
                reviewNote = review.take(1000),
                shelfOrList = shelf.take(60),
                sourcePlatform = platform
            )
        }
        return result to skipped
    }

    internal fun parseJson(
        raw: String,
        platform: ExternalBookPlatform
    ): Pair<List<ExternalBookEntry>, Int> {
        val objects = extractJsonObjects(raw)
        if (objects.isEmpty()) return emptyList<ExternalBookEntry>() to 0

        val result = mutableListOf<ExternalBookEntry>()
        var skipped = 0
        objects.forEach { map ->
            val title = findJsonField(map, "title", "titulo", "título", "book", "name").orEmpty().trim()
            if (title.isEmpty()) {
                skipped++
                return@forEach
            }
            val author = findJsonField(map, "author", "autor", "authors")
                .orEmpty()
                .trim()
                .ifBlank { "Autor desconocido" }
            val isbn = findJsonField(map, "isbn13", "isbn").orEmpty().trim()
            val status = ExternalReadingStatus.fromRaw(findJsonField(map, "status", "estado", "readingStatus", "shelf"))
            val rating = normalizeHalfStar(findJsonField(map, "rating", "myRating", "stars", "valoracion"))
            val review = findJsonField(map, "review", "myReview", "notes", "resena", "reseña", "note").orEmpty().trim()
            val shelf = findJsonField(map, "shelf", "list", "bookshelf", "lista").orEmpty().trim()

            result += ExternalBookEntry(
                title = title.take(300),
                author = author.take(200),
                isbn = isbn.take(32),
                status = status,
                rating = rating,
                reviewNote = review.take(1000),
                shelfOrList = shelf.take(60),
                sourcePlatform = platform
            )
        }
        return result to skipped
    }

    private fun normalizeHalfStar(raw: String?): Float? {
        val value = raw?.trim()?.replace(',', '.')?.toFloatOrNull() ?: return null
        if (value <= 0f) return null
        val clamped = value.coerceIn(0.5f, 5.0f)
        return ((clamped * 2f).roundToInt() / 2f)
    }

    private fun formatRating(rating: Float): String {
        return if (rating % 1f == 0f) rating.toInt().toString() else rating.toString()
    }

    private fun findColumnIndex(headers: List<String>, vararg aliases: String): Int {
        aliases.forEach { alias ->
            val idx = headers.indexOfFirst { it == alias }
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun detectDelimiter(header: String): Char {
        var inQuotes = false
        var commas = 0
        var semis = 0
        header.forEach { ch ->
            when (ch) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) commas++
                ';' -> if (!inQuotes) semis++
            }
        }
        return if (semis > commas) ';' else ','
    }

    private fun splitCsvRecords(raw: String): List<String> {
        val records = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    current.append(ch)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < raw.length && raw[i + 1] == '\n') i++
                    val line = current.toString()
                    if (line.isNotBlank()) records += line
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        val tail = current.toString()
        if (tail.isNotBlank()) records += tail
        return records
    }

    private fun parseCsvRow(row: String, delimiter: Char): List<String> {
        val cols = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < row.length) {
            val ch = row[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < row.length && row[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    cols += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        cols += current.toString()
        return cols
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r", " ")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }

    private fun jsonString(value: String): String {
        val escaped = buildString(value.length + 8) {
            append('"')
            value.forEach { ch ->
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
            append('"')
        }
        return escaped
    }

    private fun findJsonField(map: Map<String, String>, vararg keys: String): String? {
        keys.forEach { key ->
            val match = map.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
            if (match != null && match != "null") return match
        }
        return null
    }

    private fun extractJsonObjects(raw: String): List<Map<String, String>> {
        val objects = mutableListOf<Map<String, String>>()
        var i = 0
        var depth = 0
        var inQuotes = false
        var escaped = false
        var objStart = -1
        var targetDepth = -1

        while (i < raw.length) {
            val ch = raw[i]
            if (inQuotes) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inQuotes = false
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    '{' -> {
                        depth++
                        if (targetDepth == -1) {
                            // If top-level is an array `[ { ... } ]`, objects are at depth 1.
                            // If top-level is `{ "books": [ { ... } ] }`, leaf book objects are at depth 2.
                            val trimmed = raw.trimStart()
                            targetDepth = if (trimmed.startsWith("[")) 1 else 2
                        }
                        if (depth == targetDepth) {
                            objStart = i
                        }
                    }
                    '}' -> {
                        if (depth == targetDepth && objStart >= 0) {
                            val snippet = raw.substring(objStart, i + 1)
                            val parsed = parseFlatJsonObject(snippet)
                            if (parsed.isNotEmpty()) objects += parsed
                            objStart = -1
                        }
                        depth--
                    }
                }
            }
            i++
        }
        // Fallback if top-level was a single flat book object
        if (objects.isEmpty() && raw.trimStart().startsWith("{")) {
            val single = parseFlatJsonObject(raw)
            if (single.containsKey("title") || single.containsKey("titulo") || single.containsKey("título")) {
                objects += single
            }
        }
        return objects
    }

    private fun parseFlatJsonObject(obj: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var i = 0
        fun skipWs() {
            while (i < obj.length && obj[i].isWhitespace()) i++
        }
        fun readQuoted(): String? {
            if (i >= obj.length || obj[i] != '"') return null
            i++
            val sb = StringBuilder()
            while (i < obj.length) {
                val ch = obj[i++]
                when {
                    ch == '\\' && i < obj.length -> {
                        val esc = obj[i++]
                        when (esc) {
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            '"', '\\', '/' -> sb.append(esc)
                            else -> sb.append(esc)
                        }
                    }
                    ch == '"' -> return sb.toString()
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        skipWs()
        if (i >= obj.length || obj[i] != '{') return result
        i++
        while (i < obj.length) {
            skipWs()
            if (i >= obj.length || obj[i] == '}') break
            if (obj[i] == ',') {
                i++
                continue
            }
            val key = readQuoted() ?: break
            skipWs()
            if (i >= obj.length || obj[i] != ':') break
            i++
            skipWs()
            if (i >= obj.length) break
            val value = when (obj[i]) {
                '"' -> readQuoted().orEmpty()
                '{', '[' -> {
                    var nested = 0
                    var inQ = false
                    var esc = false
                    while (i < obj.length) {
                        val c = obj[i++]
                        if (inQ) {
                            if (esc) esc = false
                            else if (c == '\\') esc = true
                            else if (c == '"') inQ = false
                        } else {
                            if (c == '"') inQ = true
                            else if (c == '{' || c == '[') nested++
                            else if (c == '}' || c == ']') {
                                nested--
                                if (nested <= 0) break
                            }
                        }
                    }
                    ""
                }
                else -> {
                    val start = i
                    while (i < obj.length && obj[i] != ',' && obj[i] != '}') i++
                    obj.substring(start, i).trim()
                }
            }
            result[key] = value
        }
        return result
    }
}
