package com.uncamporojo.hipatia.data.repository

import android.net.Uri
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.firestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.uncamporojo.hipatia.data.model.BookListItemEmbedded
import com.uncamporojo.hipatia.data.model.ClubBookDocument
import com.uncamporojo.hipatia.data.model.ClubDocument
import com.uncamporojo.hipatia.data.model.ClubEventDocument
import com.uncamporojo.hipatia.data.model.ClubMemberDocument
import com.uncamporojo.hipatia.data.model.InviteCodeDocument
import com.uncamporojo.hipatia.data.model.PollDocument
import com.uncamporojo.hipatia.data.model.PollOptionEmbedded
import com.uncamporojo.hipatia.data.model.PublicProfileDocument
import com.uncamporojo.hipatia.data.model.ShowcaseBookEmbedded
import com.uncamporojo.hipatia.data.model.ThoughtCommentDocument
import com.uncamporojo.hipatia.data.model.ThoughtDocument
import com.uncamporojo.hipatia.data.model.UserBookListDocument
import com.uncamporojo.hipatia.data.model.UserBookRatingDocument
import com.uncamporojo.hipatia.data.model.UserClubMembershipDocument
import com.uncamporojo.hipatia.data.model.UserDocument
import com.uncamporojo.hipatia.data.model.UserReadingStateDocument
import com.uncamporojo.hipatia.data.model.UsernameClaimDocument
import com.uncamporojo.hipatia.domain.club.ClubCalendarUtils
import com.uncamporojo.hipatia.domain.club.ClubDomainRules
import com.uncamporojo.hipatia.domain.club.InviteCodeGenerator
import com.uncamporojo.hipatia.data.model.BetaAccessDocument
import com.uncamporojo.hipatia.domain.club.LeaveClubPolicy
import com.uncamporojo.hipatia.domain.club.PollProposalEntry
import com.uncamporojo.hipatia.domain.club.PollVoteValidationResult
import com.uncamporojo.hipatia.domain.club.ProposalValidationResult
import com.uncamporojo.hipatia.domain.library.BookListRules
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.domain.validation.AuthValidators
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.PollUiModel
import com.uncamporojo.hipatia.ui.model.PublicProfileUiModel
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import com.uncamporojo.hipatia.ui.model.ShowcaseBookUiModel
import com.uncamporojo.hipatia.ui.model.ThoughtPostUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel
import com.uncamporojo.hipatia.ui.model.UserProfileUiModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import java.time.YearMonth
import java.util.UUID

sealed interface BetaAccessObservation {
    data class Loaded(val document: BetaAccessDocument?) : BetaAccessObservation
    data class Error(val cause: Throwable) : BetaAccessObservation
}

data class ClubRealtimeBundle(
    val club: ClubDocument? = null,
    val bookOfTheMonth: BookUiModel? = null,
    val activePoll: PollUiModel? = null,
    val thoughts: List<ThoughtPostUiModel> = emptyList(),
    val events: List<ClubEventUiModel> = emptyList(),
    val readBooks: List<BookUiModel> = emptyList(),
    val downloadedBooks: List<BookUiModel> = emptyList(),
    val catalogBooks: List<BookUiModel> = emptyList(),
    val members: List<ClubMemberDocument> = emptyList(),
    val isCurrentUserRemoved: Boolean = false
)

private data class MembersRealtimeState(
    val members: List<ClubMemberDocument> = emptyList(),
    val isCurrentUserRemoved: Boolean = false
)

