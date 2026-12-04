package com.uncamporojo.hipatia.domain.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileBadgesEngineTest {

    @Test
    fun evaluate_withZeroStats_returnsAllSevenBadgesLockedWithNonBlankCopy() {
        val badges = ProfileBadgesEngine.evaluate(
            booksReadCount = 0,
            ratingsCount = 0,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        )

        assertEquals(18, HipatiaBadgeId.entries.size)
        assertEquals(HipatiaBadgeId.entries.size, badges.size)
        assertEquals(HipatiaBadgeId.entries, badges.map { it.id })
        badges.forEach { badge ->
            assertFalse("Expected ${badge.id} to be locked", badge.unlocked)
            assertTrue("Expected non-blank title for ${badge.id}", badge.title.isNotBlank())
            assertTrue("Expected non-blank description for ${badge.id}", badge.description.isNotBlank())
        }
    }

    @Test
    fun evaluate_booksReadThresholds_unlockFirstBookAndReader5() {
        val oneBook = ProfileBadgesEngine.evaluate(
            booksReadCount = 1,
            ratingsCount = 0,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        ).associateBy { it.id }
        assertTrue(oneBook.getValue(HipatiaBadgeId.FIRST_BOOK).unlocked)
        assertFalse(oneBook.getValue(HipatiaBadgeId.READER_5).unlocked)

        val fourBooks = ProfileBadgesEngine.evaluate(
            booksReadCount = 4,
            ratingsCount = 0,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        ).associateBy { it.id }
        assertTrue(fourBooks.getValue(HipatiaBadgeId.FIRST_BOOK).unlocked)
        assertFalse(fourBooks.getValue(HipatiaBadgeId.READER_5).unlocked)

        val fiveBooks = ProfileBadgesEngine.evaluate(
            booksReadCount = 5,
            ratingsCount = 0,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        ).associateBy { it.id }
        assertTrue(fiveBooks.getValue(HipatiaBadgeId.FIRST_BOOK).unlocked)
        assertTrue(fiveBooks.getValue(HipatiaBadgeId.READER_5).unlocked)
    }

    @Test
    fun evaluate_ratingsThresholds_unlockCritic5AndCritic15() {
        val fourRatings = ProfileBadgesEngine.evaluate(
            booksReadCount = 0,
            ratingsCount = 4,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        ).associateBy { it.id }
        assertFalse(fourRatings.getValue(HipatiaBadgeId.CRITIC_5).unlocked)
        assertFalse(fourRatings.getValue(HipatiaBadgeId.CRITIC_15).unlocked)

        val fiveRatings = ProfileBadgesEngine.evaluate(
            booksReadCount = 0,
            ratingsCount = 5,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        ).associateBy { it.id }
        assertTrue(fiveRatings.getValue(HipatiaBadgeId.CRITIC_5).unlocked)
        assertFalse(fiveRatings.getValue(HipatiaBadgeId.CRITIC_15).unlocked)

        val fourteenRatings = ProfileBadgesEngine.evaluate(
            booksReadCount = 0,
            ratingsCount = 14,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        ).associateBy { it.id }
        assertTrue(fourteenRatings.getValue(HipatiaBadgeId.CRITIC_5).unlocked)
        assertFalse(fourteenRatings.getValue(HipatiaBadgeId.CRITIC_15).unlocked)

        val fifteenRatings = ProfileBadgesEngine.evaluate(
            booksReadCount = 0,
            ratingsCount = 15,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        ).associateBy { it.id }
        assertTrue(fifteenRatings.getValue(HipatiaBadgeId.CRITIC_5).unlocked)
        assertTrue(fifteenRatings.getValue(HipatiaBadgeId.CRITIC_15).unlocked)
    }

    @Test
    fun evaluate_clubFounderThoughtSharerAndListCurator_unlockIndividually() {
        val badges = ProfileBadgesEngine.evaluate(
            booksReadCount = 0,
            ratingsCount = 0,
            thoughtsSharedCount = 1,
            listsCount = 1,
            isClubAdminInAny = true
        ).associateBy { it.id }

        assertTrue(badges.getValue(HipatiaBadgeId.CLUB_FOUNDER).unlocked)
        assertTrue(badges.getValue(HipatiaBadgeId.THOUGHT_SHARER).unlocked)
        assertTrue(badges.getValue(HipatiaBadgeId.LIST_CURATOR).unlocked)
        assertFalse(badges.getValue(HipatiaBadgeId.FIRST_BOOK).unlocked)
        assertFalse(badges.getValue(HipatiaBadgeId.READER_5).unlocked)
        assertFalse(badges.getValue(HipatiaBadgeId.CRITIC_5).unlocked)
        assertFalse(badges.getValue(HipatiaBadgeId.CRITIC_15).unlocked)
    }

    @Test
    fun evaluate_negativeCounts_keepAllLocked() {
        val badges = ProfileBadgesEngine.evaluate(
            booksReadCount = -1,
            ratingsCount = -5,
            thoughtsSharedCount = -2,
            listsCount = -3,
            isClubAdminInAny = false
        )
        assertTrue(badges.none { it.unlocked })
    }
}
