package com.uncamporojo.hipatia.domain.club

import com.uncamporojo.hipatia.ui.model.ClubRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClubDomainRulesTest {

    @Test
    fun evaluateLeaveAction_handlesLastMemberSoleAdminAndMultiAdmin() {
        assertEquals(
            LeaveClubPolicy.DELETE_LAST_MEMBER,
            ClubDomainRules.evaluateLeaveAction(memberCount = 1, currentRole = ClubRole.ADMIN, adminCount = 1)
        )
        assertEquals(
            LeaveClubPolicy.DELETE_LAST_MEMBER,
            ClubDomainRules.evaluateLeaveAction(memberCount = 0, currentRole = ClubRole.ADMIN, adminCount = 1)
        )
        assertEquals(
            LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN,
            ClubDomainRules.evaluateLeaveAction(memberCount = 3, currentRole = ClubRole.ADMIN, adminCount = 1)
        )
        assertEquals(
            LeaveClubPolicy.ALLOW_LEAVE,
            ClubDomainRules.evaluateLeaveAction(memberCount = 3, currentRole = ClubRole.ADMIN, adminCount = 2)
        )
        assertEquals(
            LeaveClubPolicy.ALLOW_LEAVE,
            ClubDomainRules.evaluateLeaveAction(memberCount = 3, currentRole = ClubRole.MEMBER, adminCount = 1)
        )
    }

    @Test
    fun evaluateLeaveAction_handlesOwnerTransferAndLastMemberPolicies() {
        assertEquals(
            LeaveClubPolicy.DELETE_LAST_MEMBER,
            ClubDomainRules.evaluateLeaveAction(
                memberCount = 1,
                currentRole = ClubRole.ADMIN,
                adminCount = 1,
                isOwner = true
            )
        )
        assertEquals(
            LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN,
            ClubDomainRules.evaluateLeaveAction(
                memberCount = 3,
                currentRole = ClubRole.ADMIN,
                adminCount = 1,
                isOwner = true
            )
        )
        assertEquals(
            LeaveClubPolicy.REQUIRE_TRANSFER_OWNERSHIP,
            ClubDomainRules.evaluateLeaveAction(
                memberCount = 3,
                currentRole = ClubRole.ADMIN,
                adminCount = 2,
                isOwner = true
            )
        )
        assertEquals(
            LeaveClubPolicy.ALLOW_LEAVE,
            ClubDomainRules.evaluateLeaveAction(
                memberCount = 3,
                currentRole = ClubRole.ADMIN,
                adminCount = 2,
                isOwner = false
            )
        )
    }

    @Test
    fun canTransferOwnership_allowsOnlyOwnerTargetingAnotherAdmin() {
        assertTrue(
            ClubDomainRules.canTransferOwnership(
                actorUid = "owner-1",
                ownerUid = "owner-1",
                targetUid = "admin-2",
                targetRole = ClubRole.ADMIN
            )
        )
        assertFalse(
            ClubDomainRules.canTransferOwnership(
                actorUid = "admin-2",
                ownerUid = "owner-1",
                targetUid = "admin-3",
                targetRole = ClubRole.ADMIN
            )
        )
        assertFalse(
            ClubDomainRules.canTransferOwnership(
                actorUid = "owner-1",
                ownerUid = "owner-1",
                targetUid = "owner-1",
                targetRole = ClubRole.ADMIN
            )
        )
        assertFalse(
            ClubDomainRules.canTransferOwnership(
                actorUid = "owner-1",
                ownerUid = "owner-1",
                targetUid = "sup-1",
                targetRole = ClubRole.SUPERVISOR
            )
        )
        assertFalse(
            ClubDomainRules.canTransferOwnership(
                actorUid = "owner-1",
                ownerUid = "owner-1",
                targetUid = "member-1",
                targetRole = ClubRole.MEMBER
            )
        )
        assertFalse(
            ClubDomainRules.canTransferOwnership(
                actorUid = "",
                ownerUid = "",
                targetUid = "admin-2",
                targetRole = ClubRole.ADMIN
            )
        )
    }

    @Test
    fun canManageMemberRole_allowsOnlyAdminAndProtectsOwnerAndSelf() {
        assertFalse(
            ClubDomainRules.canManageMemberRole(
                actorRole = ClubRole.ADMIN,
                actorUid = "admin-2",
                targetUid = "owner-1",
                targetRole = ClubRole.ADMIN,
                ownerUid = "owner-1"
            )
        )
        assertFalse(
            ClubDomainRules.canManageMemberRole(
                actorRole = ClubRole.ADMIN,
                actorUid = "admin-2",
                targetUid = "admin-2",
                targetRole = ClubRole.ADMIN,
                ownerUid = "owner-1"
            )
        )
        assertFalse(
            ClubDomainRules.canManageMemberRole(
                actorRole = ClubRole.SUPERVISOR,
                actorUid = "sup-1",
                targetUid = "member-1",
                targetRole = ClubRole.MEMBER,
                ownerUid = "owner-1"
            )
        )
        assertFalse(
            ClubDomainRules.canManageMemberRole(
                actorRole = ClubRole.SUPERVISOR,
                actorUid = "sup-1",
                targetUid = "sup-2",
                targetRole = ClubRole.SUPERVISOR,
                ownerUid = "owner-1"
            )
        )
        assertFalse(
            ClubDomainRules.canManageMemberRole(
                actorRole = ClubRole.MEMBER,
                actorUid = "member-1",
                targetUid = "member-2",
                targetRole = ClubRole.MEMBER,
                ownerUid = "owner-1"
            )
        )
        assertTrue(
            ClubDomainRules.canManageMemberRole(
                actorRole = ClubRole.ADMIN,
                actorUid = "admin-2",
                targetUid = "member-1",
                targetRole = ClubRole.MEMBER,
                ownerUid = "owner-1"
            )
        )
    }

    @Test
    fun canRemoveMember_enforcesHierarchyProtectsOwnerAndBlocksSelf() {
        assertFalse(
            ClubDomainRules.canRemoveMember(
                actorRole = ClubRole.ADMIN,
                actorUid = "admin-2",
                targetUid = "owner-1",
                targetRole = ClubRole.ADMIN,
                ownerUid = "owner-1"
            )
        )
        assertFalse(
            ClubDomainRules.canRemoveMember(
                actorRole = ClubRole.ADMIN,
                actorUid = "admin-2",
                targetUid = "admin-2",
                targetRole = ClubRole.ADMIN,
                ownerUid = "owner-1"
            )
        )
        assertFalse(
            ClubDomainRules.canRemoveMember(
                actorRole = ClubRole.SUPERVISOR,
                actorUid = "sup-1",
                targetUid = "admin-2",
                targetRole = ClubRole.ADMIN,
                ownerUid = "owner-1"
            )
        )
        assertFalse(
            ClubDomainRules.canRemoveMember(
                actorRole = ClubRole.SUPERVISOR,
                actorUid = "sup-1",
                targetUid = "sup-2",
                targetRole = ClubRole.SUPERVISOR,
                ownerUid = "owner-1"
            )
        )
        assertTrue(
            ClubDomainRules.canRemoveMember(
                actorRole = ClubRole.SUPERVISOR,
                actorUid = "sup-1",
                targetUid = "member-1",
                targetRole = ClubRole.MEMBER,
                ownerUid = "owner-1"
            )
        )
        assertTrue(
            ClubDomainRules.canRemoveMember(
                actorRole = ClubRole.ADMIN,
                actorUid = "owner-1",
                targetUid = "sup-1",
                targetRole = ClubRole.SUPERVISOR,
                ownerUid = "owner-1"
            )
        )
    }

    @Test
    fun canProposeBook_rejectsClosedPollDuplicatesAndThirdProposalBySameUser() {
        val existing = listOf(
            PollProposalEntry(optionId = "opt-1", ratingKey = "md5_111", proposedByUid = "uid-a"),
            PollProposalEntry(optionId = "opt-2", ratingKey = "md5_222", proposedByUid = "uid-a"),
            PollProposalEntry(optionId = "opt-3", ratingKey = "bk_333", proposedByUid = "uid-b")
        )

        assertEquals(
            ProposalValidationResult.POLL_CLOSED,
            ClubDomainRules.canProposeBook(existing, "uid-b", "bk_444", isPollOpen = false)
        )
        assertEquals(
            ProposalValidationResult.DUPLICATE_BOOK,
            ClubDomainRules.canProposeBook(existing, "uid-b", "bk_333", isPollOpen = true)
        )
        assertEquals(
            ProposalValidationResult.MAX_PROPOSALS_REACHED,
            ClubDomainRules.canProposeBook(existing, "uid-a", "bk_444", isPollOpen = true)
        )
        assertEquals(
            ProposalValidationResult.ALLOWED,
            ClubDomainRules.canProposeBook(existing, "uid-b", "bk_444", isPollOpen = true)
        )
    }

    @Test
    fun normalizeHalfStarRating_roundsToHalfStepsWithinValidRange() {
        assertEquals(3.5f, ClubDomainRules.normalizeHalfStarRating(3.7f), 0.001f)
        assertEquals(4.0f, ClubDomainRules.normalizeHalfStarRating(3.8f), 0.001f)
        assertEquals(0.5f, ClubDomainRules.normalizeHalfStarRating(0.1f), 0.001f)
        assertEquals(0.5f, ClubDomainRules.normalizeHalfStarRating(-3.0f), 0.001f)
        assertEquals(5.0f, ClubDomainRules.normalizeHalfStarRating(5.9f), 0.001f)
        assertEquals(0.5f, ClubDomainRules.normalizeHalfStarRating(Float.NaN), 0.001f)
    }

    @Test
    fun evaluatePollVoteToggle_enforcesMax2VotesMax1OwnAndAllowsRemoval() {
        val options = listOf(
            PollProposalEntry("opt-own-1", "bk_1", "uid-a"),
            PollProposalEntry("opt-own-2", "bk_2", "uid-a"),
            PollProposalEntry("opt-other-1", "bk_3", "uid-b"),
            PollProposalEntry("opt-other-2", "bk_4", "uid-c")
        )

        assertEquals(
            PollVoteValidationResult.ALLOWED_ADD,
            ClubDomainRules.evaluatePollVoteToggle(emptyList(), "opt-own-1", options, "uid-a", true)
        )
        assertEquals(
            PollVoteValidationResult.MAX_OWN_PROPOSAL_VOTES_REACHED,
            ClubDomainRules.evaluatePollVoteToggle(listOf("opt-own-1"), "opt-own-2", options, "uid-a", true)
        )
        assertEquals(
            PollVoteValidationResult.ALLOWED_ADD,
            ClubDomainRules.evaluatePollVoteToggle(listOf("opt-own-1"), "opt-other-1", options, "uid-a", true)
        )
        assertEquals(
            PollVoteValidationResult.MAX_VOTES_REACHED,
            ClubDomainRules.evaluatePollVoteToggle(listOf("opt-own-1", "opt-other-1"), "opt-other-2", options, "uid-a", true)
        )
        assertEquals(
            PollVoteValidationResult.ALLOWED_REMOVE,
            ClubDomainRules.evaluatePollVoteToggle(listOf("opt-own-1", "opt-other-1"), "opt-own-1", options, "uid-a", true)
        )
        assertEquals(
            listOf("opt-other-1"),
            ClubDomainRules.applyPollVoteToggle(listOf("opt-own-1", "opt-other-1"), "opt-own-1")
        )
    }
}
