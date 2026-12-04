package com.uncamporojo.hipatia.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualReadingProgressRulesTest {

    @Test
    fun resolveEffectiveTotalPages_prefersCatalogPagesOverReaderFallback() {
        assertEquals(320, ManualReadingProgressRules.resolveEffectiveTotalPages(bookPages = 320, readerTotalPages = 280))
        assertEquals(280, ManualReadingProgressRules.resolveEffectiveTotalPages(bookPages = 0, readerTotalPages = 280))
        assertEquals(0, ManualReadingProgressRules.resolveEffectiveTotalPages(bookPages = 0, readerTotalPages = 1))
    }

    @Test
    fun validateManualPage_rejectsNegativeZeroTotalAndExceedingMaxPages() {
        assertNotNull(ManualReadingProgressRules.validateManualPage(page = 10, totalPages = 0))
        assertNotNull(ManualReadingProgressRules.validateManualPage(page = -1, totalPages = 200))
        assertNotNull(ManualReadingProgressRules.validateManualPage(page = 201, totalPages = 200))

        assertNull(ManualReadingProgressRules.validateManualPage(page = 0, totalPages = 200))
        assertNull(ManualReadingProgressRules.validateManualPage(page = 1, totalPages = 200))
        assertNull(ManualReadingProgressRules.validateManualPage(page = 200, totalPages = 200))
    }

    @Test
    fun pageToFractionAndBack_areConsistentWithDisplayBadge() {
        assertEquals(0f, ManualReadingProgressRules.pageToProgressFraction(page = 0, totalPages = 300), 0.0001f)
        assertEquals(0.5f, ManualReadingProgressRules.pageToProgressFraction(page = 150, totalPages = 300), 0.0001f)
        assertEquals(1f, ManualReadingProgressRules.pageToProgressFraction(page = 300, totalPages = 300), 0.0001f)

        assertEquals(0, ManualReadingProgressRules.fractionToPage(progressFraction = 0f, totalPages = 300))
        assertEquals(150, ManualReadingProgressRules.fractionToPage(progressFraction = 0.5f, totalPages = 300))
        assertEquals(300, ManualReadingProgressRules.fractionToPage(progressFraction = 1f, totalPages = 300))
    }

    @Test
    fun isRemoteStateNewer_usesTimestampsAndAllowsBackwardCorrections() {
        // Remote has newer timestamp even with lower progress (user corrected page backwards)
        assertTrue(
            ManualReadingProgressRules.isRemoteStateNewer(
                localUpdatedAtMs = 1_000L,
                localFraction = 0.80f,
                remoteUpdatedAtMs = 2_000L,
                remoteFraction = 0.25f
            )
        )
        // Local has newer timestamp even with lower progress (local correction must not be overwritten)
        assertFalse(
            ManualReadingProgressRules.isRemoteStateNewer(
                localUpdatedAtMs = 3_000L,
                localFraction = 0.10f,
                remoteUpdatedAtMs = 2_000L,
                remoteFraction = 0.70f
            )
        )
        // Legacy records without timestamps fall back to higher progress
        assertTrue(
            ManualReadingProgressRules.isRemoteStateNewer(
                localUpdatedAtMs = 0L,
                localFraction = 0.20f,
                remoteUpdatedAtMs = 0L,
                remoteFraction = 0.60f
            )
        )
        assertFalse(
            ManualReadingProgressRules.isRemoteStateNewer(
                localUpdatedAtMs = 0L,
                localFraction = 0.60f,
                remoteUpdatedAtMs = 0L,
                remoteFraction = 0.20f
            )
        )
    }
}