class HipatiaSyncRepository(
    private val firestore: FirebaseFirestore = Firebase.firestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
) {

    /**
     * Escucha en tiempo real el estado de acceso a la Beta privada en `beta_access/{uid}`.
     */
    fun observeBetaAccess(uid: String): Flow<BetaAccessObservation> = callbackFlow {
        val registration = firestore.collection("beta_access")
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(BetaAccessObservation.Error(error))
                    return@addSnapshotListener
                }
                val doc = snapshot?.takeIf { it.exists() }?.toObject(BetaAccessDocument::class.java)
                trySend(BetaAccessObservation.Loaded(doc))
            }
        awaitClose { registration.remove() }
    }

    /**
     * Envía una solicitud de acceso a la Beta privada creando `beta_access/{uid}` con `status = "pending"`.
     */
    suspend fun requestBetaAccess(
        uid: String,
        email: String,
        displayName: String
    ): Result<Unit> = runCatchingResult {
        val payload = hashMapOf(
            "uid" to uid,
            "email" to email.trim().take(320),
            "displayName" to displayName.trim().take(80),
            "status" to "pending",
            "requestedAt" to FieldValue.serverTimestamp()
        )
        firestore.collection("beta_access")
            .document(uid)
            .set(payload)
            .await()
        Unit
    }

    /**
     * Escucha constante en tiempo real del documento `users/{uid}`.
     */
    fun observeUserDocument(uid: String): Flow<UserDocument?> = callbackFlow {
        val registration = userDocRef(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                trySend(snapshot?.toObject(UserDocument::class.java))
            }
        awaitClose { registration.remove() }
    }

    /**
     * Observa en tiempo real los estados de lectura personales del usuario (`users/{uid}/reading_states`).
     */
    fun observeUserReadingStates(uid: String): Flow<Map<String, ReaderBookState>> = callbackFlow {
        val registration = userDocRef(uid)
            .collection("reading_states")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val states = LinkedHashMap<String, ReaderBookState>()
                snapshot?.documents?.forEach { docSnap ->
                    val parsed = docSnap.toObject(UserReadingStateDocument::class.java)
                    if (parsed != null && parsed.bookId.isNotBlank()) {
                        states[parsed.bookId] = parsed.toUiModel()
                    }
                }
                trySend(states)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Persiste el estado de lectura personal de un libro en `users/{uid}/reading_states/{safeBookId}`.
     */
    suspend fun upsertUserReadingState(uid: String, state: ReaderBookState): Result<Unit> {
        if (uid.isBlank() || state.bookId.isBlank()) return Result.success(Unit)
        ensureAuthenticatedUid(uid, "guardar el estado de lectura")?.let { return Result.failure(it) }
        val docId = LibrarySanitizer.sanitizeFileName(state.bookId)
        val docRef = userDocRef(uid).collection("reading_states").document(docId)
        return runCatchingResult {
            docRef.set(UserReadingStateDocument.fromUiModel(state), SetOptions.merge()).await()
        }
    }

    /**
     * Sincroniza las preferencias del usuario en `users/{uid}`.
     */
    suspend fun updateUserPreferences(
        uid: String,
        themeMode: String? = null,
        progressDisplayMode: String? = null,
        preferredExportFormat: String? = null,
        notifyNewPolls: Boolean? = null,
        notifyClubSessions: Boolean? = null,
        notifyThoughtReplies: Boolean? = null
    ): Result<Unit> {
        if (uid.isBlank()) return Result.success(Unit)
        ensureAuthenticatedUid(uid, "actualizar las preferencias")?.let { return Result.failure(it) }
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        themeMode?.let { updates["themeMode"] = it }
        progressDisplayMode?.let { updates["progressDisplayMode"] = it }
        preferredExportFormat?.let { updates["preferredExportFormat"] = it }
        notifyNewPolls?.let { updates["notifyNewPolls"] = it }
        notifyClubSessions?.let { updates["notifyClubSessions"] = it }
        notifyThoughtReplies?.let { updates["notifyThoughtReplies"] = it }
        if (updates.size <= 1) return Result.success(Unit)

        return runCatchingResult {
            userDocRef(uid).set(updates, SetOptions.merge()).await()
        }
    }

    /**
     * Observa en tiempo real las membresías multi-club en `users/{uid}/club_memberships`.
     */
    fun observeUserClubMemberships(uid: String): Flow<List<UserClubMembershipDocument>> = callbackFlow {
        val registration = userDocRef(uid)
            .collection("club_memberships")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(UserClubMembershipDocument::class.java) }
                    ?.sortedWith(
                        compareBy<UserClubMembershipDocument>(
                            { it.joinedAt?.seconds ?: Long.MAX_VALUE },
                            { it.clubName.lowercase() }
                        )
                    )
                    .orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Observa en tiempo real las valoraciones personales globales en `users/{uid}/book_ratings`.
     */
    fun observeUserBookRatings(uid: String): Flow<List<UserBookRatingDocument>> = callbackFlow {
        val registration = userDocRef(uid)
            .collection("book_ratings")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(UserBookRatingDocument::class.java) }
                    ?.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Observa en tiempo real las listas de lectura personales en `users/{uid}/book_lists`.
     * Mantiene «Futuras lecturas» siempre en primera posición.
     */
    fun observeUserBookLists(uid: String): Flow<List<UserBookListDocument>> = callbackFlow {
        val registration = userDocRef(uid)
            .collection("book_lists")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(UserBookListDocument::class.java) }
                    ?.sortedWith(
                        compareByDescending<UserBookListDocument> {
                            it.isDefaultFutureReads || it.id == BookListRules.DEFAULT_FUTURE_READS_ID
                        }
                            .thenBy { it.name.lowercase() }
                            .thenBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    )
                    .orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Sincronización constante y simultánea de todos los contenedores de un club (`clubs/{clubId}`).
     */
    fun observeClubRealtimeState(clubId: String, currentUid: String): Flow<ClubRealtimeBundle> {
        val clubRef = clubDocRef(clubId)

        val clubFlow: Flow<ClubDocument?> = callbackFlow {
            val reg = clubRef.addSnapshotListener { snap, error ->
                if (error != null) {
                    if (isActiveUserPermissionDenied(error, currentUid)) {
                        trySend(null)
                    }
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(ClubDocument::class.java))
            }
            awaitClose { reg.remove() }
        }

        val booksFlow: Flow<List<ClubBookDocument>> = callbackFlow {
            val reg = clubRef.collection("books").addSnapshotListener { snap, error ->
                if (error != null) {
                    if (isActiveUserPermissionDenied(error, currentUid)) {
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(ClubBookDocument::class.java) }.orEmpty()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

        val pollsFlow: Flow<List<PollDocument>> = callbackFlow {
            val reg = clubRef.collection("polls").addSnapshotListener { snap, error ->
                if (error != null) {
                    if (isActiveUserPermissionDenied(error, currentUid)) {
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(PollDocument::class.java) }.orEmpty()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

        val thoughtsFlow: Flow<List<ThoughtDocument>> = callbackFlow {
            val reg = clubRef.collection("thoughts").addSnapshotListener { snap, error ->
                if (error != null) {
                    if (isActiveUserPermissionDenied(error, currentUid)) {
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(ThoughtDocument::class.java) }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

        val eventsFlow: Flow<List<ClubEventDocument>> = callbackFlow {
            val reg = clubRef.collection("events").addSnapshotListener { snap, error ->
                if (error != null) {
                    if (isActiveUserPermissionDenied(error, currentUid)) {
                        trySend(emptyList())
                    }
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(ClubEventDocument::class.java) }.orEmpty()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

        val membersFlow: Flow<MembersRealtimeState> = callbackFlow {
            val reg = clubRef.collection("members").addSnapshotListener { snap, error ->
                if (error != null) {
                    if (isActiveUserPermissionDenied(error, currentUid)) {
                        trySend(MembersRealtimeState(members = emptyList(), isCurrentUserRemoved = true))
                    }
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { it.toObject(ClubMemberDocument::class.java) }
                val removed = !snap.metadata.isFromCache &&
                    currentUid.isNotBlank() &&
                    list.none { it.uid == currentUid }
                trySend(MembersRealtimeState(members = list, isCurrentUserRemoved = removed))
            }
            awaitClose { reg.remove() }
        }

        return combine(
            clubFlow,
            booksFlow,
            pollsFlow,
            thoughtsFlow,
            combine(eventsFlow, membersFlow) { events, membersState -> events to membersState }
        ) { clubDoc, books, polls, thoughts, (events, membersState) ->
            val currentBook = books.firstOrNull { it.status == "CURRENT" }?.toUiModel(currentUid)
            val readBooks = books.filter { it.status == "READ" }.map { it.toUiModel(currentUid) }
            val allClubBooks = books.map { it.toUiModel(currentUid) }
            val downloadedBooks = allClubBooks.filter { it.isDownloaded }

            val openPoll = polls
                .filter { it.isOpen }
                .maxByOrNull { it.updatedAt?.seconds ?: 0L }
            val closedPendingPoll = if (openPoll == null) {
                clubDoc?.activePollId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { pollId -> polls.firstOrNull { it.id == pollId && it.options.isNotEmpty() } }
            } else {
                null
            }
            val resolvedPoll = (openPoll ?: closedPendingPoll)?.toUiModel(currentUid)

            val uiThoughts = thoughts.map { it.toUiModel(currentUid) }
            val uiEvents = events
                .map { it.toUiModel() }
                .sortedWith(compareBy<ClubEventUiModel>({ it.yearMonth }, { it.dayOfMonth }, { it.timeLabel }))

            ClubRealtimeBundle(
                club = clubDoc,
                bookOfTheMonth = currentBook,
                activePoll = resolvedPoll,
                thoughts = uiThoughts,
                events = uiEvents,
                readBooks = readBooks,
                downloadedBooks = downloadedBooks,
                catalogBooks = allClubBooks,
                members = membersState.members,
                isCurrentUserRemoved = membersState.isCurrentUserRemoved
            )
        }
    }

    /**
     * Crea un nuevo Club de Lectura asignando al creador el rol `ADMIN` y registrando su membresía multi-club.
     */
    suspend fun createClubWithAdminRole(
        user: UserDocument,
        clubName: String,
        clubDescription: String
    ): Result<ClubDocument> {
        ensureAuthenticatedUid(user.uid, "crear un club")?.let { return Result.failure(it) }
        val cleanName = clubName.trim()
        if (cleanName.length !in 3..100) {
            return Result.failure(IllegalArgumentException("El nombre del club debe tener entre 3 y 100 caracteres."))
        }

        val clubId = "club_${UUID.randomUUID().toString().take(8)}"
        val clubRef = clubDocRef(clubId)
        val memberRef = clubRef.collection("members").document(user.uid)
        val userRef = userDocRef(user.uid)
        val membershipRef = userRef.collection("club_memberships").document(clubId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                var chosenCode: String? = null
                var chosenInviteRef: DocumentReference? = null
                for (attempt in 1..5) {
                    val candidate = InviteCodeGenerator.generate(cleanName)
                    val candidateRef = firestore.collection("invite_codes").document(candidate)
                    if (!tx.get(candidateRef).exists()) {
                        chosenCode = candidate
                        chosenInviteRef = candidateRef
                        break
                    }
                }
                val generatedCode = chosenCode
                    ?: throw IllegalStateException("No se pudo generar un código de invitación único. Inténtalo de nuevo.")
                val inviteRef = chosenInviteRef!!

                val clubDoc = ClubDocument(
                    id = clubId,
                    name = cleanName,
                    description = clubDescription.trim()
                        .ifBlank { "Club de lectura privado en Hipatia" }
                        .take(1000),
                    inviteCode = generatedCode,
                    ownerUid = user.uid,
                    memberCount = 1,
                    currentBookId = null,
                    activePollId = null,
                    isArchived = false,
                    lastRemovedMemberUid = null
                )

                val memberDoc = ClubMemberDocument(
                    uid = user.uid,
                    displayName = user.displayName.take(80),
                    handle = user.handle.take(30),
                    initials = user.initials.ifBlank { "HL" }.take(4),
                    role = ClubRole.ADMIN.name
                )

                val inviteDoc = InviteCodeDocument(
                    code = generatedCode,
                    clubId = clubId,
                    clubName = cleanName,
                    isActive = true,
                    createdByUid = user.uid
                )

                val membershipDoc = UserClubMembershipDocument(
                    clubId = clubId,
                    clubName = cleanName,
                    inviteCode = generatedCode,
                    role = ClubRole.ADMIN.name
                )

                tx.set(clubRef, clubDoc)
                tx.set(memberRef, memberDoc)
                tx.set(inviteRef, inviteDoc)
                tx.set(membershipRef, membershipDoc)
                tx.update(
                    userRef,
                    buildUserActiveClubFields(clubDoc, ClubRole.ADMIN.name) +
                        mapOf("hasCompletedClubOnboarding" to true)
                )

                clubDoc
            }.await()
        }
    }

    /**
     * Une a un usuario a un club existente mediante su código de invitación sin borrar membresías previas.
     */
    suspend fun joinClubByInviteCode(
        user: UserDocument,
        rawInviteCode: String
    ): Result<ClubDocument> {
        ensureAuthenticatedUid(user.uid, "unirse a un club")?.let { return Result.failure(it) }
        val code = rawInviteCode.trim().uppercase()
        if (code.length !in 4..32) {
            return Result.failure(IllegalArgumentException("Introduce un código de invitación válido."))
        }

        val inviteRef = firestore.collection("invite_codes").document(code)
        val userRef = userDocRef(user.uid)

        return runCatchingResult {
            val joinedClubName = firestore.runTransaction { tx ->
                val inviteSnap = tx.get(inviteRef)
                val isInviteActive = inviteSnap.getBoolean("isActive") ?: inviteSnap.getBoolean("active")
                if (!inviteSnap.exists() || isInviteActive == false) {
                    throw IllegalArgumentException("No existe ningún club activo con el código «$code».")
                }

                val clubId = inviteSnap.getString("clubId")
                    ?: throw IllegalStateException("El código de invitación no apunta a un club válido.")
                val inviteClubName = inviteSnap.getString("clubName").orEmpty().ifBlank { "Club Hipatia" }
                val clubRef = clubDocRef(clubId)
                val memberRef = clubRef.collection("members").document(user.uid)
                val membershipRef = userRef.collection("club_memberships").document(clubId)

                val existingMemberSnap = tx.get(memberRef)
                val assignedRole = if (existingMemberSnap.exists()) {
                    existingMemberSnap.getString("role") ?: ClubRole.MEMBER.name
                } else {
                    ClubRole.MEMBER.name
                }

                val memberDoc = ClubMemberDocument(
                    uid = user.uid,
                    displayName = user.displayName.take(80),
                    handle = user.handle.take(30),
                    initials = user.initials.ifBlank { "HL" }.take(4),
                    role = assignedRole
                )

                val membershipDoc = UserClubMembershipDocument(
                    clubId = clubId,
                    clubName = inviteClubName.take(100),
                    inviteCode = code.take(32),
                    role = assignedRole
                )

                if (!existingMemberSnap.exists()) {
                    tx.update(
                        clubRef,
                        mapOf(
                            "memberCount" to FieldValue.increment(1),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(memberRef, memberDoc, SetOptions.merge())
                tx.set(membershipRef, membershipDoc)
                val minimalClub = ClubDocument(
                    id = clubId,
                    name = inviteClubName.take(100),
                    inviteCode = code.take(32)
                )
                tx.update(
                    userRef,
                    buildUserActiveClubFields(minimalClub, assignedRole) +
                        mapOf("hasCompletedClubOnboarding" to true)
                )

                clubId to inviteClubName
            }.await()

            val (clubId, fallbackName) = joinedClubName
            val clubSnap = runCatching { clubDocRef(clubId).get().await() }.getOrNull()
            clubSnap?.toObject(ClubDocument::class.java)
                ?: ClubDocument(
                    id = clubId,
                    name = fallbackName,
                    inviteCode = code.take(32)
                )
        }
    }

    /**
     * Migra silenciosamente cuentas legacy que tenían `activeClubId != null` sin documento en `club_memberships`.
     */
    suspend fun ensureLegacyMembershipMigrated(uid: String, userDoc: UserDocument): Result<Unit> {
        val clubId = userDoc.activeClubId?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        ensureAuthenticatedUid(uid, "migrar la membresía del club")?.let { return Result.failure(it) }

        return runCatchingResult {
            val membershipRef = userDocRef(uid).collection("club_memberships").document(clubId)
            if (membershipRef.get().await().exists()) return@runCatchingResult

            val clubSnap = clubDocRef(clubId).get().await()
            val clubDoc = clubSnap.toObject(ClubDocument::class.java) ?: return@runCatchingResult
            if (clubDoc.isArchived) return@runCatchingResult

            val memberSnap = clubDocRef(clubId).collection("members").document(uid).get().await()
            if (!memberSnap.exists()) return@runCatchingResult

            val resolvedRole = ClubRole.fromWireName(memberSnap.getString("role"))?.name
                ?: ClubRole.fromWireName(userDoc.activeClubRole)?.name
                ?: ClubRole.MEMBER.name
            val resolvedInviteCode = clubDoc.inviteCode
                .ifBlank { userDoc.activeClubInviteCode.orEmpty() }
                .take(32)
            if (resolvedInviteCode.length < 4) return@runCatchingResult

            val membershipDoc = UserClubMembershipDocument(
                clubId = clubId,
                clubName = clubDoc.name.ifBlank { userDoc.activeClubName ?: "Club Hipatia" }.take(100),
                inviteCode = resolvedInviteCode,
                role = resolvedRole
            )
            membershipRef.set(membershipDoc).await()
        }
    }

    /**
     * Cambia el club activo del usuario tras validar que el club no está archivado y la membresía sigue vigente.
     */
    suspend fun switchActiveClub(uid: String, clubId: String): Result<Unit> {
        ensureAuthenticatedUid(uid, "cambiar de club activo")?.let { return Result.failure(it) }
        if (clubId.isBlank()) {
            return Result.failure(IllegalArgumentException("Identificador de club inválido."))
        }

        val clubRef = clubDocRef(clubId)
        val memberRef = clubRef.collection("members").document(uid)
        val userRef = userDocRef(uid)
        val membershipRef = userRef.collection("club_memberships").document(clubId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("El club seleccionado no existe.")
                if (clubDoc.isArchived) {
                    throw IllegalStateException("Este club ha sido archivado.")
                }

                val memberSnap = tx.get(memberRef)
                if (!memberSnap.exists()) {
                    throw IllegalStateException("Ya no perteneces a este club.")
                }

                val role = ClubRole.fromWireName(memberSnap.getString("role"))?.name ?: ClubRole.MEMBER.name
                val membershipSnap = tx.get(membershipRef)
                if (membershipSnap.exists()) {
                    tx.update(
                        membershipRef,
                        mapOf(
                            "clubName" to clubDoc.name.take(100),
                            "inviteCode" to clubDoc.inviteCode.take(32),
                            "role" to role
                        )
                    )
                } else {
                    tx.set(
                        membershipRef,
                        UserClubMembershipDocument(
                            clubId = clubDoc.id,
                            clubName = clubDoc.name.take(100),
                            inviteCode = clubDoc.inviteCode.take(32),
                            role = role
                        )
                    )
                }

                tx.update(
                    userRef,
                    buildUserActiveClubFields(clubDoc, role) +
                        mapOf("hasCompletedClubOnboarding" to true)
                )
            }.await()
        }
    }

    /**
     * Sincroniza en `users/{uid}` y `users/{uid}/club_memberships/{clubId}` los cambios de nombre,
     * código de invitación o rol observados en el club activo.
     */
    suspend fun syncMembershipSnapshotIfChanged(
        uid: String,
        club: ClubDocument,
        role: ClubRole
    ): Result<Unit> {
        if (uid.isBlank() || club.id.isBlank()) return Result.success(Unit)
        ensureAuthenticatedUid(uid, "sincronizar la membresía")?.let { return Result.failure(it) }

        return runCatchingResult {
            val userRef = userDocRef(uid)
            val membershipRef = userRef.collection("club_memberships").document(club.id)
            val userSnap = userRef.get().await()
            val userDoc = userSnap.toObject(UserDocument::class.java)
            val membershipSnap = membershipRef.get().await()
            val membershipDoc = membershipSnap.toObject(UserClubMembershipDocument::class.java)

            if (userDoc != null && userDoc.activeClubId == club.id) {
                val userNeedsUpdate = userDoc.activeClubName != club.name ||
                    userDoc.activeClubInviteCode != club.inviteCode ||
                    userDoc.activeClubRole != role.name
                if (userNeedsUpdate) {
                    userRef.update(buildUserActiveClubFields(club, role.name)).await()
                }
            }

            if (club.inviteCode.length >= 4) {
                if (!membershipSnap.exists()) {
                    membershipRef.set(
                        UserClubMembershipDocument(
                            clubId = club.id,
                            clubName = club.name.take(100),
                            inviteCode = club.inviteCode.take(32),
                            role = role.name
                        )
                    ).await()
                } else if (membershipDoc != null &&
                    (membershipDoc.clubName != club.name ||
                        membershipDoc.inviteCode != club.inviteCode ||
                        membershipDoc.role != role.name)
                ) {
                    membershipRef.update(
                        mapOf(
                            "clubName" to club.name.take(100),
                            "inviteCode" to club.inviteCode.take(32),
                            "role" to role.name
                        )
                    ).await()
                }
            }
        }
    }

    /**
     * Transfiere la propiedad (`ownerUid`) del club a otro miembro con rol `ADMIN`.
     */
    suspend fun transferClubOwnership(
        clubId: String,
        currentOwnerUid: String,
        newOwnerUid: String
    ): Result<Unit> {
        ensureAuthenticatedUid(currentOwnerUid, "transferir la propiedad del club")?.let {
            return Result.failure(it)
        }
        val clubRef = clubDocRef(clubId)
        val newOwnerMemberRef = clubRef.collection("members").document(newOwnerUid)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("El club no existe.")
                val targetMemberSnap = tx.get(newOwnerMemberRef)
                if (!targetMemberSnap.exists()) {
                    throw IllegalStateException("El miembro seleccionado no pertenece al club.")
                }
                val targetRole = ClubRole.fromWireName(targetMemberSnap.getString("role"))
                    ?: ClubRole.MEMBER
                if (!ClubDomainRules.canTransferOwnership(
                        actorUid = currentOwnerUid,
                        ownerUid = clubDoc.ownerUid,
                        targetUid = newOwnerUid,
                        targetRole = targetRole
                    )
                ) {
                    throw SecurityException("Solo el fundador puede transferir la propiedad a otro administrador activo.")
                }

                tx.update(
                    clubRef,
                    mapOf(
                        "ownerUid" to newOwnerUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    /**
     * Permite saltar el onboarding inicial dejando `activeClubId = null`.
     */
    suspend fun skipClubOnboarding(uid: String): Result<Unit> {
        ensureAuthenticatedUid(uid, "omitir el onboarding del club")?.let { return Result.failure(it) }
        return runCatchingResult {
            userDocRef(uid)
                .update(
                    mapOf(
                        "hasCompletedClubOnboarding" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }
    }

    /**
     * Abandona el club activo respetando `ClubDomainRules.evaluateLeaveAction`.
     * Si el usuario es fundador (`ownerUid`) con `memberCount > 1`, requiere un `successorOwnerUid` (`ADMIN`)
     * para transferir la propiedad y salir atómicamente en la misma transacción.
     */
    suspend fun leaveCurrentClub(
        uid: String,
        successorOwnerUid: String? = null
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "abandonar el club")?.let { return Result.failure(it) }

        return runCatchingResult {
            val userRef = userDocRef(uid)
            val userSnap = userRef.get().await()
            val clubId = userSnap.getString("activeClubId")
            if (clubId.isNullOrBlank()) {
                userRef.update(buildUserActiveClubFields(null, null)).await()
                return@runCatchingResult
            }

            val clubRef = clubDocRef(clubId)
            val memberRef = clubRef.collection("members").document(uid)
            val membershipRef = userRef.collection("club_memberships").document(clubId)

            val membersSnapshot = clubRef.collection("members").get().await()
            val adminCount = membersSnapshot.documents.count {
                ClubRole.fromWireName(it.getString("role")) == ClubRole.ADMIN
            }
            val candidateClubIds = queryCandidateClubIds(uid, excludedClubId = clubId)

            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val memberSnap = tx.get(memberRef)
                val successorSnap = successorOwnerUid?.takeIf { it.isNotBlank() }?.let {
                    tx.get(clubRef.collection("members").document(it))
                }
                val (nextClub, nextRole) = resolveNextActiveClubInTx(tx, uid, candidateClubIds)

                if (!clubSnap.exists() || !memberSnap.exists()) {
                    tx.delete(membershipRef)
                    tx.update(userRef, buildUserActiveClubFields(nextClub, nextRole))
                    return@runTransaction
                }

                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("No se encontró el club actual.")
                val currentRole = ClubRole.fromWireName(memberSnap.getString("role"))
                val isOwner = clubDoc.ownerUid == uid
                val policy = ClubDomainRules.evaluateLeaveAction(
                    memberCount = clubDoc.memberCount,
                    currentRole = currentRole,
                    adminCount = adminCount,
                    isOwner = isOwner
                )

                when (policy) {
                    LeaveClubPolicy.DELETE_LAST_MEMBER -> {
                        throw IllegalStateException("Eres el último miembro del club. Usa «Eliminar club y salir» para borrarlo definitivamente.")
                    }
                    LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN -> {
                        throw IllegalStateException("Debes nombrar a otro administrador antes de abandonar el club.")
                    }
                    LeaveClubPolicy.REQUIRE_TRANSFER_OWNERSHIP -> {
                        val targetUid = successorOwnerUid?.takeIf { it.isNotBlank() }
                            ?: throw IllegalStateException(
                                "Como fundador, debes transferir la propiedad a otro administrador antes de salir."
                            )
                        val targetSnap = successorSnap
                            ?: throw IllegalStateException("No se pudo verificar el administrador sucesor.")
                        if (!targetSnap.exists()) {
                            throw IllegalStateException("El administrador sucesor seleccionado no pertenece al club.")
                        }
                        val targetRole = ClubRole.fromWireName(targetSnap.getString("role"))
                            ?: ClubRole.MEMBER
                        if (!ClubDomainRules.canTransferOwnership(uid, clubDoc.ownerUid, targetUid, targetRole)) {
                            throw IllegalArgumentException("El sucesor debe ser otro administrador activo del club.")
                        }
                        tx.delete(memberRef)
                        tx.update(
                            clubRef,
                            mapOf(
                                "ownerUid" to targetUid,
                                "memberCount" to (clubDoc.memberCount - 1).coerceAtLeast(1),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    LeaveClubPolicy.ALLOW_LEAVE -> {
                        tx.delete(memberRef)
                        tx.update(
                            clubRef,
                            mapOf(
                                "memberCount" to (clubDoc.memberCount - 1).coerceAtLeast(1),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.delete(membershipRef)
                tx.update(userRef, buildUserActiveClubFields(nextClub, nextRole))
            }.await()
        }
    }

    /**
     * Elimina definitivamente un club cuando queda un único miembro (`memberCount == 1`) con rol `ADMIN`:
     * 1) Valida `memberCount == 1` + rol `ADMIN` y desactiva `invite_codes/{code}` para impedir nuevas entradas.
     * 2) Limpia en lotes paginados (`<= 400` ops) `thoughts/{id}/comments`, `thoughts`, `polls`, `books` y `events`
     *    mientras `members/{uid}` todavía existe.
     * 3) En transacción final revalida `memberCount == 1`, borra `members/{uid}`, `clubs/{clubId}`,
     *    `users/{uid}/club_memberships/{clubId}` y actualiza `users/{uid}` al siguiente club o `null`.
     */
    suspend fun deleteClubAsLastMember(uid: String, clubId: String): Result<Unit> {
        ensureAuthenticatedUid(uid, "eliminar el club")?.let { return Result.failure(it) }
        if (clubId.isBlank()) {
            return Result.failure(IllegalArgumentException("Identificador de club inválido."))
        }

        val clubRef = clubDocRef(clubId)
        val memberRef = clubRef.collection("members").document(uid)
        val userRef = userDocRef(uid)
        val membershipRef = userRef.collection("club_memberships").document(clubId)

        return runCatchingResult {
            // Paso 1: validar último miembro ADMIN y desactivar invite_codes/{code}
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("El club no existe.")
                val memberSnap = tx.get(memberRef)
                if (!memberSnap.exists()) {
                    throw IllegalStateException("No eres miembro activo de este club.")
                }
                val memberRole = ClubRole.fromWireName(memberSnap.getString("role"))
                if (memberRole != ClubRole.ADMIN) {
                    throw SecurityException("Solo un administrador puede eliminar el club.")
                }
                if (clubDoc.memberCount != 1) {
                    throw IllegalStateException("Solo puedes eliminar el club cuando eres el único miembro restante.")
                }

                val inviteSnap = clubDoc.inviteCode
                    .takeIf { it.isNotBlank() }
                    ?.let { tx.get(firestore.collection("invite_codes").document(it)) }

                if (inviteSnap?.exists() == true) {
                    tx.update(inviteSnap.reference, mapOf("isActive" to false, "active" to false))
                }
            }.await()

            // Paso 2: limpieza paginada en lotes <= 400 operaciones mientras members/{uid} todavía existe
            deleteClubThoughtsAndCommentsInBatches(clubRef)
            deleteCollectionInBatches(clubRef.collection("polls"))
            deleteCollectionInBatches(clubRef.collection("books"))
            deleteCollectionInBatches(clubRef.collection("events"))

            // Paso 3: transacción final de borrado del miembro, club y membresía + salto al siguiente club
            val candidateClubIds = queryCandidateClubIds(uid, excludedClubId = clubId)

            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("El club no existe.")
                val memberSnap = tx.get(memberRef)
                if (!memberSnap.exists()) {
                    throw IllegalStateException("No eres miembro activo de este club.")
                }
                val memberRole = ClubRole.fromWireName(memberSnap.getString("role"))
                if (memberRole != ClubRole.ADMIN) {
                    throw SecurityException("Solo un administrador puede eliminar el club.")
                }
                if (clubDoc.memberCount != 1) {
                    throw IllegalStateException("No se puede eliminar el club porque se ha unido otro miembro.")
                }

                val (nextClub, nextRole) = resolveNextActiveClubInTx(tx, uid, candidateClubIds)

                tx.delete(memberRef)
                tx.delete(clubRef)
                tx.delete(membershipRef)
                tx.update(userRef, buildUserActiveClubFields(nextClub, nextRole))
            }.await()
        }
    }

    /**
     * Limpia la membresía local cuando el usuario ha sido expulsado de `removedClubId`
     * y cambia `activeClubId` al siguiente club disponible o a `null`.
     */
    suspend fun handleRemovedFromClub(uid: String, removedClubId: String): Result<String?> {
        ensureAuthenticatedUid(uid, "limpiar la membresía")?.let { return Result.failure(it) }
        if (removedClubId.isBlank()) return Result.success(null)

        val userRef = userDocRef(uid)
        val membershipRef = userRef.collection("club_memberships").document(removedClubId)

        return runCatchingResult {
            val candidateClubIds = queryCandidateClubIds(uid, excludedClubId = removedClubId)

            firestore.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val currentActiveId = userSnap.getString("activeClubId")
                val (nextClub, nextRole) = resolveNextActiveClubInTx(tx, uid, candidateClubIds)

                tx.delete(membershipRef)
                if (currentActiveId == removedClubId) {
                    tx.update(userRef, buildUserActiveClubFields(nextClub, nextRole))
                    nextClub?.id
                } else {
                    currentActiveId
                }
            }.await()
        }
    }

    /**
     * Guarda o actualiza la valoración (`0.5..5.0`) y nota opcional de un libro en
     * `users/{uid}/book_ratings/{ratingKey}` y, si pertenece al club activo
     * (`clubs/{clubId}/books/{book.id}`), sincroniza `ratingsByUser[uid]` y `reviewNotesByUser[uid]`.
     */
    suspend fun upsertBookRating(
        uid: String,
        clubId: String?,
        book: BookUiModel,
        rating: Float,
        reviewNote: String = ""
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "guardar la valoración")?.let { return Result.failure(it) }
        val normalizedRating = ClubDomainRules.normalizeHalfStarRating(rating)
        val cleanNote = BookListRules.normalizeReviewNote(reviewNote)
        val ratingKey = BookRatingKey.from(book.md5Hash, book.title, book.author).take(128)
        val safeBookId = resolveSafeClubBookId(book)
        val safeTitle = book.title.trim().ifBlank { "Libro sin título" }.take(300)
        val safeAuthor = book.author.trim().take(200)
        val safeCoverUrl = sanitizeCoverUrl(book.coverUrl)

        val userRatingRef = userDocRef(uid).collection("book_ratings").document(ratingKey)
        val clubBookRef = clubId?.takeIf { it.isNotBlank() }?.let { cid ->
            clubDocRef(cid).collection("books").document(safeBookId)
        }

        val ratingDoc = UserBookRatingDocument(
            ratingKey = ratingKey,
            bookId = safeBookId,
            title = safeTitle,
            author = safeAuthor,
            coverUrl = safeCoverUrl,
            rating = normalizedRating,
            reviewNote = cleanNote
        )

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubBookSnap = clubBookRef?.let { tx.get(it) }
                tx.set(userRatingRef, ratingDoc)
                if (clubBookSnap != null && clubBookSnap.exists() && clubBookRef != null) {
                    val clubUpdates = mutableMapOf<String, Any>(
                        "ratingsByUser.$uid" to normalizedRating,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val existingNotes = clubBookSnap.get("reviewNotesByUser") as? Map<*, *>
                    if (cleanNote.isNotBlank()) {
                        clubUpdates["reviewNotesByUser.$uid"] = cleanNote
                    } else if (existingNotes?.containsKey(uid) == true) {
                        clubUpdates["reviewNotesByUser.$uid"] = FieldValue.delete()
                    }
                    tx.update(clubBookRef, clubUpdates)
                }
            }.await()
        }
    }

    /**
     * Elimina la valoración y reseña personal de un libro en `users/{uid}/book_ratings/{ratingKey}`
     * y, si pertenece al club activo, elimina `ratingsByUser.$uid` y `reviewNotesByUser.$uid`.
     */
    suspend fun deleteBookRating(
        uid: String,
        clubId: String?,
        book: BookUiModel
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "eliminar la valoración")?.let { return Result.failure(it) }
        val ratingKey = BookRatingKey.from(book.md5Hash, book.title, book.author).take(128)
        val safeBookId = resolveSafeClubBookId(book)
        val userRatingRef = userDocRef(uid).collection("book_ratings").document(ratingKey)
        val clubBookRef = clubId?.takeIf { it.isNotBlank() }?.let { cid ->
            clubDocRef(cid).collection("books").document(safeBookId)
        }

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubBookSnap = clubBookRef?.let { tx.get(it) }
                tx.delete(userRatingRef)
                if (clubBookSnap != null && clubBookSnap.exists() && clubBookRef != null) {
                    tx.update(
                        clubBookRef,
                        mapOf(
                            "ratingsByUser.$uid" to FieldValue.delete(),
                            "reviewNotesByUser.$uid" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
        }
    }

    /**
     * Crea de forma idempotente la lista por defecto «Futuras lecturas» (`list_future_reads`) si no existe.
     */
    suspend fun ensureDefaultFutureReadsList(uid: String): Result<Unit> {
        ensureAuthenticatedUid(uid, "inicializar la lista de futuras lecturas")?.let { return Result.failure(it) }
        val listRef = userDocRef(uid)
            .collection("book_lists")
            .document(BookListRules.DEFAULT_FUTURE_READS_ID)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val snap = tx.get(listRef)
                if (!snap.exists()) {
                    tx.set(
                        listRef,
                        UserBookListDocument(
                            id = BookListRules.DEFAULT_FUTURE_READS_ID,
                            ownerUid = uid,
                            name = "Futuras lecturas",
                            description = "Libros guardados para leer más adelante.",
                            visibility = BookListVisibility.PRIVATE.name,
                            sharedClubId = null,
                            isDefaultFutureReads = true,
                            items = emptyList()
                        )
                    )
                }
            }.await()
        }
    }

    /**
     * Crea una nueva lista de lectura personal con control de privacidad (`PRIVATE`, `CLUB`, `PUBLIC`).
     */
    suspend fun createBookList(
        uid: String,
        name: String,
        description: String = "",
        visibility: BookListVisibility = BookListVisibility.PRIVATE,
        sharedClubId: String? = null
    ): Result<UserBookListDocument> {
        ensureAuthenticatedUid(uid, "crear la lista")?.let { return Result.failure(it) }
        val cleanName = BookListRules.normalizeListName(name)
            ?: return Result.failure(
                IllegalArgumentException("El nombre de la lista es obligatorio (máximo ${BookListRules.MAX_LIST_NAME_LENGTH} caracteres).")
            )
        val cleanDescription = description.trim().take(300)
        val cleanClubId = sharedClubId?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
        if (visibility == BookListVisibility.CLUB && cleanClubId == null) {
            return Result.failure(IllegalArgumentException("Debes seleccionar un club activo para compartir esta lista."))
        }
        val effectiveSharedClubId = if (visibility == BookListVisibility.CLUB) cleanClubId else null
        val listId = "list_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val listDoc = UserBookListDocument(
            id = listId,
            ownerUid = uid,
            name = cleanName,
            description = cleanDescription,
            visibility = visibility.name,
            sharedClubId = effectiveSharedClubId,
            isDefaultFutureReads = false,
            items = emptyList()
        )

        return runCatchingResult {
            userDocRef(uid).collection("book_lists").document(listId).set(listDoc).await()
            listDoc
        }
    }

    /**
     * Actualiza metadatos y privacidad de una lista existente manteniendo intactos `id`, `ownerUid` y `createdAt`.
     */
    suspend fun updateBookList(
        uid: String,
        listId: String,
        name: String,
        description: String = "",
        visibility: BookListVisibility = BookListVisibility.PRIVATE,
        sharedClubId: String? = null
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "actualizar la lista")?.let { return Result.failure(it) }
        val cleanListId = listId.trim()
        if (cleanListId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Lista no válida."))
        }
        val cleanName = BookListRules.normalizeListName(name)
            ?: return Result.failure(
                IllegalArgumentException("El nombre de la lista es obligatorio (máximo ${BookListRules.MAX_LIST_NAME_LENGTH} caracteres).")
            )
        val cleanDescription = description.trim().take(300)
        val cleanClubId = sharedClubId?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
        if (visibility == BookListVisibility.CLUB && cleanClubId == null) {
            return Result.failure(IllegalArgumentException("Debes seleccionar un club activo para compartir esta lista."))
        }
        val effectiveSharedClubId: String? = if (visibility == BookListVisibility.CLUB) cleanClubId else null

        val listRef = userDocRef(uid).collection("book_lists").document(cleanListId)
        return runCatchingResult {
            listRef.update(
                mapOf(
                    "name" to cleanName,
                    "description" to cleanDescription,
                    "visibility" to visibility.name,
                    "sharedClubId" to effectiveSharedClubId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    /**
     * Elimina una lista personalizada. Nunca permite borrar la lista por defecto «Futuras lecturas».
     */
    suspend fun deleteBookList(
        uid: String,
        listId: String
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "eliminar la lista")?.let { return Result.failure(it) }
        val cleanListId = listId.trim()
        if (cleanListId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Lista no válida."))
        }
        if (cleanListId == BookListRules.DEFAULT_FUTURE_READS_ID) {
            return Result.failure(IllegalStateException("La lista «Futuras lecturas» no se puede eliminar."))
        }
        val listRef = userDocRef(uid).collection("book_lists").document(cleanListId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val snap = tx.get(listRef)
                val listDoc = snap.toObject(UserBookListDocument::class.java)
                    ?: throw IllegalStateException("No se encontró la lista.")
                val isDefault = listDoc.isDefaultFutureReads || listDoc.id == BookListRules.DEFAULT_FUTURE_READS_ID
                if (!BookListRules.canDeleteList(isDefault)) {
                    throw IllegalStateException("La lista «Futuras lecturas» no se puede eliminar.")
                }
                tx.delete(listRef)
            }.await()
        }
    }

    /**
     * Añade o quita un libro de una lista usando `BookRatingKey` para evitar duplicados.
     * Devuelve `true` si se añadió y `false` si se quitó.
     */
    suspend fun toggleBookInList(
        uid: String,
        listId: String,
        book: BookUiModel
    ): Result<Boolean> {
        ensureAuthenticatedUid(uid, "actualizar la lista")?.let { return Result.failure(it) }
        val cleanListId = listId.trim()
        if (cleanListId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Lista no válida."))
        }

        val ratingKey = BookRatingKey.from(book.md5Hash, book.title, book.author).take(128)
        val safeBookId = resolveSafeClubBookId(book)
        val safeTitle = book.title.trim().ifBlank { "Libro sin título" }.take(300)
        val safeAuthor = book.author.trim().take(200)
        val safeCoverUrl = sanitizeCoverUrl(book.coverUrl)
        val listRef = userDocRef(uid).collection("book_lists").document(cleanListId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val snap = tx.get(listRef)
                val newItem = BookListItemEmbedded(
                    ratingKey = ratingKey,
                    bookId = safeBookId,
                    title = safeTitle,
                    author = safeAuthor,
                    coverUrl = safeCoverUrl,
                    addedAtMs = System.currentTimeMillis()
                )
                if (!snap.exists()) {
                    if (cleanListId == BookListRules.DEFAULT_FUTURE_READS_ID) {
                        tx.set(
                            listRef,
                            UserBookListDocument(
                                id = BookListRules.DEFAULT_FUTURE_READS_ID,
                                ownerUid = uid,
                                name = "Futuras lecturas",
                                description = "Libros guardados para leer más adelante.",
                                visibility = BookListVisibility.PRIVATE.name,
                                sharedClubId = null,
                                isDefaultFutureReads = true,
                                items = listOf(newItem)
                            )
                        )
                        return@runTransaction true
                    }
                    throw IllegalStateException("No se encontró la lista.")
                }

                val currentDoc = snap.toObject(UserBookListDocument::class.java)
                    ?: throw IllegalStateException("No se pudo leer la lista.")
                val alreadyPresent = currentDoc.items.any { it.ratingKey == ratingKey }
                val updatedItems = if (alreadyPresent) {
                    currentDoc.items.filterNot { it.ratingKey == ratingKey }
                } else {
                    if (currentDoc.items.size >= BookListRules.MAX_LIST_ITEMS) {
                        throw IllegalStateException(
                            "La lista alcanzó el límite máximo de ${BookListRules.MAX_LIST_ITEMS} libros."
                        )
                    }
                    currentDoc.items + newItem
                }
                tx.update(
                    listRef,
                    mapOf(
                        "items" to updatedItems,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                !alreadyPresent
            }.await()
        }
    }

    /**
     * Actualiza nombre (solo `ADMIN`) y/o descripción (`ADMIN`/`SUPERVISOR`) del club.
     */
    suspend fun updateClubMetadata(
        clubId: String,
        name: String?,
        description: String
    ): Result<Unit> {
        val actorUid = auth.currentUser?.uid
            ?: return Result.failure(SecurityException("Sesión no autorizada para actualizar el club."))
        val cleanDescription = description.trim().take(1000)
        val cleanName = name?.trim()
        if (cleanName != null && cleanName.length !in 3..100) {
            return Result.failure(IllegalArgumentException("El nombre del club debe tener entre 3 y 100 caracteres."))
        }

        val clubRef = clubDocRef(clubId)
        val actorMemberRef = clubRef.collection("members").document(actorUid)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("No se encontró el club.")
                val actorMemberSnap = tx.get(actorMemberRef)
                val actorRole = ClubRole.fromWireName(actorMemberSnap.getString("role"))
                if (actorRole != ClubRole.ADMIN && actorRole != ClubRole.SUPERVISOR) {
                    throw SecurityException("No tienes permisos para editar este club.")
                }

                val inviteSnap = if (cleanName != null && cleanName != clubDoc.name && clubDoc.inviteCode.isNotBlank()) {
                    tx.get(firestore.collection("invite_codes").document(clubDoc.inviteCode))
                } else {
                    null
                }

                val updates = mutableMapOf<String, Any>(
                    "description" to cleanDescription,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanName != null) {
                    if (actorRole != ClubRole.ADMIN) {
                        throw SecurityException("Solo un administrador puede cambiar el nombre del club.")
                    }
                    updates["name"] = cleanName
                }

                tx.update(clubRef, updates)
                if (cleanName != null && inviteSnap?.exists() == true) {
                    tx.update(inviteSnap.reference, mapOf("clubName" to cleanName))
                }
            }.await()
        }
    }

    /**
     * Regenera el código de invitación del club desactivando el anterior y reservando uno nuevo
     * único y autogenerado en transacción.
     */
    suspend fun rotateInviteCode(
        clubId: String,
        actorUid: String
    ): Result<String> {
        ensureAuthenticatedUid(actorUid, "regenerar el código de invitación")?.let { return Result.failure(it) }
        val clubRef = clubDocRef(clubId)
        val actorMemberRef = clubRef.collection("members").document(actorUid)
        val userRef = userDocRef(actorUid)
        val membershipRef = userRef.collection("club_memberships").document(clubId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("No se encontró el club.")
                val actorMemberSnap = tx.get(actorMemberRef)
                val actorRole = ClubRole.fromWireName(actorMemberSnap.getString("role"))
                if (actorRole != ClubRole.ADMIN) {
                    throw SecurityException("Solo un administrador puede regenerar el código de invitación.")
                }

                val oldInviteSnap = clubDoc.inviteCode
                    .takeIf { it.isNotBlank() }
                    ?.let { tx.get(firestore.collection("invite_codes").document(it)) }
                val userSnap = tx.get(userRef)
                val membershipSnap = tx.get(membershipRef)

                var chosenCode: String? = null
                var chosenInviteRef: DocumentReference? = null
                for (attempt in 1..5) {
                    val candidate = InviteCodeGenerator.generate(clubDoc.name)
                    if (candidate == clubDoc.inviteCode) continue
                    val candidateRef = firestore.collection("invite_codes").document(candidate)
                    if (!tx.get(candidateRef).exists()) {
                        chosenCode = candidate
                        chosenInviteRef = candidateRef
                        break
                    }
                }
                val newCode = chosenCode
                    ?: throw IllegalStateException("No se pudo generar un código de invitación único. Inténtalo de nuevo.")
                val newInviteRef = chosenInviteRef!!

                if (oldInviteSnap?.exists() == true) {
                    tx.update(oldInviteSnap.reference, mapOf("isActive" to false, "active" to false))
                }

                tx.set(
                    newInviteRef,
                    InviteCodeDocument(
                        code = newCode,
                        clubId = clubId,
                        clubName = clubDoc.name.take(100),
                        isActive = true,
                        createdByUid = actorUid
                    )
                )
                tx.update(
                    clubRef,
                    mapOf(
                        "inviteCode" to newCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (membershipSnap.exists()) {
                    tx.update(membershipRef, mapOf("inviteCode" to newCode))
                }
                if (userSnap.exists() && userSnap.getString("activeClubId") == clubId) {
                    tx.update(
                        userRef,
                        mapOf(
                            "activeClubInviteCode" to newCode,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                newCode
            }.await()
        }
    }

    /**
     * Cambia el rol de un miembro (`ADMIN` únicamente; protege a `ownerUid` y auto-edición).
     */
    suspend fun updateMemberRole(
        clubId: String,
        targetUid: String,
        newRole: ClubRole
    ): Result<Unit> {
        val actorUid = auth.currentUser?.uid
            ?: return Result.failure(SecurityException("Sesión no autorizada para cambiar roles."))
        val clubRef = clubDocRef(clubId)
        val actorMemberRef = clubRef.collection("members").document(actorUid)
        val targetMemberRef = clubRef.collection("members").document(targetUid)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("El club no existe.")
                val actorMemberSnap = tx.get(actorMemberRef)
                val targetMemberSnap = tx.get(targetMemberRef)
                if (!targetMemberSnap.exists()) {
                    throw IllegalStateException("El miembro no pertenece al club.")
                }

                val actorRole = ClubRole.fromWireName(actorMemberSnap.getString("role"))
                val targetRole = ClubRole.fromWireName(targetMemberSnap.getString("role")) ?: ClubRole.MEMBER
                if (!ClubDomainRules.canManageMemberRole(actorRole, actorUid, targetUid, targetRole, clubDoc.ownerUid)) {
                    throw SecurityException("No tienes permisos para modificar el rol de este miembro.")
                }

                tx.update(targetMemberRef, mapOf("role" to newRole.name))
            }.await()
        }
    }

    /**
     * Expulsa a un miembro del club protegiendo `ownerUid`, registrando `lastRemovedMemberUid`
     * y decrementando `memberCount` en `-1` de forma atómica.
     */
    suspend fun removeClubMember(clubId: String, targetUid: String): Result<Unit> {
        val actorUid = auth.currentUser?.uid
            ?: return Result.failure(SecurityException("Sesión no autorizada para expulsar miembros."))
        val clubRef = clubDocRef(clubId)
        val actorMemberRef = clubRef.collection("members").document(actorUid)
        val targetMemberRef = clubRef.collection("members").document(targetUid)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val clubDoc = clubSnap.toObject(ClubDocument::class.java)
                    ?: throw IllegalStateException("El club no existe.")
                val actorMemberSnap = tx.get(actorMemberRef)
                val targetMemberSnap = tx.get(targetMemberRef)
                if (!targetMemberSnap.exists()) {
                    throw IllegalStateException("El miembro ya no pertenece al club.")
                }

                val actorRole = ClubRole.fromWireName(actorMemberSnap.getString("role"))
                val targetRole = ClubRole.fromWireName(targetMemberSnap.getString("role")) ?: ClubRole.MEMBER
                if (!ClubDomainRules.canRemoveMember(actorRole, actorUid, targetUid, targetRole, clubDoc.ownerUid)) {
                    throw SecurityException("No tienes permisos para expulsar a este miembro.")
                }
                if (clubDoc.memberCount <= 1) {
                    throw IllegalStateException("No se puede reducir el número de miembros por debajo de 1.")
                }

                tx.delete(targetMemberRef)
                tx.update(
                    clubRef,
                    mapOf(
                        "memberCount" to (clubDoc.memberCount - 1),
                        "lastRemovedMemberUid" to targetUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    /**
     * Fija un libro como Libro del Mes (`CURRENT`), pasando el `CURRENT` anterior a `READ`
     * (si `markPreviousAsRead = true`) o a `CATALOG`, y actualizando `clubs/{clubId}.currentBookId`.
     */
    suspend fun setClubCurrentBook(
        clubId: String,
        book: BookUiModel,
        chapterGoal: String,
        markPreviousAsRead: Boolean
    ): Result<Unit> {
        val clubRef = clubDocRef(clubId)
        val targetBookId = resolveSafeClubBookId(book)

        return runCatchingResult {
            val previousCurrentIds = clubRef.collection("books")
                .whereEqualTo("status", "CURRENT")
                .get()
                .await()
                .documents
                .map { it.id }
                .filter { it != targetBookId }

            firestore.runTransaction { tx ->
                applyBookAsCurrentInTransaction(
                    tx = tx,
                    clubRef = clubRef,
                    previousCurrentBookIds = previousCurrentIds,
                    targetBook = book,
                    targetBookId = targetBookId,
                    chapterGoal = chapterGoal,
                    markPreviousAsRead = markPreviousAsRead,
                    extraClubUpdates = emptyMap()
                )
            }.await()
        }
    }

    /**
     * Marca un libro del club como `READ` con su etiqueta de mes y limpia `currentBookId` si correspondía.
     */
    suspend fun markClubBookAsRead(
        clubId: String,
        bookId: String,
        readMonthLabel: String
    ): Result<Unit> {
        if (bookId.isBlank()) {
            return Result.failure(IllegalArgumentException("Identificador de libro inválido."))
        }
        val clubRef = clubDocRef(clubId)
        val bookRef = clubRef.collection("books").document(bookId)
        val safeMonthLabel = readMonthLabel.trim()
            .ifBlank { currentMonthDisplayLabel() }
            .take(50)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val clubSnap = tx.get(clubRef)
                val bookSnap = tx.get(bookRef)
                if (!bookSnap.exists()) {
                    throw IllegalStateException("No se encontró el libro en el club.")
                }

                tx.update(
                    bookRef,
                    mapOf(
                        "status" to "READ",
                        "readMonthLabel" to safeMonthLabel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (clubSnap.getString("currentBookId") == bookId) {
                    tx.update(
                        clubRef,
                        mapOf(
                            "currentBookId" to null,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
        }
    }

    /**
     * Crea una nueva encuesta en el club, cierra encuestas abiertas previas y actualiza `activePollId`.
     */
    suspend fun createPoll(
        clubId: String,
        title: String,
        deadlineLabel: String,
        deadlineDateIso: String? = null,
        initialBooks: List<BookUiModel>
    ): Result<Unit> {
        val actorUid = auth.currentUser?.uid
            ?: return Result.failure(SecurityException("Sesión no autorizada para crear encuestas."))
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("El título de la encuesta es obligatorio."))
        }

        val clubRef = clubDocRef(clubId)
        val pollId = "poll_${UUID.randomUUID().toString().take(8)}"
        val pollRef = clubRef.collection("polls").document(pollId)
        val seedProposerId = "seed_$actorUid".take(128)
        val initialOptions = initialBooks.take(20).mapIndexed { index, book ->
            PollOptionEmbedded(
                id = "opt_${index}_${UUID.randomUUID().toString().take(6)}",
                bookId = resolveSafeClubBookId(book),
                title = book.title.trim().ifBlank { "Libro" }.take(300),
                author = book.author.trim().take(200),
                genre = book.genre.trim().take(100),
                synopsis = book.synopsis.trim().take(5000),
                pages = book.pages.coerceIn(0, 50000),
                proposedByUid = seedProposerId,
                coverUrl = sanitizeCoverUrl(book.coverUrl),
                ratingKey = BookRatingKey.from(book.md5Hash, book.title, book.author).take(128)
            )
        }

        val pollDoc = PollDocument(
            id = pollId,
            title = cleanTitle.take(200),
            deadlineLabel = deadlineLabel.trim().take(80),
            isOpen = true,
            options = initialOptions,
            votesByUser = emptyMap(),
            proposalsByUser = emptyMap()
        )

        return runCatchingResult {
            val existingOpenPolls = clubRef.collection("polls")
                .get()
                .await()
                .documents
                .filter { it.getBoolean("isOpen") == true || it.getBoolean("open") == true }

            firestore.runTransaction { tx ->
                existingOpenPolls.forEach { openSnap ->
                    val closeUpdates = mutableMapOf<String, Any>(
                        "open" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (openSnap.contains("isOpen")) {
                        closeUpdates["isOpen"] = false
                    }
                    tx.update(openSnap.reference, closeUpdates)
                }
                tx.set(pollRef, pollDoc)
                val parsedDeadline = deadlineDateIso
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { raw -> runCatching { java.time.LocalDate.parse(raw) }.getOrNull() }
                if (parsedDeadline != null) {
                    val ym = java.time.YearMonth.from(parsedDeadline)
                    val monthLabel = ClubCalendarUtils.buildMonthGrid(ym).title.take(30)
                    val eventId = "evt_poll_${pollId.removePrefix("poll_")}"
                    val eventRef = clubRef.collection("events").document(eventId)
                    val eventDoc = ClubEventDocument(
                        id = eventId,
                        yearMonth = ym.toString(),
                        dayOfMonth = parsedDeadline.dayOfMonth,
                        monthLabel = monthLabel,
                        title = "Cierre de encuesta: ${cleanTitle.take(180)}".take(200),
                        description = "Fecha límite para votar en «$cleanTitle».".take(2000),
                        timeLabel = "23:59",
                        categoryLabel = "Encuesta",
                        createdByUid = actorUid
                    )
                    tx.set(eventRef, eventDoc)
                }
                tx.update(
                    clubRef,
                    mapOf(
                        "activePollId" to pollId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    /**
     * Propone un libro en la encuesta abierta respetando el límite de 2 por usuario y sin duplicados.
     */
    suspend fun proposeBookToPoll(
        clubId: String,
        pollId: String,
        uid: String,
        book: BookUiModel
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "proponer un libro en la encuesta")?.let { return Result.failure(it) }
        val pollRef = clubDocRef(clubId).collection("polls").document(pollId)
        val ratingKey = BookRatingKey.from(book.md5Hash, book.title, book.author).take(128)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val pollSnap = tx.get(pollRef)
                val pollDoc = pollSnap.toObject(PollDocument::class.java)
                    ?: throw IllegalStateException("No se encontró la encuesta.")

                val existingEntries = pollDoc.options.map { opt ->
                    PollProposalEntry(
                        optionId = opt.id,
                        ratingKey = opt.ratingKey.ifBlank { BookRatingKey.from("", opt.title, opt.author) },
                        proposedByUid = opt.proposedByUid
                    )
                }

                when (
                    ClubDomainRules.canProposeBook(
                        existingOptions = existingEntries,
                        currentUid = uid,
                        candidateRatingKey = ratingKey,
                        isPollOpen = pollDoc.isOpen
                    )
                ) {
                    ProposalValidationResult.POLL_CLOSED ->
                        throw IllegalStateException("La encuesta está cerrada.")
                    ProposalValidationResult.DUPLICATE_BOOK ->
                        throw IllegalArgumentException("Este libro ya ha sido propuesto en la encuesta.")
                    ProposalValidationResult.MAX_PROPOSALS_REACHED ->
                        throw IllegalStateException("Ya has alcanzado el límite de 2 propuestas en esta encuesta.")
                    ProposalValidationResult.ALLOWED -> Unit
                }

                val prevCount = pollDoc.proposalsByUser[uid] ?: 0
                if (prevCount >= ClubDomainRules.MAX_PROPOSALS_PER_USER) {
                    throw IllegalStateException("Ya has alcanzado el límite de 2 propuestas en esta encuesta.")
                }
                val rawOptions = (pollSnap.get("options") as? List<*>).orEmpty()
                if (rawOptions.size >= 20) {
                    throw IllegalStateException("La encuesta alcanzó el máximo de 20 libros propuestos.")
                }

                val newOptionMap = buildMap<String, Any?> {
                    put("id", "opt_${UUID.randomUUID().toString().take(8)}")
                    put("bookId", resolveSafeClubBookId(book))
                    put("title", book.title.trim().ifBlank { "Libro" }.take(300))
                    put("author", book.author.trim().take(200))
                    put("genre", book.genre.trim().take(100))
                    put("synopsis", book.synopsis.trim().take(5000))
                    put("pages", book.pages.coerceIn(0, 50000))
                    put("proposedByUid", uid)
                    sanitizeCoverUrl(book.coverUrl)?.let { put("coverUrl", it) }
                    put("ratingKey", ratingKey)
                }

                tx.update(
                    pollRef,
                    mapOf(
                        "options" to (rawOptions + newOptionMap),
                        "proposalsByUser.$uid" to (prevCount + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    /**
     * Retira una propuesta propia (o moderada por `ADMIN`/`SUPERVISOR`) manteniendo `proposalsByUser[uid]`
     * como entero `0..2` sin eliminar la clave.
     */
    suspend fun removePollProposal(
        clubId: String,
        pollId: String,
        optionId: String
    ): Result<Unit> {
        val actorUid = auth.currentUser?.uid
            ?: return Result.failure(SecurityException("Sesión no autorizada para retirar la propuesta."))
        val clubRef = clubDocRef(clubId)
        val pollRef = clubRef.collection("polls").document(pollId)
        val actorMemberRef = clubRef.collection("members").document(actorUid)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val pollSnap = tx.get(pollRef)
                val pollDoc = pollSnap.toObject(PollDocument::class.java)
                    ?: throw IllegalStateException("No se encontró la encuesta.")
                if (!pollDoc.isOpen) {
                    throw IllegalStateException("No se pueden retirar propuestas de una encuesta cerrada.")
                }
                val actorMemberSnap = tx.get(actorMemberRef)
                val actorRole = ClubRole.fromWireName(actorMemberSnap.getString("role"))
                val isPrivileged = actorRole == ClubRole.ADMIN || actorRole == ClubRole.SUPERVISOR

                val rawOptions = (pollSnap.get("options") as? List<*>).orEmpty()
                val targetIndex = pollDoc.options.indexOfFirst { it.id == optionId }
                if (targetIndex < 0 || targetIndex >= rawOptions.size) {
                    throw IllegalStateException("La opción ya no existe en la encuesta.")
                }

                val targetOption = pollDoc.options[targetIndex]
                val isOwnProposal = targetOption.proposedByUid == actorUid
                if (!isOwnProposal && !isPrivileged) {
                    throw SecurityException("Solo puedes retirar tus propias propuestas.")
                }
                val optionHasVotes = pollDoc.allVoteOptionIds().contains(optionId)
                if (optionHasVotes && !isPrivileged) {
                    throw IllegalStateException("No puedes retirar una propuesta que ya tiene votos.")
                }

                val updatedRawOptions = rawOptions.filterIndexed { index, _ -> index != targetIndex }
                val ownerUid = targetOption.proposedByUid
                val prevCount = pollDoc.proposalsByUser[ownerUid] ?: 0
                val updates = mutableMapOf<String, Any>(
                    "options" to updatedRawOptions,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (ownerUid.isNotBlank() && pollDoc.proposalsByUser.containsKey(ownerUid)) {
                    updates["proposalsByUser.$ownerUid"] = (prevCount - 1).coerceAtLeast(0)
                } else if (isOwnProposal) {
                    throw IllegalStateException("No se encontró el contador de propuestas del usuario.")
                }

                if (optionHasVotes && isPrivileged) {
                    val cleanedVotes = pollDoc.votesByUser
                        .mapValues { (_, rawVal) -> PollDocument.extractVotes(rawVal).filter { it != optionId } }
                        .filterValues { it.isNotEmpty() }
                    updates["votesByUser"] = cleanedVotes
                }

                tx.update(pollRef, updates)
            }.await()
        }
    }

    /**
     * Cierra la encuesta indicada y opcionalmente establece el libro ganador como Libro del Mes (`CURRENT`).
     */
    suspend fun closePoll(
        clubId: String,
        pollId: String,
        applyWinnerAsCurrentBook: Boolean
    ): Result<Unit> {
        val clubRef = clubDocRef(clubId)
        val pollRef = clubRef.collection("polls").document(pollId)

        return runCatchingResult {
            val previousCurrentIds = if (applyWinnerAsCurrentBook) {
                clubRef.collection("books")
                    .whereEqualTo("status", "CURRENT")
                    .get()
                    .await()
                    .documents
                    .map { it.id }
            } else {
                emptyList()
            }

            firestore.runTransaction { tx ->
                val pollSnap = tx.get(pollRef)
                val pollDoc = pollSnap.toObject(PollDocument::class.java)
                    ?: throw IllegalStateException("No se encontró la encuesta.")

                val counts = pollDoc.allVoteOptionIds().groupingBy { it }.eachCount()
                val winnerOption = pollDoc.options.maxByOrNull { counts[it.id] ?: 0 }

                val closeUpdates = mutableMapOf<String, Any>(
                    "open" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (pollSnap.contains("isOpen")) {
                    closeUpdates["isOpen"] = false
                }

                if (applyWinnerAsCurrentBook && winnerOption != null) {
                    val winnerBook = winnerOption.toBookUiModel()
                    val winnerBookId = resolveSafeClubBookId(winnerBook)
                    applyBookAsCurrentInTransaction(
                        tx = tx,
                        clubRef = clubRef,
                        previousCurrentBookIds = previousCurrentIds.filter { it != winnerBookId },
                        targetBook = winnerBook,
                        targetBookId = winnerBookId,
                        chapterGoal = "Lectura elegida en encuesta",
                        markPreviousAsRead = true,
                        extraClubUpdates = mapOf("activePollId" to null)
                    )
                    tx.update(pollRef, closeUpdates)
                } else {
                    tx.update(pollRef, closeUpdates)
                    if (pollDoc.options.isEmpty()) {
                        tx.update(
                            clubRef,
                            mapOf(
                                "activePollId" to null,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()
        }
    }

    /**
     * Registra o cambia el voto de un miembro en la encuesta activa usando transacción sobre `votesByUser.{uid}`.
     */
    suspend fun castPollVoteTransaction(
        clubId: String,
        pollId: String,
        uid: String,
        optionId: String
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "registrar el voto")?.let { return Result.failure(it) }
        val pollRef = clubDocRef(clubId).collection("polls").document(pollId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val snap = tx.get(pollRef)
                if (!snap.exists()) return@runTransaction
                val pollDoc = snap.toObject(PollDocument::class.java)
                if (pollDoc == null || !pollDoc.isOpen) {
                    throw IllegalStateException("La encuesta está cerrada.")
                }
                val currentVotes = pollDoc.votesForUser(uid)
                val entries = pollDoc.options.map {
                    PollProposalEntry(it.id, it.ratingKey, it.proposedByUid)
                }
                when (
                    ClubDomainRules.evaluatePollVoteToggle(
                        currentUserVotes = currentVotes,
                        targetOptionId = optionId,
                        options = entries,
                        currentUid = uid,
                        isPollOpen = pollDoc.isOpen
                    )
                ) {
                    PollVoteValidationResult.POLL_CLOSED ->
                        throw IllegalStateException("La encuesta está cerrada.")
                    PollVoteValidationResult.OPTION_NOT_FOUND ->
                        throw IllegalStateException("La opción seleccionada ya no existe.")
                    PollVoteValidationResult.MAX_VOTES_REACHED ->
                        throw IllegalStateException("Ya has usado tus 2 votos. Retira un voto si quieres cambiar.")
                    PollVoteValidationResult.MAX_OWN_PROPOSAL_VOTES_REACHED ->
                        throw IllegalStateException("Solo puedes votar por 1 libro propuesto por ti.")
                    PollVoteValidationResult.ALLOWED_ADD,
                    PollVoteValidationResult.ALLOWED_REMOVE -> Unit
                }
                val updatedVotes = ClubDomainRules.applyPollVoteToggle(currentVotes, optionId)
                val voteFieldValue: Any = if (updatedVotes.isEmpty()) FieldValue.delete() else updatedVotes
                tx.update(
                    pollRef,
                    mapOf(
                        "votesByUser.$uid" to voteFieldValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    /**
     * Actualiza de forma atómica el progreso personal de un miembro (`progressByUser.{uid}`)
     * y recalcula el promedio colectivo del libro del club.
     */
    suspend fun updateReadingProgressTransaction(
        clubId: String,
        bookId: String,
        uid: String,
        progressFraction: Float
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "actualizar el progreso de lectura")?.let { return Result.failure(it) }
        val safeFraction = progressFraction.coerceIn(0f, 1f)
        val bookRef = clubDocRef(clubId).collection("books").document(bookId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val snap = tx.get(bookRef)
                if (!snap.exists()) return@runTransaction
                val currentDoc = snap.toObject(ClubBookDocument::class.java)
                val updatedMap = (currentDoc?.progressByUser ?: emptyMap()).toMutableMap().apply {
                    put(uid, safeFraction)
                }
                val newCollectiveAvg = updatedMap.values
                    .map { it.coerceIn(0f, 1f) }
                    .average()
                    .toFloat()
                    .coerceIn(0f, 1f)

                tx.update(
                    bookRef,
                    mapOf(
                        "progressByUser.$uid" to safeFraction,
                        "progressFraction" to newCollectiveAvg,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    /**
     * Publica un pensamiento en el club e incrementa de forma atómica el contador del lector.
     */
    suspend fun publishThoughtTransaction(
        clubId: String,
        user: UserDocument,
        bookTitle: String,
        chapter: String,
        quote: String,
        comment: String,
        categoryTag: String = ""
    ): Result<Unit> {
        ensureAuthenticatedUid(user.uid, "publicar un pensamiento")?.let { return Result.failure(it) }
        val cleanComment = comment.trim().take(3000)
        if (cleanComment.isEmpty()) {
            return Result.failure(IllegalArgumentException("El comentario no puede estar vacío."))
        }

        val clubRef = clubDocRef(clubId)
        val thoughtId = "thought_${UUID.randomUUID().toString().take(8)}"
        val thoughtRef = clubRef.collection("thoughts").document(thoughtId)
        val userRef = userDocRef(user.uid)

        val formattedQuote = formatQuoteText(quote)
        val resolvedCategory = categoryTag.trim()
            .ifBlank { if (formattedQuote.isNotBlank()) "Citas" else "Capítulos" }
            .take(50)

        val thoughtDoc = ThoughtDocument(
            id = thoughtId,
            authorUid = user.uid,
            authorName = user.displayName.take(80),
            authorInitials = user.initials.ifBlank { "HL" }.take(4),
            authorRole = ClubRole.fromWireName(user.activeClubRole)?.name ?: ClubRole.MEMBER.name,
            timeLabel = "Ahora mismo",
            bookTitle = bookTitle.trim().take(300),
            chapterLabel = chapter.trim().ifBlank { "General" }.take(100),
            fragmentQuote = formattedQuote,
            thoughtText = cleanComment,
            categoryTag = resolvedCategory,
            likedByUids = listOf(user.uid),
            commentsCount = 0,
            lastCommentId = null,
            editedAt = null
        )

        return runCatchingResult {
            firestore.runBatch { batch ->
                batch.set(thoughtRef, thoughtDoc)
                batch.update(
                    userRef,
                    mapOf(
                        "thoughtsSharedCount" to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    /**
     * Alterna el "Me gusta" (`likedByUids`) de un usuario sobre un pensamiento en transacción.
     */
    suspend fun toggleThoughtLike(clubId: String, thoughtId: String, uid: String): Result<Unit> {
        ensureAuthenticatedUid(uid, "reaccionar al pensamiento")?.let { return Result.failure(it) }
        val thoughtRef = clubDocRef(clubId).collection("thoughts").document(thoughtId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val snap = tx.get(thoughtRef)
                if (!snap.exists()) return@runTransaction
                val currentLikes = (snap.get("likedByUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                val updatedLikes = if (currentLikes.contains(uid)) {
                    currentLikes.filter { it != uid }
                } else {
                    if (currentLikes.size >= 500) {
                        throw IllegalStateException("Este pensamiento alcanzó el límite de reacciones.")
                    }
                    currentLikes + uid
                }
                tx.update(thoughtRef, mapOf("likedByUids" to updatedLikes))
            }.await()
        }
    }

    /**
     * Edita únicamente los campos de contenido permitidos por `firestore.rules` en un pensamiento propio.
     */
    suspend fun editThought(
        clubId: String,
        thoughtId: String,
        chapter: String,
        quote: String,
        comment: String,
        categoryTag: String
    ): Result<Unit> {
        val cleanComment = comment.trim().take(3000)
        if (cleanComment.isEmpty()) {
            return Result.failure(IllegalArgumentException("El texto del pensamiento no puede estar vacío."))
        }
        val thoughtRef = clubDocRef(clubId).collection("thoughts").document(thoughtId)

        return runCatchingResult {
            thoughtRef.update(
                mapOf(
                    "thoughtText" to cleanComment,
                    "chapterLabel" to chapter.trim().ifBlank { "General" }.take(100),
                    "fragmentQuote" to formatQuoteText(quote),
                    "categoryTag" to categoryTag.trim().ifBlank { "Capítulos" }.take(50),
                    "editedAt" to FieldValue.serverTimestamp(),
                    "timeLabel" to "Editado"
                )
            ).await()
        }
    }

    /**
     * Elimina un pensamiento (y los comentarios que el actor pueda borrar según `firestore.rules`).
     */
    suspend fun deleteThought(clubId: String, thoughtId: String): Result<Unit> {
        val actorUid = auth.currentUser?.uid
            ?: return Result.failure(SecurityException("Sesión no autorizada para eliminar el pensamiento."))
        val clubRef = clubDocRef(clubId)
        val thoughtRef = clubRef.collection("thoughts").document(thoughtId)
        return runCatchingResult {
            val actorRole = ClubRole.fromWireName(
                clubRef.collection("members").document(actorUid).get().await().getString("role")
            )
            val isPrivileged = actorRole == ClubRole.ADMIN || actorRole == ClubRole.SUPERVISOR
            val commentSnaps = thoughtRef.collection("comments").limit(200).get().await()
            firestore.runBatch { batch ->
                commentSnaps.documents.forEach { commentDoc ->
                    if (isPrivileged || commentDoc.getString("authorUid") == actorUid) {
                        batch.delete(commentDoc.reference)
                    }
                }
                batch.delete(thoughtRef)
            }.await()
        }
    }

    /**
     * Observa en tiempo real los comentarios de un pensamiento ordenados cronológicamente.
     */
    fun observeThoughtComments(clubId: String, thoughtId: String): Flow<List<ThoughtCommentDocument>> = callbackFlow {
        val registration = clubDocRef(clubId)
            .collection("thoughts")
            .document(thoughtId)
            .collection("comments")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(ThoughtCommentDocument::class.java) }
                    ?.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Añade un comentario en hilo actualizando atómicamente `commentsCount + 1` y `lastCommentId`.
     */
    suspend fun addThoughtComment(
        clubId: String,
        thoughtId: String,
        author: UserProfileUiModel,
        text: String
    ): Result<Unit> {
        ensureAuthenticatedUid(author.uid, "comentar el pensamiento")?.let { return Result.failure(it) }
        val cleanText = text.trim().take(1500)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("El comentario no puede estar vacío."))
        }

        val thoughtRef = clubDocRef(clubId).collection("thoughts").document(thoughtId)
        val commentId = "cmt_${UUID.randomUUID().toString().take(8)}"
        val commentRef = thoughtRef.collection("comments").document(commentId)
        val commentDoc = ThoughtCommentDocument(
            id = commentId,
            authorUid = author.uid,
            authorName = author.name.take(80),
            authorInitials = author.initials.ifBlank { "HL" }.take(4),
            authorRole = (author.clubRole ?: ClubRole.MEMBER).name,
            text = cleanText
        )

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val thoughtSnap = tx.get(thoughtRef)
                if (!thoughtSnap.exists()) {
                    throw IllegalStateException("El pensamiento ya no existe.")
                }
                val currentCount = (thoughtSnap.getLong("commentsCount") ?: 0L).toInt()
                tx.set(commentRef, commentDoc)
                tx.update(
                    thoughtRef,
                    mapOf(
                        "commentsCount" to (currentCount + 1),
                        "lastCommentId" to commentId
                    )
                )
            }.await()
        }
    }

    /**
     * Elimina un comentario en hilo decrementando atómicamente `commentsCount - 1` y actualizando `lastCommentId`.
     */
    suspend fun deleteThoughtComment(
        clubId: String,
        thoughtId: String,
        commentId: String
    ): Result<Unit> {
        val thoughtRef = clubDocRef(clubId).collection("thoughts").document(thoughtId)
        val commentRef = thoughtRef.collection("comments").document(commentId)

        return runCatchingResult {
            firestore.runTransaction { tx ->
                val thoughtSnap = tx.get(thoughtRef)
                val commentSnap = tx.get(commentRef)
                if (!commentSnap.exists()) return@runTransaction

                tx.delete(commentRef)
                if (thoughtSnap.exists()) {
                    val currentCount = (thoughtSnap.getLong("commentsCount") ?: 1L).toInt()
                    tx.update(
                        thoughtRef,
                        mapOf(
                            "commentsCount" to (currentCount - 1).coerceAtLeast(0),
                            "lastCommentId" to commentId
                        )
                    )
                }
            }.await()
        }
    }

    /**
     * Crea un evento del calendario del club garantizando `yearMonth` válido `"YYYY-MM"`.
     */
    suspend fun createClubEvent(
        clubId: String,
        uid: String,
        yearMonth: String,
        dayOfMonth: Int,
        title: String,
        description: String,
        timeLabel: String,
        categoryLabel: String
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "crear un evento del club")?.let { return Result.failure(it) }
        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("El título del evento es obligatorio."))
        }

        val resolvedYm = resolveStrictYearMonth(yearMonth)
        val safeDay = dayOfMonth.coerceIn(1, resolvedYm.lengthOfMonth())
        val monthLabel = ClubCalendarUtils.buildMonthGrid(resolvedYm).title.take(30)
        val eventId = "evt_${UUID.randomUUID().toString().take(8)}"
        val eventDoc = ClubEventDocument(
            id = eventId,
            yearMonth = resolvedYm.toString(),
            dayOfMonth = safeDay,
            monthLabel = monthLabel,
            title = cleanTitle,
            description = description.trim().take(2000),
            timeLabel = timeLabel.trim().take(50),
            categoryLabel = categoryLabel.trim().ifBlank { "Tertulia" }.take(50),
            createdByUid = uid
        )

        return runCatchingResult {
            clubDocRef(clubId)
                .collection("events")
                .document(eventId)
                .set(eventDoc)
                .await()
        }
    }

    /**
     * Actualiza un evento del calendario del club garantizando `yearMonth` válido `"YYYY-MM"`
     * y preservando `id`, `createdByUid` y `createdAt`.
     */
    suspend fun updateClubEvent(
        clubId: String,
        eventId: String,
        yearMonth: String,
        dayOfMonth: Int,
        title: String,
        description: String,
        timeLabel: String,
        categoryLabel: String
    ): Result<Unit> {
        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("El título del evento es obligatorio."))
        }
        val resolvedYm = resolveStrictYearMonth(yearMonth)
        val safeDay = dayOfMonth.coerceIn(1, resolvedYm.lengthOfMonth())
        val monthLabel = ClubCalendarUtils.buildMonthGrid(resolvedYm).title.take(30)

        return runCatchingResult {
            clubDocRef(clubId)
                .collection("events")
                .document(eventId)
                .update(
                    mapOf(
                        "yearMonth" to resolvedYm.toString(),
                        "dayOfMonth" to safeDay,
                        "monthLabel" to monthLabel,
                        "title" to cleanTitle,
                        "description" to description.trim().take(2000),
                        "timeLabel" to timeLabel.trim().take(50),
                        "categoryLabel" to categoryLabel.trim().ifBlank { "Tertulia" }.take(50)
                    )
                )
                .await()
        }
    }

    /**
     * Elimina un evento del calendario del club.
     */
    suspend fun deleteClubEvent(clubId: String, eventId: String): Result<Unit> {
        return runCatchingResult {
            clubDocRef(clubId)
                .collection("events")
                .document(eventId)
                .delete()
                .await()
        }
    }

    /**
     * Actualiza nombre, bio y `@alias` de forma atómica en `users/{uid}`, `usernames/{handle}`
     * y en `clubs/{clubId}/members/{uid}`, y sincroniza `public_profiles/{uid}`.
     */
    suspend fun updateUserProfileAndHandle(
        uid: String,
        displayName: String,
        bio: String,
        newHandleRaw: String,
        clubIds: List<String>
    ): Result<UserDocument> {
        ensureAuthenticatedUid(uid, "actualizar el perfil")?.let { return Result.failure(it) }

        val cleanName = displayName.trim()
        if (cleanName.isEmpty() || cleanName.length > 80) {
            return Result.failure(IllegalArgumentException("El nombre debe tener entre 1 y 80 caracteres."))
        }
        val cleanBio = bio.trim()
        if (cleanBio.length > 300) {
            return Result.failure(IllegalArgumentException("La biografía no puede superar los 300 caracteres."))
        }
        val newHandle = AuthValidators.normalizeHandle(newHandleRaw)
        if (!AuthValidators.isValidHandle(newHandle)) {
            return Result.failure(
                IllegalArgumentException(
                    "El alias debe tener entre 3 y 20 caracteres (letras minúsculas, números, puntos o guiones bajos)."
                )
            )
        }
        val initials = AuthValidators.computeInitials(cleanName)
        val distinctClubIds = clubIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()

        return runCatchingResult {
            val userRef = userDocRef(uid)
            val newUsernameRef = firestore.collection("usernames").document(newHandle)

            val updatedUserDoc = firestore.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val userDoc = userSnap.toObject(UserDocument::class.java)
                    ?: throw IllegalStateException("No se encontró el perfil del usuario.")

                val oldHandle = AuthValidators.normalizeHandle(userDoc.handle)
                val handleChanged = oldHandle != newHandle

                val oldUsernameSnap = if (handleChanged && oldHandle.isNotBlank()) {
                    tx.get(firestore.collection("usernames").document(oldHandle))
                } else {
                    null
                }
                val newUsernameSnap = if (handleChanged) {
                    tx.get(newUsernameRef)
                } else {
                    null
                }

                val memberRefsAndSnaps = distinctClubIds.map { clubId ->
                    val memberRef = clubDocRef(clubId).collection("members").document(uid)
                    memberRef to tx.get(memberRef)
                }

                if (handleChanged && newUsernameSnap?.exists() == true && newUsernameSnap.getString("uid") != uid) {
                    throw IllegalStateException("El alias @$newHandle ya está en uso.")
                }

                if (handleChanged) {
                    if (oldUsernameSnap?.exists() == true && oldUsernameSnap.getString("uid") == uid) {
                        tx.delete(oldUsernameSnap.reference)
                    }
                    if (newUsernameSnap?.exists() != true) {
                        tx.set(newUsernameRef, UsernameClaimDocument(uid = uid, handle = newHandle))
                    }
                }

                tx.update(
                    userRef,
                    mapOf(
                        "displayName" to cleanName,
                        "initials" to initials,
                        "handle" to newHandle,
                        "bio" to cleanBio,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                memberRefsAndSnaps.forEach { (memberRef, memberSnap) ->
                    if (memberSnap.exists()) {
                        tx.update(
                            memberRef,
                            mapOf(
                                "displayName" to cleanName,
                                "handle" to newHandle,
                                "initials" to initials
                            )
                        )
                    }
                }

                userDoc.copy(
                    displayName = cleanName,
                    initials = initials,
                    handle = newHandle,
                    bio = cleanBio
                )
            }.await()

            mergePublicProfileFields(
                uid = uid,
                fallbackUserDoc = updatedUserDoc,
                partialFields = mapOf(
                    "displayName" to cleanName,
                    "handle" to newHandle,
                    "initials" to initials,
                    "bio" to cleanBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            updatedUserDoc
        }
    }

    /**
     * Actualiza el escaparate de hasta 4 libros en `users/{uid}` y `public_profiles/{uid}`.
     */
    suspend fun updateShowcaseBooks(
        uid: String,
        books: List<ShowcaseBookUiModel>
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "actualizar el escaparate de libros")?.let { return Result.failure(it) }
        val embedded = books.take(4).map { ShowcaseBookEmbedded.fromUiModel(it) }

        return runCatchingResult {
            userDocRef(uid)
                .update(
                    mapOf(
                        "showcaseBooks" to embedded,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            mergePublicProfileFields(
                uid = uid,
                fallbackUserDoc = null,
                partialFields = mapOf(
                    "showcaseBooks" to embedded,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                showcaseBooksOverride = embedded
            )
        }
    }

    /**
     * Sube el avatar recortado a Firebase Storage (`users/{uid}/avatar.jpg`) y actualiza `photoUrl`
     * en `users/{uid}` y `public_profiles/{uid}`.
     */
    suspend fun uploadProfileAvatar(
        uid: String,
        localImageUri: Uri
    ): Result<String> {
        ensureAuthenticatedUid(uid, "subir la foto de perfil")?.let { return Result.failure(it) }

        return runCatchingResult {
            val avatarRef = storage.reference.child("users/$uid/avatar.jpg")
            val metadata = StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .build()
            avatarRef.putFile(localImageUri, metadata).await()
            val downloadUrl = avatarRef.downloadUrl.await().toString()

            userDocRef(uid)
                .update(
                    mapOf(
                        "photoUrl" to downloadUrl,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()

            mergePublicProfileFields(
                uid = uid,
                fallbackUserDoc = null,
                partialFields = mapOf(
                    "photoUrl" to downloadUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                photoUrlOverride = downloadUrl
            )

            downloadUrl
        }
    }

    /**
     * Sincroniza el documento público `public_profiles/{uid}` sin exponer jamás datos privados (`email`).
     */
    suspend fun syncPublicProfile(
        uid: String,
        userDoc: UserDocument,
        unlockedBadgeIds: List<String>
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "sincronizar el perfil público")?.let { return Result.failure(it) }

        return runCatchingResult {
            val cleanName = userDoc.displayName.trim().take(80)
            val cleanInitials = userDoc.initials.trim()
                .ifBlank { AuthValidators.computeInitials(cleanName) }
                .take(4)
            val publicDoc = PublicProfileDocument(
                uid = uid,
                displayName = cleanName,
                handle = userDoc.handle.trim().take(30),
                initials = cleanInitials,
                photoUrl = sanitizeCoverUrl(userDoc.photoUrl),
                bio = userDoc.bio.trim().take(300),
                showcaseBooks = userDoc.showcaseBooks.take(4),
                unlockedBadgeIds = unlockedBadgeIds.distinct().take(20)
            )
            publicProfileDocRef(uid).set(publicDoc, SetOptions.merge()).await()
        }
    }

    /**
     * Carga el perfil público de `targetUid` junto con sus listas `PUBLIC` y, si comparte club,
     * las listas `CLUB` asociadas a `viewerActiveClubId`.
     */
    suspend fun loadPublicProfileWithLists(
        targetUid: String,
        viewerActiveClubId: String?
    ): Result<PublicProfileUiModel> {
        if (targetUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Identificador de usuario inválido."))
        }

        return runCatchingResult {
            val listsCol = userDocRef(targetUid).collection("book_lists")
            val combinedLists = LinkedHashMap<String, UserBookListUiModel>()

            val publicListsSnap = listsCol
                .whereEqualTo("visibility", BookListVisibility.PUBLIC.name)
                .get()
                .await()
            publicListsSnap.documents
                .mapNotNull { it.toObject(UserBookListDocument::class.java)?.toUiModel() }
                .forEach { combinedLists[it.id] = it }

            val activeClubId = viewerActiveClubId?.trim()?.takeIf { it.isNotBlank() }
            if (activeClubId != null) {
                try {
                    val clubListsSnap = listsCol
                        .whereEqualTo("visibility", BookListVisibility.CLUB.name)
                        .whereEqualTo("sharedClubId", activeClubId)
                        .get()
                        .await()
                    clubListsSnap.documents
                        .mapNotNull { it.toObject(UserBookListDocument::class.java)?.toUiModel() }
                        .forEach { combinedLists[it.id] = it }
                } catch (_: FirebaseFirestoreException) {
                    // Si el visor no pertenece al club consultado, se omiten las listas privadas de club.
                }
            }

            val sortedLists = combinedLists.values.sortedBy { it.name.lowercase() }
            val publicSnap = publicProfileDocRef(targetUid).get().await()
            val publicDoc = publicSnap.toObject(PublicProfileDocument::class.java)

            if (publicSnap.exists() && publicDoc != null) {
                publicDoc.toUiModel(sharedLists = sortedLists)
            } else if (activeClubId != null) {
                val memberSnap = clubDocRef(activeClubId)
                    .collection("members")
                    .document(targetUid)
                    .get()
                    .await()
                val memberDoc = memberSnap.toObject(ClubMemberDocument::class.java)
                if (!memberSnap.exists() || memberDoc == null) {
                    throw IllegalStateException("Este lector aún no ha publicado su perfil.")
                }
                val formattedHandle = when {
                    memberDoc.handle.isBlank() -> "@lector"
                    memberDoc.handle.startsWith("@") -> memberDoc.handle
                    else -> "@${memberDoc.handle}"
                }
                PublicProfileUiModel(
                    uid = targetUid,
                    displayName = memberDoc.displayName.ifBlank { "Lector de Hipatia" },
                    handle = formattedHandle,
                    initials = memberDoc.initials.ifBlank { "HL" },
                    sharedLists = sortedLists
                )
            } else {
                throw IllegalStateException("Este lector aún no ha publicado su perfil.")
            }
        }
    }

    /**
     * Elimina de forma segura y ordenada todos los datos del usuario en Firestore y Storage
     * antes de borrar la cuenta de Firebase Auth.
     */
    suspend fun deleteUserDataForAccountDeletion(
        uid: String,
        clubMemberships: List<UserClubMembershipUiModel>
    ): Result<Unit> {
        ensureAuthenticatedUid(uid, "eliminar la cuenta")?.let { return Result.failure(it) }

        return runCatchingResult {
            val remoteClubIds = userDocRef(uid).collection("club_memberships")
                .get()
                .await()
                .documents
                .mapNotNull { it.getString("clubId")?.takeIf { id -> id.isNotBlank() } ?: it.id.takeIf { id -> id.isNotBlank() } }
            val allClubIds = (clubMemberships.map { it.clubId } + remoteClubIds)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            // Paso 1: verificación previa sin destruir nada
            val blockingClubNames = mutableListOf<String>()
            val lastMemberClubIds = mutableListOf<String>()
            val multiMemberClubIds = mutableListOf<String>()

            for (clubId in allClubIds) {
                val clubSnap = clubDocRef(clubId).get().await()
                if (!clubSnap.exists()) continue
                val clubDoc = clubSnap.toObject(ClubDocument::class.java) ?: continue
                if (clubDoc.isArchived) continue

                val membersSnap = clubDocRef(clubId).collection("members").get().await()
                val myMemberDoc = membersSnap.documents.firstOrNull { it.id == uid } ?: continue
                val myRole = ClubRole.fromWireName(myMemberDoc.getString("role"))
                val adminCount = membersSnap.documents.count {
                    ClubRole.fromWireName(it.getString("role")) == ClubRole.ADMIN
                }
                val isOwner = clubDoc.ownerUid == uid

                if (clubDoc.memberCount > 1 && (isOwner || (myRole == ClubRole.ADMIN && adminCount <= 1))) {
                    blockingClubNames += clubDoc.name.ifBlank { clubId }
                } else if (clubDoc.memberCount == 1) {
                    lastMemberClubIds += clubId
                } else {
                    multiMemberClubIds += clubId
                }
            }

            if (blockingClubNames.isNotEmpty()) {
                throw IllegalStateException(
                    "Debes transferir la propiedad o nombrar otro Administrador antes de eliminar tu cuenta en: ${blockingClubNames.joinToString(", ")}"
                )
            }

            // Paso 2: eliminar clubes donde es el último miembro y salir de los demás
            for (clubId in lastMemberClubIds) {
                deleteClubAsLastMember(uid, clubId).getOrThrow()
            }
            for (clubId in multiMemberClubIds) {
                val currentActiveClubId = userDocRef(uid).get().await().getString("activeClubId")
                if (currentActiveClubId != clubId) {
                    switchActiveClub(uid, clubId).getOrThrow()
                }
                leaveCurrentClub(uid).getOrThrow()
            }

            // Paso 3: leer handle y email, borrar `users/{uid}` antes que `book_lists` (regla `list_future_reads`)
            // y limpiar todas las subcolecciones en lotes <= 400 ops
            val userSnap = userDocRef(uid).get().await()
            val handle = AuthValidators.normalizeHandle(userSnap.getString("handle").orEmpty())
            val email = AuthValidators.normalizeEmail(userSnap.getString("email").orEmpty())

            if (userSnap.exists()) {
                userDocRef(uid).delete().await()
            }

            deleteCollectionInBatches(userDocRef(uid).collection("reading_states"))
            deleteCollectionInBatches(userDocRef(uid).collection("club_memberships"))
            deleteCollectionInBatches(userDocRef(uid).collection("book_ratings"))
            deleteCollectionInBatches(userDocRef(uid).collection("book_lists"))

            // Paso 4: limpiar registros públicos, índices únicos y avatar en Storage
            publicProfileDocRef(uid).delete().await()

            if (handle.isNotBlank()) {
                val usernameSnap = firestore.collection("usernames").document(handle).get().await()
                if (usernameSnap.exists() && usernameSnap.getString("uid") == uid) {
                    usernameSnap.reference.delete().await()
                }
            }

            val emailKey = AuthValidators.emailRegistryKey(email.ifBlank { uid })
            val emailSnap = firestore.collection("email_registry").document(emailKey).get().await()
            if (emailSnap.exists() && emailSnap.getString("uid") == uid) {
                emailSnap.reference.delete().await()
            }

            try {
                storage.reference.child("users/$uid/avatar.jpg").delete().await()
            } catch (_: StorageException) {
                // Ignorado si el usuario no tenía avatar guardado en Storage.
            }
        }
    }

    private suspend fun mergePublicProfileFields(
        uid: String,
        fallbackUserDoc: UserDocument?,
        partialFields: Map<String, Any?>,
        photoUrlOverride: String? = null,
        showcaseBooksOverride: List<ShowcaseBookEmbedded>? = null
    ) {
        val publicRef = publicProfileDocRef(uid)
        val publicSnap = publicRef.get().await()
        if (publicSnap.exists()) {
            publicRef.set(partialFields, SetOptions.merge()).await()
            return
        }

        val userDoc = fallbackUserDoc
            ?: userDocRef(uid).get().await().toObject(UserDocument::class.java)
            ?: return

        val cleanName = userDoc.displayName.trim().take(80)
        val cleanInitials = userDoc.initials.trim()
            .ifBlank { AuthValidators.computeInitials(cleanName) }
            .take(4)
        val publicDoc = PublicProfileDocument(
            uid = uid,
            displayName = cleanName,
            handle = userDoc.handle.trim().take(30),
            initials = cleanInitials,
            photoUrl = sanitizeCoverUrl(photoUrlOverride ?: userDoc.photoUrl),
            bio = userDoc.bio.trim().take(300),
            showcaseBooks = (showcaseBooksOverride ?: userDoc.showcaseBooks).take(4),
            unlockedBadgeIds = emptyList()
        )
        publicRef.set(publicDoc, SetOptions.merge()).await()
    }

    private fun publicProfileDocRef(uid: String): DocumentReference =
        firestore.collection("public_profiles").document(uid)

    private fun applyBookAsCurrentInTransaction(
        tx: Transaction,
        clubRef: DocumentReference,
        previousCurrentBookIds: List<String>,
        targetBook: BookUiModel,
        targetBookId: String,
        chapterGoal: String,
        markPreviousAsRead: Boolean,
        extraClubUpdates: Map<String, Any?>
    ) {
        val booksCol = clubRef.collection("books")
        val targetBookRef = booksCol.document(targetBookId)
        val targetSnap = tx.get(targetBookRef)
        val prevSnaps = previousCurrentBookIds.map { prevId -> tx.get(booksCol.document(prevId)) }

        val readMonth = currentMonthDisplayLabel().take(50)
        prevSnaps.forEach { prevSnap ->
            if (!prevSnap.exists()) return@forEach
            val prevUpdates = mutableMapOf<String, Any?>(
                "status" to if (markPreviousAsRead) "READ" else "CATALOG",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (markPreviousAsRead) {
                prevUpdates["readMonthLabel"] = readMonth
            }
            tx.update(prevSnap.reference, prevUpdates)
        }

        val cleanGoal = chapterGoal.trim().take(200)
        if (targetSnap.exists()) {
            tx.update(
                targetBookRef,
                mapOf(
                    "status" to "CURRENT",
                    "currentChapterGoal" to cleanGoal,
                    "readMonthLabel" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } else {
            val newBookDoc = ClubBookDocument(
                id = targetBookId,
                title = targetBook.title.trim().ifBlank { "Libro sin título" }.take(300),
                author = targetBook.author.trim().take(200),
                genre = targetBook.genre.trim().take(100),
                synopsis = targetBook.synopsis.trim().take(5000),
                pages = targetBook.pages.coerceIn(0, 50000),
                status = "CURRENT",
                currentChapterGoal = cleanGoal,
                progressFraction = 0f,
                progressByUser = emptyMap(),
                ratingsByUser = emptyMap(),
                availableFormats = targetBook.availableFormats.take(10).ifEmpty { listOf("EPUB", "PDF") },
                isDownloadedByDefault = false,
                readMonthLabel = null,
                sourceLabel = targetBook.sourceLabel.trim().take(100),
                md5Hash = targetBook.md5Hash.trim().take(64),
                mirrorUrls = targetBook.mirrorUrls.take(20),
                languageLabel = targetBook.languageLabel.trim().take(50),
                fileSizeLabel = targetBook.fileSizeLabel.trim().take(50),
                coverUrl = sanitizeCoverUrl(targetBook.coverUrl)
            )
            tx.set(targetBookRef, newBookDoc)
        }

        val clubUpdates = mutableMapOf<String, Any?>(
            "currentBookId" to targetBookId,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        clubUpdates.putAll(extraClubUpdates)
        tx.update(clubRef, clubUpdates)
    }

    private suspend fun queryCandidateClubIds(uid: String, excludedClubId: String): List<String> {
        val snap = userDocRef(uid).collection("club_memberships").get().await()
        return snap.documents
            .mapNotNull { it.getString("clubId") ?: it.id }
            .filter { it.isNotBlank() && it != excludedClubId }
    }

    private fun resolveNextActiveClubInTx(
        tx: Transaction,
        uid: String,
        candidateClubIds: List<String>
    ): Pair<ClubDocument?, String?> {
        for (candidateId in candidateClubIds) {
            val clubSnap: DocumentSnapshot = tx.get(clubDocRef(candidateId))
            val clubDoc = clubSnap.toObject(ClubDocument::class.java) ?: continue
            if (clubDoc.isArchived) continue
            val memberSnap = tx.get(clubDocRef(candidateId).collection("members").document(uid))
            if (!memberSnap.exists()) continue
            val role = ClubRole.fromWireName(memberSnap.getString("role"))?.name ?: ClubRole.MEMBER.name
            return clubDoc to role
        }
        return null to null
    }

    private fun buildUserActiveClubFields(club: ClubDocument?, role: String?): Map<String, Any?> = mapOf(
        "activeClubId" to club?.id,
        "activeClubName" to club?.name?.take(100),
        "activeClubInviteCode" to club?.inviteCode?.take(32),
        "activeClubRole" to role,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun clubDocRef(clubId: String): DocumentReference =
        firestore.collection("clubs").document(clubId)

    private fun userDocRef(uid: String): DocumentReference =
        firestore.collection("users").document(uid)

    private fun isActiveUserPermissionDenied(
        error: FirebaseFirestoreException,
        expectedUid: String
    ): Boolean =
        error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
            expectedUid.isNotBlank() &&
            auth.currentUser?.uid == expectedUid

    private fun ensureAuthenticatedUid(expectedUid: String, actionLabel: String): SecurityException? {
        val activeUid = auth.currentUser?.uid
        if (expectedUid.isBlank() || activeUid == null || activeUid != expectedUid) {
            return SecurityException("Sesión no autorizada para $actionLabel.")
        }
        return null
    }

    private fun resolveSafeClubBookId(book: BookUiModel): String {
        val cleaned = book.id.trim().replace('/', '_').take(200)
        return cleaned.ifBlank { BookRatingKey.from(book.md5Hash, book.title, book.author).take(200) }
    }

    private fun sanitizeCoverUrl(raw: String?): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed.length > 1000) return null
        return trimmed.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    private fun formatQuoteText(rawQuote: String): String {
        val inner = rawQuote.trim().removePrefix("«").removeSuffix("»").trim()
        if (inner.isEmpty()) return ""
        return "«${inner.take(998)}»"
    }

    private fun resolveStrictYearMonth(raw: String): YearMonth {
        val trimmed = raw.trim()
        if (Regex("^\\d{4}-\\d{1,2}$").matches(trimmed)) {
            return ClubCalendarUtils.resolveYearMonth(
                yearMonthRaw = trimmed,
                monthLabel = "",
                fallbackYear = YearMonth.now().year
            )
        }
        return YearMonth.now()
    }

    private fun currentMonthDisplayLabel(): String =
        ClubCalendarUtils.buildMonthGrid(YearMonth.now()).title

    private suspend fun deleteClubThoughtsAndCommentsInBatches(
        clubRef: DocumentReference,
        batchLimit: Int = 400
    ) {
        val thoughtsCol = clubRef.collection("thoughts")
        while (true) {
            val thoughtSnap = thoughtsCol.limit(batchLimit.toLong()).get().await()
            if (thoughtSnap.isEmpty) break
            for (thoughtDoc in thoughtSnap.documents) {
                deleteCollectionInBatches(thoughtDoc.reference.collection("comments"), batchLimit)
            }
            firestore.runBatch { batch ->
                thoughtSnap.documents.forEach { doc -> batch.delete(doc.reference) }
            }.await()
        }
    }

    private suspend fun deleteCollectionInBatches(
        collectionRef: CollectionReference,
        batchLimit: Int = 400
    ) {
        while (true) {
            val snapshot = collectionRef.limit(batchLimit.toLong()).get().await()
            if (snapshot.isEmpty) break
            firestore.runBatch { batch ->
                snapshot.documents.forEach { doc -> batch.delete(doc.reference) }
            }.await()
        }
    }

    private inline fun <T> runCatchingResult(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
