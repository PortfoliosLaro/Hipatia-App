package com.uncamporojo.hipatia.ui.model

/**
 * Contenedor estable de callbacks de club y valoraciones para evitar pasar decenas de lambdas
 * sueltas a través de `HipatiaAppShell` y las pantallas del club.
 */
data class ClubUiActions(
    // Multi-club y gestión de club / miembros
    val onSwitchClub: (clubId: String) -> Unit = {},
    val onUpdateClubMetadata: (name: String?, description: String) -> Unit = { _, _ -> },
    val onRotateInviteCode: () -> Unit = {},
    val onUpdateMemberRole: (targetUid: String, newRole: ClubRole) -> Unit = { _, _ -> },
    val onRemoveMember: (targetUid: String) -> Unit = {},
    val onTransferClubOwnership: (newOwnerUid: String) -> Unit = {},
    val onTransferOwnershipAndLeaveClub: (successorOwnerUid: String) -> Unit = {},
    val onLeaveClub: () -> Unit = {},
    val onDeleteClubAsLastMember: () -> Unit = {},

    // Libros del club, valoraciones y listas
    val onRateBook: (book: BookUiModel, rating: Float, reviewNote: String) -> Unit = { _, _, _ -> },
    val onDeleteBookRating: (book: BookUiModel) -> Unit = {},
    val onCreateBookList: (name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit = { _, _, _, _ -> },
    val onUpdateBookList: (listId: String, name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit = { _, _, _, _, _ -> },
    val onDeleteBookList: (listId: String) -> Unit = {},
    val onToggleBookInList: (listId: String, book: BookUiModel) -> Unit = { _, _ -> },
    val onSetClubCurrentBook: (book: BookUiModel, chapterGoal: String, markPreviousAsRead: Boolean) -> Unit = { _, _, _ -> },
    val onMarkClubBookAsRead: (bookId: String, readMonthLabel: String) -> Unit = { _, _ -> },

    // Encuestas y propuestas de libros
    val onVotePollOption: (optionId: String) -> Unit = {},
    val onCreatePoll: (title: String, deadlineLabel: String, deadlineDateIso: String?, initialBooks: List<BookUiModel>) -> Unit = { _, _, _, _ -> },
    val onProposeBookToPoll: (book: BookUiModel) -> Unit = {},
    val onRemovePollProposal: (optionId: String) -> Unit = {},
    val onClosePoll: (applyWinnerAsCurrentBook: Boolean) -> Unit = {},
    val onSearchBooksForPollProposal: (query: String) -> Unit = {},
    val onSearchBooksForPollWithFilters: (query: String, provider: com.uncamporojo.hipatia.data.catalog.SearchProviderId, language: String) -> Unit = { _, _, _ -> },
    val onImportExternalBooks: (List<com.uncamporojo.hipatia.domain.integration.ExternalBookEntry>) -> Unit = {},
    val onClearPollProposalSearch: () -> Unit = {},

    // Pensamientos y comentarios
    val onPublishThought: (chapter: String, quote: String, comment: String, categoryTag: String) -> Unit = { _, _, _, _ -> },
    val onToggleThoughtLike: (thoughtId: String) -> Unit = {},
    val onEditThought: (thoughtId: String, chapter: String, quote: String, comment: String, categoryTag: String) -> Unit = { _, _, _, _, _ -> },
    val onDeleteThought: (thoughtId: String) -> Unit = {},
    val onOpenThoughtComments: (thoughtId: String) -> Unit = {},
    val onCloseThoughtComments: () -> Unit = {},
    val onAddThoughtComment: (thoughtId: String, text: String) -> Unit = { _, _ -> },
    val onDeleteThoughtComment: (thoughtId: String, commentId: String) -> Unit = { _, _ -> },

    // Eventos del calendario
    val onCreateClubEvent: (yearMonth: String, dayOfMonth: Int, title: String, description: String, timeLabel: String, categoryLabel: String) -> Unit = { _, _, _, _, _, _ -> },
    val onUpdateClubEvent: (eventId: String, yearMonth: String, dayOfMonth: Int, title: String, description: String, timeLabel: String, categoryLabel: String) -> Unit = { _, _, _, _, _, _, _ -> },
    val onDeleteClubEvent: (eventId: String) -> Unit = {},

    // Perfil y seguridad
    val onUpdateProfile: (displayName: String, bio: String, newHandle: String) -> Unit = { _, _, _ -> },
    val onUpdateShowcaseBooks: (books: List<ShowcaseBookUiModel>) -> Unit = {},
    val onUploadAvatarUri: (uriString: String) -> Unit = {},
    val onOpenPublicProfile: (targetUid: String) -> Unit = {},
    val onClosePublicProfile: () -> Unit = {}
)
