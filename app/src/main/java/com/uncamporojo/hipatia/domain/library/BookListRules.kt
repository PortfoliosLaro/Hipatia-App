package com.uncamporojo.hipatia.domain.library

/**
 * Pure domain validation and normalization rules for book reviews and reading lists.
 */
object BookListRules {

    const val DEFAULT_FUTURE_READS_ID = "list_future_reads"
    const val MAX_REVIEW_NOTE_LENGTH = 1000
    const val MAX_LIST_NAME_LENGTH = 60
    const val MAX_LIST_ITEMS = 200

    fun normalizeReviewNote(raw: String): String =
        raw.trim().take(MAX_REVIEW_NOTE_LENGTH)

    fun normalizeListName(raw: String): String? =
        raw.trim().takeIf { it.isNotEmpty() }?.take(MAX_LIST_NAME_LENGTH)

    fun canDeleteList(isDefaultFutureReads: Boolean): Boolean =
        !isDefaultFutureReads
}
