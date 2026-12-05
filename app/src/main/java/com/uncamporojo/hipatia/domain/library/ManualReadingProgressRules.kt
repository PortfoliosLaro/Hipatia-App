package com.uncamporojo.hipatia.domain.library

import kotlin.math.roundToInt

/**
 * Pure domain validation, conversion and conflict-resolution rules for manual reading progress.
 */
object ManualReadingProgressRules {

    const val MAX_BOOK_PAGES = 1_000_000

    fun resolveEffectiveTotalPages(bookPages: Int, readerTotalPages: Int): Int =
        when {
            bookPages > 0 -> bookPages
            readerTotalPages > 1 -> readerTotalPages
            else -> 0
        }

    fun validateTotalPages(totalPages: Int): String? =
        when {
            totalPages <= 0 -> "Indica el total de páginas del libro (mayor que 0)."
            totalPages > MAX_BOOK_PAGES -> "El total de páginas no puede superar $MAX_BOOK_PAGES."
            else -> null
        }

    fun validateManualPage(page: Int, totalPages: Int): String? =
        when {
            totalPages <= 0 -> "Indica el total de páginas del libro para calcular el porcentaje."
            page < 0 -> "La página no puede ser negativa."
            page > totalPages -> "No puedes registrar una página mayor que el total del libro ($totalPages)."
            else -> null
        }

    fun pageToProgressFraction(page: Int, totalPages: Int): Float {
        if (totalPages <= 0 || page <= 0) return 0f
        return (page.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
    }

    fun fractionToPage(progressFraction: Float, totalPages: Int): Int {
        if (totalPages <= 0) return 0
        val safeFraction = progressFraction.coerceIn(0f, 1f)
        if (safeFraction <= 0f) return 0
        return (safeFraction * totalPages).roundToInt().coerceIn(1, totalPages)
    }

    /**
     * Resolves whether a remote reading state should supersede the local one using
     * Last-Write-Wins timestamps when available, falling back to higher progress
     * only for legacy records without timestamps.
     */
    fun isRemoteStateNewer(
        localUpdatedAtMs: Long,
        localFraction: Float,
        remoteUpdatedAtMs: Long,
        remoteFraction: Float
    ): Boolean = when {
        localUpdatedAtMs > 0L && remoteUpdatedAtMs > 0L -> remoteUpdatedAtMs > localUpdatedAtMs
        remoteUpdatedAtMs > 0L -> true
        localUpdatedAtMs > 0L -> false
        else -> remoteFraction > localFraction
    }
}
