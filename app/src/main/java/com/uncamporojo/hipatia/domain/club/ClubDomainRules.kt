package com.uncamporojo.hipatia.domain.club

import com.uncamporojo.hipatia.ui.model.ClubRole
import kotlin.math.roundToInt

/**
 * Política aplicable cuando un miembro solicita abandonar el club actual.
 */
enum class LeaveClubPolicy {
    ALLOW_LEAVE,
    REQUIRE_SUCCESSOR_ADMIN,
    REQUIRE_TRANSFER_OWNERSHIP,
    DELETE_LAST_MEMBER
}

/**
 * Resultado de validar una propuesta de libro en una encuesta abierta.
 */
enum class ProposalValidationResult {
    ALLOWED,
    POLL_CLOSED,
    DUPLICATE_BOOK,
    MAX_PROPOSALS_REACHED
}

enum class PollVoteValidationResult {
    ALLOWED_ADD,
    ALLOWED_REMOVE,
    POLL_CLOSED,
    OPTION_NOT_FOUND,
    MAX_VOTES_REACHED,
    MAX_OWN_PROPOSAL_VOTES_REACHED
}

/**
 * Representación ligera de una opción propuesta en encuesta para reglas puras de dominio.
 */
data class PollProposalEntry(
    val optionId: String,
    val ratingKey: String,
    val proposedByUid: String
)

/**
 * Reglas puras de negocio para roles, salida de club, propuestas en encuestas y valoraciones.
 */
object ClubDomainRules {

    const val MAX_PROPOSALS_PER_USER = 2
    const val MAX_VOTES_PER_USER = 2
    const val MAX_OWN_PROPOSAL_VOTES_PER_USER = 1
    private const val MIN_RATING = 0.5f
    private const val MAX_RATING = 5.0f

    fun evaluateLeaveAction(
        memberCount: Int,
        currentRole: ClubRole?,
        adminCount: Int,
        isOwner: Boolean = false
    ): LeaveClubPolicy {
        return when {
            memberCount <= 1 -> LeaveClubPolicy.DELETE_LAST_MEMBER
            isOwner && adminCount < 2 -> LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN
            isOwner -> LeaveClubPolicy.REQUIRE_TRANSFER_OWNERSHIP
            !isOwner && currentRole == ClubRole.ADMIN && adminCount <= 1 -> LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN
            else -> LeaveClubPolicy.ALLOW_LEAVE
        }
    }

    fun canTransferOwnership(
        actorUid: String,
        ownerUid: String,
        targetUid: String,
        targetRole: ClubRole
    ): Boolean {
        if (actorUid.isBlank() || ownerUid.isBlank() || targetUid.isBlank()) return false
        return actorUid == ownerUid && targetUid != ownerUid && targetRole == ClubRole.ADMIN
    }

    fun canManageMemberRole(
        actorRole: ClubRole?,
        actorUid: String,
        targetUid: String,
        @Suppress("UNUSED_PARAMETER") targetRole: ClubRole,
        ownerUid: String
    ): Boolean {
        if (actorRole != ClubRole.ADMIN) return false
        if (actorUid.isBlank() || targetUid.isBlank()) return false
        if (targetUid == ownerUid || actorUid == targetUid) return false
        return true
    }

    fun canRemoveMember(
        actorRole: ClubRole?,
        actorUid: String,
        targetUid: String,
        targetRole: ClubRole,
        ownerUid: String
    ): Boolean {
        if (actorUid.isBlank() || targetUid.isBlank()) return false
        if (targetUid == ownerUid || actorUid == targetUid) return false
        return when (actorRole) {
            ClubRole.ADMIN -> true
            ClubRole.SUPERVISOR -> targetRole == ClubRole.MEMBER
            ClubRole.MEMBER, null -> false
        }
    }

    fun canProposeBook(
        existingOptions: List<PollProposalEntry>,
        currentUid: String,
        candidateRatingKey: String,
        isPollOpen: Boolean
    ): ProposalValidationResult = canProposeBook(
        existingOptions = existingOptions,
        currentUid = currentUid,
        candidateRatingKey = candidateRatingKey,
        isPollOpen = isPollOpen,
        ratingKeyOf = { it.ratingKey },
        proposedByUidOf = { it.proposedByUid }
    )

    fun <T> canProposeBook(
        existingOptions: List<T>,
        currentUid: String,
        candidateRatingKey: String,
        isPollOpen: Boolean,
        ratingKeyOf: (T) -> String,
        proposedByUidOf: (T) -> String
    ): ProposalValidationResult {
        if (!isPollOpen) return ProposalValidationResult.POLL_CLOSED
        if (candidateRatingKey.isNotBlank() &&
            existingOptions.any { ratingKeyOf(it) == candidateRatingKey }
        ) {
            return ProposalValidationResult.DUPLICATE_BOOK
        }
        val userProposalCount = if (currentUid.isBlank()) {
            0
        } else {
            existingOptions.count { proposedByUidOf(it) == currentUid }
        }
        if (userProposalCount >= MAX_PROPOSALS_PER_USER) {
            return ProposalValidationResult.MAX_PROPOSALS_REACHED
        }
        return ProposalValidationResult.ALLOWED
    }

    fun evaluatePollVoteToggle(
        currentUserVotes: List<String>,
        targetOptionId: String,
        options: List<PollProposalEntry>,
        currentUid: String,
        isPollOpen: Boolean
    ): PollVoteValidationResult {
        if (!isPollOpen) return PollVoteValidationResult.POLL_CLOSED
        val targetOption = options.firstOrNull { it.optionId == targetOptionId }
            ?: return PollVoteValidationResult.OPTION_NOT_FOUND
        if (targetOptionId in currentUserVotes) {
            return PollVoteValidationResult.ALLOWED_REMOVE
        }
        if (currentUserVotes.size >= MAX_VOTES_PER_USER) {
            return PollVoteValidationResult.MAX_VOTES_REACHED
        }
        if (currentUid.isNotBlank() && targetOption.proposedByUid == currentUid) {
            val ownVotesCount = currentUserVotes.count { votedId ->
                options.firstOrNull { it.optionId == votedId }?.proposedByUid == currentUid
            }
            if (ownVotesCount >= MAX_OWN_PROPOSAL_VOTES_PER_USER) {
                return PollVoteValidationResult.MAX_OWN_PROPOSAL_VOTES_REACHED
            }
        }
        return PollVoteValidationResult.ALLOWED_ADD
    }

    fun applyPollVoteToggle(
        currentUserVotes: List<String>,
        targetOptionId: String
    ): List<String> {
        val clean = currentUserVotes.filter { it.isNotBlank() }.distinct()
        return if (targetOptionId in clean) {
            clean - targetOptionId
        } else {
            (clean + targetOptionId).take(MAX_VOTES_PER_USER)
        }
    }

    fun normalizeHalfStarRating(raw: Float): Float {
        if (raw.isNaN() || raw == Float.NEGATIVE_INFINITY) return MIN_RATING
        if (raw == Float.POSITIVE_INFINITY) return MAX_RATING
        val clamped = raw.coerceIn(MIN_RATING, MAX_RATING)
        return ((clamped * 2f).roundToInt() / 2f).coerceIn(MIN_RATING, MAX_RATING)
    }
}
