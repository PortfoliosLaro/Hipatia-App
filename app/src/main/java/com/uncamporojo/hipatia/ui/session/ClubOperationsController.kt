package com.uncamporojo.hipatia.ui.session

import android.net.Uri
import com.uncamporojo.hipatia.data.catalog.SearchProviderId
import com.uncamporojo.hipatia.data.catalog.SearchQuery
import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.data.catalog.WebVerificationRequiredException
import com.uncamporojo.hipatia.data.catalog.ZLibrarySession
import com.uncamporojo.hipatia.data.repository.HipatiaAuthRepository
import com.uncamporojo.hipatia.data.repository.HipatiaSyncRepository
import com.uncamporojo.hipatia.domain.club.ClubDomainRules
import com.uncamporojo.hipatia.domain.club.LeaveClubPolicy
import com.uncamporojo.hipatia.domain.club.PollProposalEntry
import com.uncamporojo.hipatia.domain.club.ProposalValidationResult
import com.uncamporojo.hipatia.domain.integration.ExternalBookEntry
import com.uncamporojo.hipatia.domain.integration.ExternalReadingStatus
import com.uncamporojo.hipatia.domain.library.BookListRules
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ShowcaseBookUiModel
import com.uncamporojo.hipatia.ui.model.ThoughtPostUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.filterCatalogBooks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Controlador de operaciones asíncronas y validaciones de negocio del Club de Lectura
 * y valoraciones globales, desacoplado de `HipatiaSessionViewModel`.
 */
