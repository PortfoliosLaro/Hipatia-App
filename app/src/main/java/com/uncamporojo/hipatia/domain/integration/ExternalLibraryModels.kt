package com.uncamporojo.hipatia.domain.integration

enum class ExternalBookPlatform(val displayName: String) {
    MISTBOOK("Mistbook"),
    GOODREADS("Goodreads"),
    STORYGRAPH("The StoryGraph"),
    GENERIC("CSV / JSON")
}

enum class ExternalReadingStatus(val label: String, val wireName: String) {
    READ("Leído", "read"),
    READING("Leyendo", "reading"),
    TO_READ("Pendiente", "to-read"),
    DNF("Abandonado", "dnf");

    companion object {
        fun fromRaw(raw: String?): ExternalReadingStatus {
            val clean = raw.orEmpty().trim().lowercase()
            return when {
                clean in setOf("read", "leido", "leído", "finished", "completed", "completado") -> READ
                clean in setOf("currently-reading", "currently reading", "reading", "leyendo", "en curso") -> READING
                clean in setOf("dnf", "did-not-finish", "abandoned", "abandonado") -> DNF
                else -> TO_READ
            }
        }
    }
}

data class ExternalBookEntry(
    val title: String,
    val author: String,
    val isbn: String = "",
    val status: ExternalReadingStatus = ExternalReadingStatus.TO_READ,
    val rating: Float? = null,
    val reviewNote: String = "",
    val shelfOrList: String = "",
    val sourcePlatform: ExternalBookPlatform = ExternalBookPlatform.MISTBOOK
)

data class ExternalImportPreview(
    val detectedFormat: String,
    val totalParsed: Int,
    val newEntries: List<ExternalBookEntry>,
    val duplicateEntries: List<ExternalBookEntry>,
    val skippedInvalidRows: Int
)