class ClubOperationsController(
    private val syncRepository: HipatiaSyncRepository,
    private val shadowCatalogRepository: ShadowCatalogRepository,
    private val scope: CoroutineScope,
    private val stateReader: () -> HipatiaSessionUiState,
    private val stateUpdater: ((HipatiaSessionUiState) -> HipatiaSessionUiState) -> Unit,
    private val zLibSessionProvider: () -> ZLibrarySession? = { null },
    private val authRepository: HipatiaAuthRepository = HipatiaAuthRepository()
) {
    private var thoughtCommentsJob: Job? = null
    private var pollProposalSearchJob: Job? = null
    private var publicProfileJob: Job? = null

    fun switchActiveClub(clubId: String) {
        val cleanClubId = clubId.trim()
        if (cleanClubId.isEmpty()) return
        val uid = requireUid() ?: return
        if (cleanClubId == currentClubId()) return

        launchClubAction(
            successMessage = "Club activo actualizado.",
            onSuccessState = { current -> resetClubScopedUiState(current) }
        ) {
            syncRepository.switchActiveClub(uid = uid, clubId = cleanClubId)
        }
    }

    fun transferClubOwnership(newOwnerUid: String) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        val targetUid = newOwnerUid.trim()
        if (targetUid.isEmpty()) return

        val state = stateReader()
        val clubDoc = state.activeClubDocument
        val targetMember = state.clubMembers.firstOrNull { it.uid == targetUid }
        val targetRole = ClubRole.fromWireName(targetMember?.role) ?: ClubRole.MEMBER
        if (clubDoc != null && !ClubDomainRules.canTransferOwnership(uid, clubDoc.ownerUid, targetUid, targetRole)) {
            postError("Solo el fundador puede transferir la propiedad a otro administrador activo.")
            return
        }

        launchClubAction(successMessage = "Propiedad del club transferida correctamente.") {
            syncRepository.transferClubOwnership(
                clubId = clubId,
                currentOwnerUid = uid,
                newOwnerUid = targetUid
            )
        }
    }

    fun leaveCurrentClub(successorOwnerUid: String? = null) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        val state = stateReader()
        val clubDoc = state.activeClubDocument
        val cleanSuccessor = successorOwnerUid?.trim()?.takeIf { it.isNotEmpty() }

        if (clubDoc != null && clubDoc.id == clubId) {
            val adminCount = state.clubMembers.count { ClubRole.fromWireName(it.role) == ClubRole.ADMIN }
            val policy = ClubDomainRules.evaluateLeaveAction(
                memberCount = clubDoc.memberCount,
                currentRole = resolveActorRole(state, uid),
                adminCount = adminCount,
                isOwner = clubDoc.ownerUid == uid
            )
            when (policy) {
                LeaveClubPolicy.DELETE_LAST_MEMBER -> {
                    postError("Eres el último miembro del club. Usa «Eliminar club y salir» para borrarlo definitivamente.")
                    return
                }
                LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN -> {
                    postError("Debes nombrar a otro administrador antes de abandonar el club.")
                    return
                }
                LeaveClubPolicy.REQUIRE_TRANSFER_OWNERSHIP -> {
                    if (cleanSuccessor == null) {
                        postError("Como fundador, debes transferir la propiedad a otro administrador antes de salir.")
                        return
                    }
                    val targetRole = state.clubMembers
                        .firstOrNull { it.uid == cleanSuccessor }
                        ?.let { ClubRole.fromWireName(it.role) }
                        ?: ClubRole.MEMBER
                    if (!ClubDomainRules.canTransferOwnership(uid, clubDoc.ownerUid, cleanSuccessor, targetRole)) {
                        postError("El sucesor debe ser otro administrador activo del club.")
                        return
                    }
                }
                LeaveClubPolicy.ALLOW_LEAVE -> Unit
            }
        }

        launchClubAction(
            successMessage = "Has salido del club.",
            onSuccessState = { current -> resetClubScopedUiState(current) }
        ) {
            syncRepository.leaveCurrentClub(uid = uid, successorOwnerUid = cleanSuccessor)
        }
    }

    fun deleteClubAsLastMember() {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        val state = stateReader()
        val clubDoc = state.activeClubDocument
        if (clubDoc != null && clubDoc.id == clubId) {
            val adminCount = state.clubMembers.count { ClubRole.fromWireName(it.role) == ClubRole.ADMIN }
            val policy = ClubDomainRules.evaluateLeaveAction(
                memberCount = clubDoc.memberCount,
                currentRole = resolveActorRole(state, uid),
                adminCount = adminCount,
                isOwner = clubDoc.ownerUid == uid
            )
            if (policy != LeaveClubPolicy.DELETE_LAST_MEMBER) {
                postError("Solo puedes eliminar el club cuando eres el único miembro restante.")
                return
            }
            if (resolveActorRole(state, uid) != ClubRole.ADMIN) {
                postError("Solo un administrador puede eliminar el club.")
                return
            }
        }

        launchClubAction(
            successMessage = "Club eliminado definitivamente.",
            onSuccessState = { current -> resetClubScopedUiState(current) }
        ) {
            syncRepository.deleteClubAsLastMember(uid = uid, clubId = clubId)
        }
    }

    fun updateClubMetadata(name: String?, description: String) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("No tienes permisos para editar la información del club.")
            return
        }
        val cleanName = name?.trim()
        if (cleanName != null) {
            if (actorRole != ClubRole.ADMIN) {
                postError("Solo un administrador puede cambiar el nombre del club.")
                return
            }
            if (cleanName.length !in 3..100) {
                postError("El nombre del club debe tener entre 3 y 100 caracteres.")
                return
            }
        }

        launchClubAction(successMessage = "Información del club actualizada.") {
            syncRepository.updateClubMetadata(
                clubId = clubId,
                name = cleanName,
                description = description
            )
        }
    }

    fun rotateInviteCode() {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (resolveActorRole(stateReader(), uid) != ClubRole.ADMIN) {
            postError("Solo un administrador puede regenerar el código de invitación.")
            return
        }

        if (stateReader().isSavingClubAction) return
        stateUpdater { it.copy(isSavingClubAction = true, errorMessage = null) }
        scope.launch {
            try {
                val result = syncRepository.rotateInviteCode(
                    clubId = clubId,
                    actorUid = uid
                )
                result.onSuccess { newCode ->
                    stateUpdater { it.copy(infoMessage = "Nuevo código de invitación: $newCode") }
                }.onFailure { err ->
                    postError(err.message ?: "No se pudo regenerar el código de invitación.")
                }
            } finally {
                stateUpdater { it.copy(isSavingClubAction = false) }
            }
        }
    }

    fun updateMemberRole(targetUid: String, newRole: ClubRole) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (targetUid.isBlank()) return

        val state = stateReader()
        val clubDoc = state.activeClubDocument
        val targetMember = state.clubMembers.firstOrNull { it.uid == targetUid }
        if (clubDoc != null && targetMember != null) {
            val actorRole = resolveActorRole(state, uid)
            val targetRole = ClubRole.fromWireName(targetMember.role) ?: ClubRole.MEMBER
            if (!ClubDomainRules.canManageMemberRole(actorRole, uid, targetUid, targetRole, clubDoc.ownerUid)) {
                postError("No tienes permisos para modificar el rol de este miembro.")
                return
            }
        }

        launchClubAction(successMessage = "Rol actualizado a ${newRole.label}.") {
            syncRepository.updateMemberRole(clubId = clubId, targetUid = targetUid, newRole = newRole)
        }
    }

    fun removeClubMember(targetUid: String) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (targetUid.isBlank()) return

        val state = stateReader()
        val clubDoc = state.activeClubDocument
        val targetMember = state.clubMembers.firstOrNull { it.uid == targetUid }
        if (clubDoc != null && targetMember != null) {
            val actorRole = resolveActorRole(state, uid)
            val targetRole = ClubRole.fromWireName(targetMember.role) ?: ClubRole.MEMBER
            if (!ClubDomainRules.canRemoveMember(actorRole, uid, targetUid, targetRole, clubDoc.ownerUid)) {
                postError("No tienes permisos para expulsar a este miembro.")
                return
            }
        }

        launchClubAction(successMessage = "Miembro expulsado del club.") {
            syncRepository.removeClubMember(clubId = clubId, targetUid = targetUid)
        }
    }

    fun setClubCurrentBook(book: BookUiModel, chapterGoal: String, markPreviousAsRead: Boolean) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("Solo administradores o supervisores pueden fijar el Libro del Mes.")
            return
        }

        launchClubAction(successMessage = "«${book.title}» fijado como Libro del Mes.") {
            syncRepository.setClubCurrentBook(
                clubId = clubId,
                book = book,
                chapterGoal = chapterGoal,
                markPreviousAsRead = markPreviousAsRead
            )
        }
    }

    fun markClubBookAsRead(bookId: String, readMonthLabel: String = "") {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (bookId.isBlank()) return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("Solo administradores o supervisores pueden marcar libros como leídos.")
            return
        }

        launchClubAction(successMessage = "Libro añadido al historial de lecturas del club.") {
            syncRepository.markClubBookAsRead(
                clubId = clubId,
                bookId = bookId,
                readMonthLabel = readMonthLabel
            )
        }
    }

    fun rateBook(book: BookUiModel, rating: Float, reviewNote: String = "") {
        val uid = requireUid() ?: return
        val clubId = currentClubId()
        val normalized = ClubDomainRules.normalizeHalfStarRating(rating)
        val cleanNote = BookListRules.normalizeReviewNote(reviewNote)

        launchClubAction(successMessage = "Valoración guardada ($normalized ★).") {
            syncRepository.upsertBookRating(
                uid = uid,
                clubId = clubId,
                book = book,
                rating = normalized,
                reviewNote = cleanNote
            )
        }
    }

    fun deleteBookRating(book: BookUiModel) {
        val uid = requireUid() ?: return
        val clubId = currentClubId()

        launchClubAction(successMessage = "Valoración eliminada.") {
            syncRepository.deleteBookRating(
                uid = uid,
                clubId = clubId,
                book = book
            )
        }
    }

    fun createBookList(
        name: String,
        description: String = "",
        visibility: BookListVisibility = BookListVisibility.PRIVATE,
        sharedClubId: String? = null
    ) {
        val uid = requireUid() ?: return
        val cleanName = BookListRules.normalizeListName(name)
        if (cleanName == null) {
            postError("El nombre de la lista es obligatorio (máximo ${BookListRules.MAX_LIST_NAME_LENGTH} caracteres).")
            return
        }
        val effectiveClubId = if (visibility == BookListVisibility.CLUB) {
            sharedClubId?.trim()?.takeIf { it.isNotEmpty() } ?: currentClubId()
        } else {
            null
        }
        if (visibility == BookListVisibility.CLUB && effectiveClubId == null) {
            postError("Necesitas pertenecer a un club activo para compartir una lista con tu club.")
            return
        }

        launchClubAction(successMessage = "Lista «$cleanName» creada.") {
            syncRepository.createBookList(
                uid = uid,
                name = cleanName,
                description = description,
                visibility = visibility,
                sharedClubId = effectiveClubId
            )
        }
    }

    fun updateBookList(
        listId: String,
        name: String,
        description: String = "",
        visibility: BookListVisibility = BookListVisibility.PRIVATE,
        sharedClubId: String? = null
    ) {
        val uid = requireUid() ?: return
        if (listId.isBlank()) return
        val cleanName = BookListRules.normalizeListName(name)
        if (cleanName == null) {
            postError("El nombre de la lista es obligatorio (máximo ${BookListRules.MAX_LIST_NAME_LENGTH} caracteres).")
            return
        }
        val effectiveClubId = if (visibility == BookListVisibility.CLUB) {
            sharedClubId?.trim()?.takeIf { it.isNotEmpty() } ?: currentClubId()
        } else {
            null
        }
        if (visibility == BookListVisibility.CLUB && effectiveClubId == null) {
            postError("Necesitas pertenecer a un club activo para compartir una lista con tu club.")
            return
        }

        launchClubAction(successMessage = "Lista «$cleanName» actualizada.") {
            syncRepository.updateBookList(
                uid = uid,
                listId = listId,
                name = cleanName,
                description = description,
                visibility = visibility,
                sharedClubId = effectiveClubId
            )
        }
    }

    fun deleteBookList(listId: String) {
        val uid = requireUid() ?: return
        if (listId.isBlank()) return
        if (listId == BookListRules.DEFAULT_FUTURE_READS_ID) {
            postError("La lista «Futuras lecturas» no se puede eliminar.")
            return
        }

        launchClubAction(successMessage = "Lista eliminada.") {
            syncRepository.deleteBookList(uid = uid, listId = listId)
        }
    }

    fun toggleBookInList(listId: String, book: BookUiModel) {
        val uid = requireUid() ?: return
        if (listId.isBlank()) return
        if (stateReader().isSavingClubAction) return

        stateUpdater { it.copy(isSavingClubAction = true, errorMessage = null) }
        scope.launch {
            try {
                syncRepository.toggleBookInList(
                    uid = uid,
                    listId = listId,
                    book = book
                ).onSuccess { added ->
                    val message = if (added) "Libro añadido a la lista." else "Libro quitado de la lista."
                    stateUpdater { it.copy(infoMessage = message) }
                }.onFailure { err ->
                    postError(err.message ?: "No se pudo actualizar la lista.")
                }
            } finally {
                stateUpdater { it.copy(isSavingClubAction = false) }
            }
        }
    }

    fun importExternalLibraryEntries(entries: List<ExternalBookEntry>) {
        val uid = requireUid() ?: return
        if (entries.isEmpty()) return
        if (stateReader().isSavingClubAction) return

        stateUpdater { it.copy(isSavingClubAction = true, errorMessage = null) }
        scope.launch {
            var importedListsCount = 0
            var importedRatingsCount = 0
            try {
                val snapshot = stateReader()
                val existingListsByName = snapshot.userBookLists.associateBy { it.name.lowercase() }.toMutableMap()
                val futureReadsId = BookListRules.DEFAULT_FUTURE_READS_ID
                val addedKeysByListId = mutableMapOf<String, MutableSet<String>>()

                for (entry in entries) {
                    val book = BookUiModel(
                        id = BookRatingKey.from("", entry.title, entry.author),
                        title = entry.title,
                        author = entry.author,
                        genre = "General",
                        synopsis = "",
                        pages = 0
                    )

                    if (entry.rating != null || entry.reviewNote.isNotBlank()) {
                        val effectiveRating = ClubDomainRules.normalizeHalfStarRating(entry.rating ?: 3.0f)
                        val cleanNote = BookListRules.normalizeReviewNote(entry.reviewNote)
                        syncRepository.upsertBookRating(
                            uid = uid,
                            clubId = snapshot.userProfile.activeClubId,
                            book = book,
                            rating = effectiveRating,
                            reviewNote = cleanNote
                        ).onSuccess { importedRatingsCount++ }
                    }

                    val targetListId = when {
                        entry.shelfOrList.isNotBlank() &&
                            !entry.shelfOrList.equals("to-read", ignoreCase = true) &&
                            !entry.shelfOrList.equals("read", ignoreCase = true) -> {
                            val cleanShelf = BookListRules.normalizeListName(entry.shelfOrList)
                            if (cleanShelf == null) {
                                futureReadsId
                            } else {
                                val existing = existingListsByName[cleanShelf.lowercase()]
                                if (existing != null) {
                                    existing.id
                                } else {
                                    val created = syncRepository.createBookList(
                                        uid = uid,
                                        name = cleanShelf,
                                        description = "Importada desde ${entry.sourcePlatform.displayName}",
                                        visibility = BookListVisibility.PRIVATE,
                                        sharedClubId = null
                                    ).getOrNull()
                                    if (created != null) {
                                        existingListsByName[cleanShelf.lowercase()] = UserBookListUiModel(
                                            id = created.id,
                                            name = created.name,
                                            description = created.description,
                                            visibility = BookListVisibility.PRIVATE
                                        )
                                        created.id
                                    } else {
                                        futureReadsId
                                    }
                                }
                            }
                        }
                        entry.status == ExternalReadingStatus.READ -> {
                            val readListName = "Leídos de Mistbook"
                            val existing = existingListsByName[readListName.lowercase()]
                            if (existing != null) {
                                existing.id
                            } else {
                                val created = syncRepository.createBookList(
                                    uid = uid,
                                    name = readListName,
                                    description = "Libros leídos importados desde Mistbook",
                                    visibility = BookListVisibility.PRIVATE,
                                    sharedClubId = null
                                ).getOrNull()
                                if (created != null) {
                                    existingListsByName[readListName.lowercase()] = UserBookListUiModel(
                                        id = created.id,
                                        name = created.name,
                                        description = created.description,
                                        visibility = BookListVisibility.PRIVATE
                                    )
                                    created.id
                                } else {
                                    futureReadsId
                                }
                            }
                        }
                        else -> futureReadsId
                    }

                    val listKnownKeys = addedKeysByListId.getOrPut(targetListId) {
                        stateReader().userBookLists
                            .firstOrNull { it.id == targetListId }
                            ?.items
                            ?.mapTo(mutableSetOf()) { it.ratingKey }
                            ?: mutableSetOf()
                    }
                    val entryKey = BookRatingKey.from("", entry.title, entry.author)
                    if (entryKey !in listKnownKeys) {
                        syncRepository.toggleBookInList(uid = uid, listId = targetListId, book = book)
                            .onSuccess { added ->
                                if (added) {
                                    listKnownKeys += entryKey
                                    importedListsCount++
                                }
                            }
                    }
                }

                stateUpdater {
                    it.copy(
                        infoMessage = "Importación completada: $importedListsCount libros en listas y $importedRatingsCount valoraciones."
                    )
                }
            } catch (err: Throwable) {
                postError(err.message ?: "No se pudo completar la importación de Mistbook.")
            } finally {
                stateUpdater { it.copy(isSavingClubAction = false) }
            }
        }
    }

    fun createPoll(
        title: String,
        deadlineLabel: String,
        deadlineDateIso: String?,
        initialBooks: List<BookUiModel>
    ) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("Solo administradores o supervisores pueden crear encuestas.")
            return
        }
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            postError("El título de la encuesta es obligatorio.")
            return
        }

        launchClubAction(successMessage = "Encuesta publicada en el club.") {
            syncRepository.createPoll(
                clubId = clubId,
                title = cleanTitle,
                deadlineLabel = deadlineLabel,
                deadlineDateIso = deadlineDateIso,
                initialBooks = initialBooks
            )
        }
    }

    fun searchBooksForPollProposal(
        query: String,
        debounceMs: Long = 220L,
        provider: SearchProviderId = SearchProviderId.AUTO,
        language: String = "Todos"
    ) {
        pollProposalSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            stateUpdater {
                it.copy(
                    pollProposalSearchQuery = query,
                    pollProposalSearchResults = emptyList(),
                    isSearchingPollProposal = false
                )
            }
            return
        }

        val snapshot = stateReader()
        val localPool = (snapshot.downloadedBooks + snapshot.readBooks + snapshot.catalogBooks)
            .distinctBy { it.id }
        val instantLocalMatches = filterCatalogBooks(localPool, trimmed).let { matches ->
            if (language == "Todos") matches
            else matches.filter { it.languageLabel.equals(language, ignoreCase = true) }
        }

        stateUpdater {
            it.copy(
                pollProposalSearchQuery = query,
                pollProposalSearchResults = instantLocalMatches,
                isSearchingPollProposal = trimmed.length >= 2,
                errorMessage = null
            )
        }

        if (trimmed.length < 2) return

        pollProposalSearchJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            try {
                val results = shadowCatalogRepository.searchCatalog(
                    query = SearchQuery(
                        text = trimmed,
                        language = if (language == "Todos") "" else language,
                        source = provider,
                        filtersEnabled = provider != SearchProviderId.AUTO || language != "Todos",
                        page = 1
                    ),
                    baseCatalog = localPool,
                    zLibSession = zLibSessionProvider()
                )
                stateUpdater { state ->
                    if (state.pollProposalSearchQuery.trim() != trimmed) return@stateUpdater state
                    state.copy(
                        pollProposalSearchResults = results,
                        isSearchingPollProposal = false
                    )
                }
            } catch (ex: WebVerificationRequiredException) {
                stateUpdater { state ->
                    if (state.pollProposalSearchQuery.trim() != trimmed) return@stateUpdater state
                    state.copy(
                        isSearchingPollProposal = false,
                        pendingWebVerification = PendingWebVerification(
                            targetUrl = ex.targetUrl,
                            providerName = ex.providerName,
                            action = PendingChallengeAction.PollProposalSearch(trimmed),
                            fallbackUrls = ex.fallbackUrls
                        )
                    )
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Throwable) {
                stateUpdater { state ->
                    if (state.pollProposalSearchQuery.trim() != trimmed) return@stateUpdater state
                    state.copy(
                        isSearchingPollProposal = false,
                        infoMessage = ex.message ?: "No se pudieron buscar libros para proponer."
                    )
                }
            }
        }
    }

    fun clearPollProposalSearch() {
        pollProposalSearchJob?.cancel()
        stateUpdater {
            it.copy(
                pollProposalSearchQuery = "",
                pollProposalSearchResults = emptyList(),
                isSearchingPollProposal = false
            )
        }
    }

    fun proposeBookToPoll(pollId: String, book: BookUiModel) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (pollId.isBlank()) return

        val activePoll = stateReader().activePoll
        if (activePoll != null && activePoll.id == pollId) {
            val candidateKey = BookRatingKey.from(book.md5Hash, book.title, book.author)
            val entries = activePoll.options.map { opt ->
                PollProposalEntry(
                    optionId = opt.id,
                    ratingKey = opt.ratingKey.ifBlank {
                        BookRatingKey.from(opt.book.md5Hash, opt.book.title, opt.book.author)
                    },
                    proposedByUid = opt.proposedByUid
                )
            }
            when (ClubDomainRules.canProposeBook(entries, uid, candidateKey, activePoll.isOpen)) {
                ProposalValidationResult.POLL_CLOSED -> {
                    postError("La encuesta está cerrada.")
                    return
                }
                ProposalValidationResult.DUPLICATE_BOOK -> {
                    postError("Este libro ya ha sido propuesto en la encuesta.")
                    return
                }
                ProposalValidationResult.MAX_PROPOSALS_REACHED -> {
                    postError("Ya has alcanzado el límite de 2 propuestas en esta encuesta.")
                    return
                }
                ProposalValidationResult.ALLOWED -> Unit
            }
        }

        launchClubAction(successMessage = "«${book.title}» propuesto en la encuesta.") {
            syncRepository.proposeBookToPoll(
                clubId = clubId,
                pollId = pollId,
                uid = uid,
                book = book
            )
        }
    }

    fun removePollProposal(pollId: String, optionId: String) {
        requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (pollId.isBlank() || optionId.isBlank()) return

        launchClubAction(successMessage = "Propuesta retirada de la encuesta.") {
            syncRepository.removePollProposal(
                clubId = clubId,
                pollId = pollId,
                optionId = optionId
            )
        }
    }

    fun closePoll(pollId: String, applyWinnerAsCurrentBook: Boolean) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (pollId.isBlank()) return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("Solo administradores o supervisores pueden cerrar la encuesta.")
            return
        }

        val message = if (applyWinnerAsCurrentBook) {
            "Encuesta cerrada y ganador fijado como Libro del Mes."
        } else {
            "Encuesta cerrada."
        }
        launchClubAction(successMessage = message) {
            syncRepository.closePoll(
                clubId = clubId,
                pollId = pollId,
                applyWinnerAsCurrentBook = applyWinnerAsCurrentBook
            )
        }
    }

    fun voteInActivePoll(optionId: String) {
        val state = stateReader()
        val poll = state.activePoll ?: return
        if (state.isVotingPoll || !poll.isOpen) return
        val clubId = currentClubId() ?: return
        val uid = state.userProfile.uid.takeIf { it.isNotBlank() } ?: return

        val entries = poll.options.map {
            PollProposalEntry(it.id, it.ratingKey, it.proposedByUid)
        }
        when (
            ClubDomainRules.evaluatePollVoteToggle(
                currentUserVotes = poll.selectedOptionIds,
                targetOptionId = optionId,
                options = entries,
                currentUid = uid,
                isPollOpen = poll.isOpen
            )
        ) {
            com.uncamporojo.hipatia.domain.club.PollVoteValidationResult.POLL_CLOSED -> {
                postError("La encuesta está cerrada.")
                return
            }
            com.uncamporojo.hipatia.domain.club.PollVoteValidationResult.OPTION_NOT_FOUND -> return
            com.uncamporojo.hipatia.domain.club.PollVoteValidationResult.MAX_VOTES_REACHED -> {
                postError("Ya has usado tus 2 votos. Toca un libro votado para retirarlo.")
                return
            }
            com.uncamporojo.hipatia.domain.club.PollVoteValidationResult.MAX_OWN_PROPOSAL_VOTES_REACHED -> {
                postError("Solo puedes votar por 1 libro propuesto por ti.")
                return
            }
            com.uncamporojo.hipatia.domain.club.PollVoteValidationResult.ALLOWED_ADD,
            com.uncamporojo.hipatia.domain.club.PollVoteValidationResult.ALLOWED_REMOVE -> Unit
        }

        stateUpdater {
            it.copy(
                isVotingPoll = true,
                activePoll = it.activePoll?.voteFor(optionId)
            )
        }
        scope.launch {
            try {
                val result = syncRepository.castPollVoteTransaction(
                    clubId = clubId,
                    pollId = poll.id,
                    uid = uid,
                    optionId = optionId
                )
                result.onFailure { err ->
                    stateUpdater {
                        it.copy(
                            activePoll = poll,
                            errorMessage = err.message ?: "No se pudo registrar tu voto."
                        )
                    }
                }
            } finally {
                stateUpdater { it.copy(isVotingPoll = false) }
            }
        }
    }

    fun publishThought(
        chapter: String,
        quote: String,
        comment: String,
        categoryTag: String = "",
        bookTitleOverride: String? = null
    ) {
        val state = stateReader()
        if (state.isPublishingThought || comment.isBlank()) return
        val userDoc = state.rawUserDocument
        val clubId = userDoc?.activeClubId ?: state.userProfile.activeClubId

        val resolvedBookTitle = bookTitleOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: state.activeReaderBook?.title
            ?: state.bookOfTheMonth?.title
            ?: "Lectura del club"
        val resolvedCategory = categoryTag.trim()
            .ifBlank { if (quote.isNotBlank()) "Citas" else "Capítulos" }

        val localThoughtId = "thought_local_${System.currentTimeMillis()}"
        val newLocalThought = ThoughtPostUiModel(
            id = localThoughtId,
            authorName = state.userProfile.name,
            authorInitials = state.userProfile.initials,
            timeAgo = "Ahora mismo",
            bookTitle = resolvedBookTitle,
            chapterLabel = chapter.ifBlank { "General" },
            fragmentQuote = if (quote.isNotBlank()) "«${quote.trim()}»" else "",
            thoughtText = comment.trim(),
            likesCount = 1,
            commentsCount = 0,
            categoryTag = resolvedCategory,
            authorRole = state.userProfile.clubRole ?: ClubRole.MEMBER,
            authorUid = state.userProfile.uid,
            isLikedByCurrentUser = true,
            isEdited = false
        )

        stateUpdater {
            it.copy(
                isPublishingThought = true,
                thoughts = listOf(newLocalThought) + it.thoughts
            )
        }

        if (userDoc != null && !clubId.isNullOrBlank()) {
            scope.launch {
                try {
                    val result = syncRepository.publishThoughtTransaction(
                        clubId = clubId,
                        user = userDoc,
                        bookTitle = resolvedBookTitle,
                        chapter = chapter,
                        quote = quote,
                        comment = comment,
                        categoryTag = resolvedCategory
                    )
                    result.onFailure { err ->
                        stateUpdater { current ->
                            current.copy(
                                thoughts = current.thoughts.filterNot { it.id == localThoughtId },
                                errorMessage = err.message ?: "No se pudo publicar el pensamiento."
                            )
                        }
                    }
                } finally {
                    stateUpdater { it.copy(isPublishingThought = false) }
                }
            }
        } else {
            stateUpdater { it.copy(isPublishingThought = false) }
        }
    }

    fun toggleThoughtLike(thoughtId: String) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (thoughtId.isBlank()) return

        stateUpdater { state ->
            state.copy(
                thoughts = state.thoughts.map { post ->
                    if (post.id != thoughtId) {
                        post
                    } else {
                        val nextLiked = !post.isLikedByCurrentUser
                        val nextCount = if (nextLiked) post.likesCount + 1 else (post.likesCount - 1).coerceAtLeast(0)
                        post.copy(isLikedByCurrentUser = nextLiked, likesCount = nextCount)
                    }
                }
            )
        }

        scope.launch {
            syncRepository.toggleThoughtLike(clubId = clubId, thoughtId = thoughtId, uid = uid)
                .onFailure { err ->
                    postError(err.message ?: "No se pudo actualizar la reacción.")
                }
        }
    }

    fun editThought(
        thoughtId: String,
        chapter: String,
        quote: String,
        comment: String,
        categoryTag: String
    ) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (thoughtId.isBlank()) return
        val cleanComment = comment.trim()
        if (cleanComment.isEmpty()) {
            postError("El texto del pensamiento no puede estar vacío.")
            return
        }
        val existing = stateReader().thoughts.firstOrNull { it.id == thoughtId }
        if (existing != null && existing.authorUid.isNotBlank() && existing.authorUid != uid) {
            postError("Solo puedes editar tus propios pensamientos.")
            return
        }

        launchClubAction(successMessage = "Pensamiento actualizado.") {
            syncRepository.editThought(
                clubId = clubId,
                thoughtId = thoughtId,
                chapter = chapter,
                quote = quote,
                comment = cleanComment,
                categoryTag = categoryTag
            )
        }
    }

    fun deleteThought(thoughtId: String) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (thoughtId.isBlank()) return
        val state = stateReader()
        val existing = state.thoughts.firstOrNull { it.id == thoughtId }
        val actorRole = resolveActorRole(state, uid)
        val isPrivileged = actorRole == ClubRole.ADMIN || actorRole == ClubRole.SUPERVISOR
        if (existing != null && existing.authorUid.isNotBlank() && existing.authorUid != uid && !isPrivileged) {
            postError("No tienes permisos para eliminar este pensamiento.")
            return
        }

        launchClubAction(
            successMessage = "Pensamiento eliminado.",
            onSuccessState = { current ->
                if (current.activeThoughtIdForComments == thoughtId) {
                    thoughtCommentsJob?.cancel()
                    current.copy(
                        activeThoughtIdForComments = null,
                        activeThoughtComments = emptyList()
                    )
                } else {
                    current
                }
            }
        ) {
            syncRepository.deleteThought(clubId = clubId, thoughtId = thoughtId)
        }
    }

    fun openThoughtComments(thoughtId: String) {
        val clubId = currentClubId() ?: return
        if (thoughtId.isBlank()) return
        thoughtCommentsJob?.cancel()
        stateUpdater {
            it.copy(
                activeThoughtIdForComments = thoughtId,
                activeThoughtComments = emptyList()
            )
        }
        thoughtCommentsJob = scope.launch {
            syncRepository.observeThoughtComments(clubId = clubId, thoughtId = thoughtId)
                .collectLatest { docs ->
                    stateUpdater { state ->
                        if (state.activeThoughtIdForComments != thoughtId) return@stateUpdater state
                        state.copy(activeThoughtComments = docs.map { it.toUiModel() })
                    }
                }
        }
    }

    fun closeThoughtComments() {
        thoughtCommentsJob?.cancel()
        thoughtCommentsJob = null
        stateUpdater {
            it.copy(
                activeThoughtIdForComments = null,
                activeThoughtComments = emptyList()
            )
        }
    }

    fun addThoughtComment(thoughtId: String, text: String) {
        requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (thoughtId.isBlank()) return
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            postError("Escribe una respuesta antes de enviar.")
            return
        }
        val author = stateReader().userProfile

        launchClubAction {
            syncRepository.addThoughtComment(
                clubId = clubId,
                thoughtId = thoughtId,
                author = author,
                text = cleanText
            )
        }
    }

    fun deleteThoughtComment(thoughtId: String, commentId: String) {
        requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (thoughtId.isBlank() || commentId.isBlank()) return

        launchClubAction(successMessage = "Respuesta eliminada.") {
            syncRepository.deleteThoughtComment(
                clubId = clubId,
                thoughtId = thoughtId,
                commentId = commentId
            )
        }
    }

    fun createClubEvent(
        yearMonth: String,
        dayOfMonth: Int,
        title: String,
        description: String,
        timeLabel: String,
        categoryLabel: String
    ) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("Solo administradores o supervisores pueden crear eventos.")
            return
        }
        if (title.trim().isEmpty()) {
            postError("El título del evento es obligatorio.")
            return
        }

        launchClubAction(successMessage = "Evento añadido al calendario.") {
            syncRepository.createClubEvent(
                clubId = clubId,
                uid = uid,
                yearMonth = yearMonth,
                dayOfMonth = dayOfMonth,
                title = title,
                description = description,
                timeLabel = timeLabel,
                categoryLabel = categoryLabel
            )
        }
    }

    fun updateClubEvent(
        eventId: String,
        yearMonth: String,
        dayOfMonth: Int,
        title: String,
        description: String,
        timeLabel: String,
        categoryLabel: String
    ) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (eventId.isBlank()) return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("Solo administradores o supervisores pueden editar eventos.")
            return
        }
        if (title.trim().isEmpty()) {
            postError("El título del evento es obligatorio.")
            return
        }

        launchClubAction(successMessage = "Evento actualizado.") {
            syncRepository.updateClubEvent(
                clubId = clubId,
                eventId = eventId,
                yearMonth = yearMonth,
                dayOfMonth = dayOfMonth,
                title = title,
                description = description,
                timeLabel = timeLabel,
                categoryLabel = categoryLabel
            )
        }
    }

    fun deleteClubEvent(eventId: String) {
        val uid = requireUid() ?: return
        val clubId = requireClubId() ?: return
        if (eventId.isBlank()) return
        val actorRole = resolveActorRole(stateReader(), uid)
        if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
            postError("Solo administradores o supervisores pueden eliminar eventos.")
            return
        }

        launchClubAction(successMessage = "Evento eliminado.") {
            syncRepository.deleteClubEvent(clubId = clubId, eventId = eventId)
        }
    }

    fun updateProfile(
        displayName: String,
        bio: String,
        newHandle: String
    ) {
        val uid = requireUid() ?: return
        val clubIds = (stateReader().clubMemberships.map { it.clubId } + listOfNotNull(currentClubId()))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        launchClubAction(successMessage = "Perfil actualizado.") {
            syncRepository.updateUserProfileAndHandle(
                uid = uid,
                displayName = displayName,
                bio = bio,
                newHandleRaw = newHandle,
                clubIds = clubIds
            )
        }
    }

    fun updateShowcaseBooks(books: List<ShowcaseBookUiModel>) {
        val uid = requireUid() ?: return
        launchClubAction(successMessage = "Escaparate actualizado.") {
            syncRepository.updateShowcaseBooks(uid = uid, books = books)
        }
    }

    fun uploadAvatarUri(uriString: String) {
        val uid = requireUid() ?: return
        val cleanUri = uriString.trim()
        if (cleanUri.isEmpty()) return
        if (stateReader().isUploadingAvatar) return

        val parsedUri = runCatching { Uri.parse(cleanUri) }.getOrNull()
        if (parsedUri == null || parsedUri == Uri.EMPTY) {
            postError("No se pudo leer la imagen seleccionada.")
            return
        }

        stateUpdater { it.copy(isUploadingAvatar = true, errorMessage = null) }
        scope.launch {
            try {
                syncRepository.uploadProfileAvatar(uid = uid, localImageUri = parsedUri)
                    .onSuccess {
                        stateUpdater { it.copy(infoMessage = "Foto de perfil actualizada.") }
                    }
                    .onFailure { err ->
                        postError(err.message ?: "No se pudo subir la foto de perfil.")
                    }
            } finally {
                stateUpdater { it.copy(isUploadingAvatar = false) }
            }
        }
    }

    fun openPublicProfile(targetUid: String) {
        val cleanTargetUid = targetUid.trim()
        if (cleanTargetUid.isEmpty()) return
        publicProfileJob?.cancel()
        val viewerActiveClubId = currentClubId()
        stateUpdater {
            it.copy(
                isLoadingPublicProfile = true,
                activePublicProfile = null,
                errorMessage = null
            )
        }
        publicProfileJob = scope.launch {
            try {
                syncRepository.loadPublicProfileWithLists(
                    targetUid = cleanTargetUid,
                    viewerActiveClubId = viewerActiveClubId
                ).onSuccess { profile ->
                    stateUpdater { it.copy(activePublicProfile = profile) }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    postError(err.message ?: "No se pudo cargar el perfil público.")
                }
            } finally {
                stateUpdater { it.copy(isLoadingPublicProfile = false) }
            }
        }
    }

    fun closePublicProfile() {
        publicProfileJob?.cancel()
        publicProfileJob = null
        stateUpdater {
            it.copy(
                activePublicProfile = null,
                isLoadingPublicProfile = false
            )
        }
    }

    fun sendPasswordResetEmail(email: String) {
        launchClubAction(successMessage = "Te hemos enviado un correo para restablecer tu contraseña.") {
            authRepository.sendPasswordResetEmail(email)
        }
    }

    fun changePassword(currentPassword: String, newPassword: String) {
        requireUid() ?: return
        launchClubAction(successMessage = "Contraseña actualizada correctamente.") {
            val reauthResult = authRepository.reauthenticateWithPassword(currentPassword)
            if (reauthResult.isFailure) return@launchClubAction reauthResult
            authRepository.updatePassword(newPassword)
        }
    }

    fun deleteAccountWithPassword(currentPassword: String) {
        val uid = requireUid() ?: return
        val memberships = stateReader().clubMemberships
        launchClubAction(successMessage = "Tu cuenta ha sido eliminada.") {
            val reauthResult = authRepository.reauthenticateWithPassword(currentPassword)
            if (reauthResult.isFailure) return@launchClubAction reauthResult
            val dataResult = syncRepository.deleteUserDataForAccountDeletion(
                uid = uid,
                clubMemberships = memberships
            )
            if (dataResult.isFailure) return@launchClubAction dataResult
            authRepository.deleteCurrentFirebaseAuthUser()
        }
    }

    fun deleteAccountWithGoogleIdToken(idToken: String) {
        val uid = requireUid() ?: return
        val memberships = stateReader().clubMemberships
        launchClubAction(successMessage = "Tu cuenta ha sido eliminada.") {
            val reauthResult = authRepository.reauthenticateWithGoogleIdToken(idToken)
            if (reauthResult.isFailure) return@launchClubAction reauthResult
            val dataResult = syncRepository.deleteUserDataForAccountDeletion(
                uid = uid,
                clubMemberships = memberships
            )
            if (dataResult.isFailure) return@launchClubAction dataResult
            authRepository.deleteCurrentFirebaseAuthUser()
        }
    }

    private fun launchClubAction(
        successMessage: String? = null,
        onSuccessState: (HipatiaSessionUiState) -> HipatiaSessionUiState = { it },
        block: suspend () -> Result<*>
    ) {
        if (stateReader().isSavingClubAction) return
        stateUpdater { it.copy(isSavingClubAction = true, errorMessage = null) }
        scope.launch {
            try {
                val result = block()
                result.onSuccess {
                    stateUpdater { current ->
                        val updated = onSuccessState(current)
                        if (successMessage != null) updated.copy(infoMessage = successMessage) else updated
                    }
                }.onFailure { err ->
                    postError(err.message ?: "No se pudo completar la acción.")
                }
            } finally {
                stateUpdater { it.copy(isSavingClubAction = false) }
            }
        }
    }

    private fun requireUid(): String? {
        val state = stateReader()
        val uid = state.rawUserDocument?.uid?.takeIf { it.isNotBlank() }
            ?: state.userProfile.uid.takeIf { it.isNotBlank() }
        if (uid == null) {
            postError("Inicia sesión para realizar esta acción.")
        }
        return uid
    }

    private fun currentClubId(): String? {
        val state = stateReader()
        return state.rawUserDocument?.activeClubId?.takeIf { it.isNotBlank() }
            ?: state.userProfile.activeClubId?.takeIf { it.isNotBlank() }
    }

    private fun requireClubId(): String? {
        val clubId = currentClubId()
        if (clubId == null) {
            postError("No hay ningún club activo seleccionado.")
        }
        return clubId
    }

    private fun resolveActorRole(state: HipatiaSessionUiState, uid: String): ClubRole? {
        val fromMember = state.clubMembers
            .firstOrNull { it.uid == uid }
            ?.role
            ?.let(ClubRole::fromWireName)
        return fromMember ?: state.userProfile.clubRole
    }

    private fun resetClubScopedUiState(state: HipatiaSessionUiState): HipatiaSessionUiState {
        thoughtCommentsJob?.cancel()
        thoughtCommentsJob = null
        pollProposalSearchJob?.cancel()
        pollProposalSearchJob = null
        return state.copy(
            activeThoughtIdForComments = null,
            activeThoughtComments = emptyList(),
            pollProposalSearchQuery = "",
            pollProposalSearchResults = emptyList(),
            isSearchingPollProposal = false
        )
    }

    private fun postError(message: String) {
        stateUpdater { it.copy(errorMessage = message) }
    }
}
