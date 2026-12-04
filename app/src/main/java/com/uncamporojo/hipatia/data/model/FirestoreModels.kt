package com.uncamporojo.hipatia.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import com.uncamporojo.hipatia.domain.club.ClubCalendarUtils
import com.uncamporojo.hipatia.domain.club.ClubDomainRules
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookListItemUiModel
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.KindleBookmark
import com.uncamporojo.hipatia.ui.model.KindleHighlightQuote
import com.uncamporojo.hipatia.ui.model.PollOptionUiModel
import com.uncamporojo.hipatia.ui.model.PollUiModel
import com.uncamporojo.hipatia.ui.model.PublicProfileUiModel
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import com.uncamporojo.hipatia.ui.model.ShowcaseBookUiModel
import com.uncamporojo.hipatia.ui.model.ThoughtCommentUiModel
import com.uncamporojo.hipatia.ui.model.ThoughtPostUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserBookRatingUiModel
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel
import com.uncamporojo.hipatia.ui.model.UserProfileUiModel
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Libro destacado en el escaparate del perfil de usuario (máximo 4).
 */
data class ShowcaseBookEmbedded(
    val ratingKey: String = "",
    val bookId: String = "",
    val title: String = "",
    val author: String = "",
    val coverUrl: String? = null
) {
    fun toUiModel(): ShowcaseBookUiModel = ShowcaseBookUiModel(
        ratingKey = ratingKey,
        bookId = bookId,
        title = title,
        author = author,
        coverUrl = coverUrl?.takeIf { it.isNotBlank() }
    )

    companion object {
        fun fromUiModel(model: ShowcaseBookUiModel): ShowcaseBookEmbedded = ShowcaseBookEmbedded(
            ratingKey = model.ratingKey,
            bookId = model.bookId,
            title = model.title,
            author = model.author,
            coverUrl = model.coverUrl?.takeIf { it.isNotBlank() }
        )
    }
}

/**
 * Documento en `users/{uid}`.
 */
data class UserDocument(
    val uid: String = "",
    val email: String = "",
    val handle: String = "",
    val displayName: String = "",
    val initials: String = "HL",
    val photoUrl: String? = null,
    val bio: String = "",
    val showcaseBooks: List<ShowcaseBookEmbedded> = emptyList(),
    val authProvider: String = "PASSWORD",
    val activeClubId: String? = null,
    val activeClubName: String? = null,
    val activeClubInviteCode: String? = null,
    val activeClubRole: String? = null,
    val booksReadCount: Int = 0,
    val thoughtsSharedCount: Int = 0,
    val preferredExportFormat: String = "EPUB",
    val themeMode: String = "SYSTEM",
    val progressDisplayMode: String = "PERCENTAGE",
    val hasCompletedClubOnboarding: Boolean = false,
    val notifyNewPolls: Boolean = true,
    val notifyClubSessions: Boolean = true,
    val notifyThoughtReplies: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toUiModel(): UserProfileUiModel {
        val formattedHandle = if (handle.startsWith("@")) handle else "@$handle"
        return UserProfileUiModel(
            uid = uid,
            name = displayName.ifBlank { "Lector de Hipatia" },
            handle = formattedHandle,
            email = email,
            initials = initials.ifBlank { "HL" },
            photoUrl = photoUrl?.takeIf { it.isNotBlank() },
            bio = bio,
            showcaseBooks = showcaseBooks.map { it.toUiModel() },
            activeClubId = activeClubId,
            clubName = activeClubName,
            clubInviteCode = activeClubInviteCode,
            clubRole = ClubRole.fromWireName(activeClubRole),
            booksReadCount = booksReadCount,
            thoughtsSharedCount = thoughtsSharedCount,
            hasCompletedClubOnboarding = hasCompletedClubOnboarding
        )
    }
}

/**
 * Documento en `public_profiles/{uid}` para compartir perfil público sin exponer datos privados.
 */
data class PublicProfileDocument(
    val uid: String = "",
    val displayName: String = "",
    val handle: String = "",
    val initials: String = "HL",
    val photoUrl: String? = null,
    val bio: String = "",
    val showcaseBooks: List<ShowcaseBookEmbedded> = emptyList(),
    val unlockedBadgeIds: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toUiModel(sharedLists: List<UserBookListUiModel> = emptyList()): PublicProfileUiModel {
        val formattedHandle = when {
            handle.isBlank() -> "@lector"
            handle.startsWith("@") -> handle
            else -> "@$handle"
        }
        return PublicProfileUiModel(
            uid = uid,
            displayName = displayName.ifBlank { "Lector de Hipatia" },
            handle = formattedHandle,
            initials = initials.ifBlank { "HL" },
            photoUrl = photoUrl?.takeIf { it.isNotBlank() },
            bio = bio,
            showcaseBooks = showcaseBooks.map { it.toUiModel() },
            unlockedBadgeIds = unlockedBadgeIds,
            sharedLists = sharedLists
        )
    }
}

/**
 * Reserva atómica en `usernames/{normalizedHandle}` para garantizar unicidad de alias.
 */
data class UsernameClaimDocument(
    val uid: String = "",
    val handle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * Registro atómico en `email_registry/{emailKey}` para garantizar unicidad de correo.
 */
data class EmailClaimDocument(
    val uid: String = "",
    val email: String = "",
    val authProvider: String = "PASSWORD",
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * Documento en `invite_codes/{code}` para búsqueda O(1) y unicidad de código de invitación.
 */
data class InviteCodeDocument(
    val code: String = "",
    val clubId: String = "",
    val clubName: String = "",
    @get:PropertyName("isActive")
    val isActive: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * Documento en `clubs/{clubId}`.
 */
data class ClubDocument(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val inviteCode: String = "",
    val ownerUid: String = "",
    val memberCount: Int = 1,
    val currentBookId: String? = null,
    val activePollId: String? = null,
    @get:PropertyName("isArchived")
    val isArchived: Boolean = false,
    val lastRemovedMemberUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Documento en `clubs/{clubId}/members/{uid}`.
 */
data class ClubMemberDocument(
    val uid: String = "",
    val displayName: String = "",
    val handle: String = "",
    val initials: String = "",
    val role: String = ClubRole.MEMBER.name,
    @ServerTimestamp val joinedAt: Timestamp? = null
)

/**
 * Documento en `clubs/{clubId}/books/{bookId}`.
 * Incluye `ratingsByUser` (uid -> nota) y `progressByUser` (uid -> fracción 0f..1f)
 * para evitar conflictos de escritura cuando múltiples miembros leen o puntúan a la vez.
 */
data class ClubBookDocument(
    val id: String = "",
    val title: String = "",
    val author: String = "",
    val genre: String = "",
    val synopsis: String = "",
    val pages: Int = 0,
    val status: String = "CATALOG", // CURRENT, READ, CANDIDATE, CATALOG
    val currentChapterGoal: String = "",
    val progressFraction: Float = 0f,
    val progressByUser: Map<String, Float> = emptyMap(),
    val ratingsByUser: Map<String, Float> = emptyMap(),
    val reviewNotesByUser: Map<String, String> = emptyMap(),
    val availableFormats: List<String> = listOf("EPUB", "PDF"),
    val isDownloadedByDefault: Boolean = false,
    val readMonthLabel: String? = null,
    val sourceLabel: String = "Catálogo abierto",
    val md5Hash: String = "",
    val mirrorUrls: List<String> = emptyList(),
    val languageLabel: String = "Español",
    val fileSizeLabel: String = "1.4 MB",
    val coverUrl: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toUiModel(currentUid: String? = null): BookUiModel {
        val avgRating = if (ratingsByUser.isNotEmpty()) {
            ((ratingsByUser.values.average() * 10.0).roundToInt() / 10f)
        } else {
            null
        }
        val collectiveProgress = if (progressByUser.isNotEmpty()) {
            progressByUser.values.map { it.coerceIn(0f, 1f) }.average().toFloat().coerceIn(0f, 1f)
        } else {
            progressFraction.coerceIn(0f, 1f)
        }
        val personalProgress = currentUid?.let { progressByUser[it]?.coerceIn(0f, 1f) } ?: 0f

        val safeTitle = LibrarySanitizer.stripHtmlAndNormalize(title, "Obra sin título catalogado")
        val safeAuthor = LibrarySanitizer.stripHtmlAndNormalize(author, "Autor no especificado en origen")
        val safeSynopsis = LibrarySanitizer.stripHtmlAndNormalize(
            synopsis,
            "Sinopsis no disponible en la ficha original."
        )

        return BookUiModel(
            id = id,
            title = safeTitle,
            author = safeAuthor,
            genre = LibrarySanitizer.stripHtmlAndNormalize(genre, "Literatura General"),
            synopsis = safeSynopsis,
            pages = if (pages > 0) pages else 0,
            currentChapterGoal = currentChapterGoal,
            progressFraction = collectiveProgress,
            personalProgressFraction = personalProgress,
            clubRating = avgRating,
            availableFormats = availableFormats.ifEmpty { listOf("EPUB", "PDF") },
            isDownloaded = isDownloadedByDefault,
            readMonthLabel = readMonthLabel,
            sourceLabel = sourceLabel,
            md5Hash = md5Hash,
            mirrorUrls = mirrorUrls,
            languageLabel = languageLabel.ifBlank { "Español" },
            fileSizeLabel = fileSizeLabel.ifBlank { "1.4 MB" },
            hasCompleteMetadata = synopsis.isNotBlank() && pages > 0,
            coverUrl = coverUrl?.takeIf { it.isNotBlank() },
            chapters = emptyList(),
            clubStatus = status,
            userRating = currentUid?.let { ratingsByUser[it] },
            ratingsCount = ratingsByUser.size,
            ratingsByUser = ratingsByUser,
            progressByUser = progressByUser,
            reviewNotesByUser = reviewNotesByUser,
            userReviewNote = currentUid?.let { reviewNotesByUser[it].orEmpty() }.orEmpty()
        )
    }
}

/**
 * Opción embebida dentro de `PollDocument`.
 */
data class PollOptionEmbedded(
    val id: String = "",
    val bookId: String = "",
    val title: String = "",
    val author: String = "",
    val genre: String = "",
    val synopsis: String = "",
    val pages: Int = 0,
    val proposedByUid: String = "",
    val coverUrl: String? = null,
    val ratingKey: String = ""
) {
    fun toBookUiModel(): BookUiModel {
        val effectiveId = bookId.ifBlank { id }
        return LibrarySanitizer.normalizeShadowBook(
            id = effectiveId,
            rawTitle = title,
            rawAuthor = author,
            rawGenre = genre,
            rawSynopsis = synopsis,
            rawPages = pages,
            rawFormats = listOf("EPUB", "PDF"),
            coverUrl = coverUrl?.takeIf { it.isNotBlank() }
        )
    }
}

/**
 * Documento en `clubs/{clubId}/polls/{pollId}`.
 * Usa `votesByUser: Map<String, String>` (uid -> optionId) para que las votaciones concurrentes
 * de distintos miembros nunca colisionen ni permitan votos duplicados.
 */
data class PollDocument(
    val id: String = "",
    val title: String = "",
    val deadlineLabel: String = "",
    val isOpen: Boolean = true,
    val options: List<PollOptionEmbedded> = emptyList(),
    val votesByUser: Map<String, Any?> = emptyMap(),
    val proposalsByUser: Map<String, Int> = emptyMap(),
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun votesForUser(uid: String?): List<String> {
        if (uid.isNullOrBlank()) return emptyList()
        return extractVotes(votesByUser[uid])
    }

    fun allVoteOptionIds(): List<String> = votesByUser.values.flatMap(::extractVotes)

    fun toUiModel(currentUid: String?): PollUiModel {
        val countsByOption: Map<String, Int> = allVoteOptionIds().groupingBy { it }.eachCount()
        val userVotes = votesForUser(currentUid)
        val uiOptions = options.map { embedded ->
            val resolvedRatingKey = when {
                embedded.ratingKey.isNotBlank() -> embedded.ratingKey
                embedded.title.isNotBlank() -> BookRatingKey.from("", embedded.title, embedded.author)
                else -> ""
            }
            PollOptionUiModel(
                id = embedded.id,
                book = embedded.toBookUiModel(),
                votes = countsByOption[embedded.id] ?: 0,
                proposedByUid = embedded.proposedByUid,
                coverUrl = embedded.coverUrl?.takeIf { it.isNotBlank() },
                ratingKey = resolvedRatingKey
            )
        }
        return PollUiModel(
            id = id,
            title = title,
            deadlineLabel = deadlineLabel,
            options = uiOptions,
            selectedOptionId = userVotes.firstOrNull(),
            selectedOptionIds = userVotes,
            isOpen = isOpen,
            proposalsUsedByCurrentUser = currentUid?.let { proposalsByUser[it] } ?: 0
        )
    }

    companion object {
        fun extractVotes(raw: Any?): List<String> = when (raw) {
            is String -> listOfNotNull(raw.trim().takeIf { it.isNotEmpty() })
            is Iterable<*> -> raw.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .distinct()
                .take(2)
            else -> emptyList()
        }
    }
}

/**
 * Documento en `clubs/{clubId}/thoughts/{thoughtId}`.
 */
data class ThoughtDocument(
    val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorInitials: String = "",
    val authorRole: String = ClubRole.MEMBER.name,
    val timeLabel: String = "Reciente",
    val bookTitle: String = "",
    val chapterLabel: String = "",
    val fragmentQuote: String = "",
    val thoughtText: String = "",
    val categoryTag: String = "Capítulos",
    val likedByUids: List<String> = emptyList(),
    val commentsCount: Int = 0,
    val lastCommentId: String? = null,
    val editedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toUiModel(currentUid: String? = null): ThoughtPostUiModel = ThoughtPostUiModel(
        id = id,
        authorName = authorName,
        authorInitials = authorInitials.ifBlank { "HL" },
        timeAgo = formatRelativeTimestamp(createdAt, fallback = timeLabel),
        bookTitle = bookTitle,
        chapterLabel = chapterLabel,
        fragmentQuote = fragmentQuote,
        thoughtText = thoughtText,
        likesCount = likedByUids.size,
        commentsCount = commentsCount,
        categoryTag = categoryTag,
        authorRole = ClubRole.fromWireName(authorRole) ?: ClubRole.MEMBER,
        authorUid = authorUid,
        isLikedByCurrentUser = !currentUid.isNullOrBlank() && likedByUids.contains(currentUid),
        isEdited = editedAt != null
    )
}

/**
 * Documento en `clubs/{clubId}/thoughts/{thoughtId}/comments/{commentId}`.
 */
data class ThoughtCommentDocument(
    val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorInitials: String = "",
    val authorRole: String = ClubRole.MEMBER.name,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toUiModel(): ThoughtCommentUiModel = ThoughtCommentUiModel(
        id = id,
        authorUid = authorUid,
        authorName = authorName.ifBlank { "Lector de Hipatia" },
        authorInitials = authorInitials.ifBlank { "HL" },
        authorRole = ClubRole.fromWireName(authorRole) ?: ClubRole.MEMBER,
        text = text,
        timeAgo = formatRelativeTimestamp(createdAt, fallback = "Ahora mismo")
    )
}

/**
 * Documento en `clubs/{clubId}/events/{eventId}`.
 */
data class ClubEventDocument(
    val id: String = "",
    val yearMonth: String? = null,
    val dayOfMonth: Int = 1,
    val monthLabel: String = "Noviembre",
    val title: String = "",
    val description: String = "",
    val timeLabel: String = "",
    val categoryLabel: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toUiModel(fallbackYear: Int = YearMonth.now().year): ClubEventUiModel {
        val resolvedYearMonth = ClubCalendarUtils.resolveYearMonth(
            yearMonthRaw = yearMonth.orEmpty(),
            monthLabel = monthLabel,
            fallbackYear = fallbackYear
        ).toString()
        return ClubEventUiModel(
            id = id,
            dayOfMonth = dayOfMonth,
            monthLabel = monthLabel,
            title = title,
            description = description,
            timeLabel = timeLabel,
            categoryLabel = categoryLabel,
            yearMonth = resolvedYearMonth
        )
    }
}

/**
 * Documento en `users/{uid}/club_memberships/{clubId}`.
 */
data class UserClubMembershipDocument(
    val clubId: String = "",
    val clubName: String = "",
    val inviteCode: String = "",
    val role: String = ClubRole.MEMBER.name,
    @ServerTimestamp val joinedAt: Timestamp? = null
) {
    fun toUiModel(): UserClubMembershipUiModel = UserClubMembershipUiModel(
        clubId = clubId,
        clubName = clubName,
        inviteCode = inviteCode,
        role = ClubRole.fromWireName(role) ?: ClubRole.MEMBER
    )
}

/**
 * Documento en `users/{uid}/book_ratings/{ratingKey}`.
 */
data class UserBookRatingDocument(
    val ratingKey: String = "",
    val bookId: String = "",
    val title: String = "",
    val author: String = "",
    val coverUrl: String? = null,
    val rating: Float = 0.5f,
    val reviewNote: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toUiModel(): UserBookRatingUiModel = UserBookRatingUiModel(
        ratingKey = ratingKey,
        bookId = bookId,
        title = title,
        author = author,
        coverUrl = coverUrl?.takeIf { it.isNotBlank() },
        rating = ClubDomainRules.normalizeHalfStarRating(rating),
        reviewNote = reviewNote,
        updatedAtMs = updatedAt?.toDate()?.time ?: 0L
    )
}

/**
 * Libro embebido dentro de `UserBookListDocument`.
 */
data class BookListItemEmbedded(
    val ratingKey: String = "",
    val bookId: String = "",
    val title: String = "",
    val author: String = "",
    val coverUrl: String? = null,
    val addedAtMs: Long = 0L
) {
    fun toUiModel(): BookListItemUiModel = BookListItemUiModel(
        ratingKey = ratingKey,
        bookId = bookId,
        title = title,
        author = author,
        coverUrl = coverUrl?.takeIf { it.isNotBlank() },
        addedAtMs = addedAtMs
    )
}

/**
 * Documento en `users/{uid}/book_lists/{listId}`.
 */
data class UserBookListDocument(
    val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val description: String = "",
    val visibility: String = BookListVisibility.PRIVATE.name,
    val sharedClubId: String? = null,
    @get:PropertyName("isDefaultFutureReads")
    val isDefaultFutureReads: Boolean = false,
    val items: List<BookListItemEmbedded> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toUiModel(): UserBookListUiModel = UserBookListUiModel(
        id = id,
        ownerUid = ownerUid,
        name = name,
        description = description,
        visibility = BookListVisibility.fromWireName(visibility),
        sharedClubId = sharedClubId?.takeIf { it.isNotBlank() },
        isDefaultFutureReads = isDefaultFutureReads,
        items = items.map { it.toUiModel() }
    )
}

private val SPANISH_SHORT_DATE_FORMATTER =
    DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-ES"))
private val SPANISH_SHORT_DATE_YEAR_FORMATTER =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-ES"))

private fun formatRelativeTimestamp(
    timestamp: Timestamp?,
    fallback: String,
    nowMs: Long = System.currentTimeMillis()
): String {
    if (timestamp == null) return fallback.ifBlank { "Reciente" }
    val targetMs = timestamp.toDate().time
    val diffMs = (nowMs - targetMs).coerceAtLeast(0L)
    return when {
        diffMs < 60_000L -> "Ahora mismo"
        diffMs < 3_600_000L -> "Hace ${diffMs / 60_000L} min"
        diffMs < 86_400_000L -> "Hace ${diffMs / 3_600_000L} h"
        diffMs < 7L * 86_400_000L -> {
            val days = diffMs / 86_400_000L
            if (days == 1L) "Hace 1 día" else "Hace $days días"
        }
        else -> {
            val zone = ZoneId.systemDefault()
            val targetDate = Instant.ofEpochMilli(targetMs).atZone(zone).toLocalDate()
            val currentYear = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().year
            val formatter = if (targetDate.year == currentYear) {
                SPANISH_SHORT_DATE_FORMATTER
            } else {
                SPANISH_SHORT_DATE_YEAR_FORMATTER
            }
            targetDate.format(formatter)
        }
    }
}

/**
 * Marcador embebido para sincronización de estado de lectura del usuario en Firestore.
 */
data class BookmarkEmbedded(
    val id: String = "",
    val pageIndex: Int = 0,
    val chapterTitle: String = "",
    val locNumber: Int = 1,
    val createdAtLabel: String = "",
    val locatorJson: String? = null
) {
    fun toUiModel(): KindleBookmark = KindleBookmark(
        id = id,
        pageIndex = pageIndex,
        chapterTitle = chapterTitle,
        locNumber = locNumber,
        createdAtLabel = createdAtLabel,
        locatorJson = locatorJson?.takeIf { it.isNotBlank() }
    )

    companion object {
        fun fromUiModel(model: KindleBookmark): BookmarkEmbedded = BookmarkEmbedded(
            id = model.id,
            pageIndex = model.pageIndex,
            chapterTitle = model.chapterTitle,
            locNumber = model.locNumber,
            createdAtLabel = model.createdAtLabel,
            locatorJson = model.locatorJson?.takeIf { it.isNotBlank() }
        )
    }
}

/**
 * Cita subrayada embebida para sincronización de estado de lectura del usuario en Firestore.
 */
data class HighlightQuoteEmbedded(
    val id: String = "",
    val chapterTitle: String = "",
    val pageIndex: Int = 0,
    val locNumber: Int = 1,
    val quoteText: String = "",
    val personalNote: String = "",
    val isSharedToClub: Boolean = false,
    val locatorJson: String? = null,
    val highlightColorHex: String = "#F6D55C"
) {
    fun toUiModel(): KindleHighlightQuote = KindleHighlightQuote(
        id = id,
        chapterTitle = chapterTitle,
        pageIndex = pageIndex,
        locNumber = locNumber,
        quoteText = quoteText,
        personalNote = personalNote,
        isSharedToClub = isSharedToClub,
        locatorJson = locatorJson?.takeIf { it.isNotBlank() },
        highlightColorHex = highlightColorHex.ifBlank { "#F6D55C" }
    )

    companion object {
        fun fromUiModel(model: KindleHighlightQuote): HighlightQuoteEmbedded = HighlightQuoteEmbedded(
            id = model.id,
            chapterTitle = model.chapterTitle,
            pageIndex = model.pageIndex,
            locNumber = model.locNumber,
            quoteText = model.quoteText,
            personalNote = model.personalNote,
            isSharedToClub = model.isSharedToClub,
            locatorJson = model.locatorJson?.takeIf { it.isNotBlank() },
            highlightColorHex = model.highlightColorHex.ifBlank { "#F6D55C" }
        )
    }
}

/**
 * Documento en `users/{uid}/reading_states/{safeBookId}` para sincronizar entre sesiones
 * el progreso, citas, notas, marcadores y metadatos de cada libro, incluso si el fichero
 * local se elimina para liberar espacio.
 */
data class UserReadingStateDocument(
    val bookId: String = "",
    val lastPageIndex: Int = 0,
    val totalPages: Int = 1,
    val personalProgressFraction: Float = 0f,
    val preferredFormat: String = "EPUB",
    val fontSizeSp: Int = 18,
    val useSerifFont: Boolean = true,
    val readerPaperTheme: String = "AUTO",
    val bookmarks: List<BookmarkEmbedded> = emptyList(),
    val highlights: List<HighlightQuoteEmbedded> = emptyList(),
    val bookTitle: String = "",
    val bookAuthor: String = "",
    val bookGenre: String = "",
    val bookSynopsis: String = "",
    val bookCoverUrl: String? = null,
    val bookSourceLabel: String = "",
    val bookMirrorUrls: List<String> = emptyList(),
    val updatedAtMs: Long = 0L,
    val readiumLocatorJson: String? = null,
    val fontScale: Float = 1.0f,
    val fontFamilyKey: String = "ORIGINAL",
    val lineHeight: Float = 1.4f,
    val pageMargins: Float = 1.0f,
    val publisherStyles: Boolean = true,
    val scrollMode: Boolean = false,
    val textAlign: String = "JUSTIFY"
) {
    fun toUiModel(): ReaderBookState = ReaderBookState(
        bookId = bookId,
        lastPageIndex = lastPageIndex.coerceAtLeast(0),
        totalPages = totalPages.coerceAtLeast(1),
        personalProgressFraction = personalProgressFraction.coerceIn(0f, 1f),
        preferredFormat = preferredFormat.ifBlank { "EPUB" },
        fontSizeSp = fontSizeSp.coerceIn(12, 32),
        useSerifFont = useSerifFont,
        readerPaperTheme = readerPaperTheme.ifBlank { "AUTO" },
        bookmarks = bookmarks.map { it.toUiModel() },
        highlights = highlights.map { it.toUiModel() },
        bookTitle = bookTitle,
        bookAuthor = bookAuthor,
        bookGenre = bookGenre,
        bookSynopsis = bookSynopsis,
        bookCoverUrl = bookCoverUrl?.takeIf { it.isNotBlank() },
        bookSourceLabel = bookSourceLabel,
        bookMirrorUrls = bookMirrorUrls,
        readiumLocatorJson = readiumLocatorJson?.takeIf { it.isNotBlank() },
        fontScale = if (fontScale > 0f) fontScale.coerceIn(0.5f, 3.0f) else 1.0f,
        fontFamilyKey = fontFamilyKey.ifBlank { "ORIGINAL" },
        lineHeight = if (lineHeight > 0f) lineHeight.coerceIn(1.0f, 3.0f) else 1.4f,
        pageMargins = if (pageMargins > 0f) pageMargins.coerceIn(0.25f, 3.0f) else 1.0f,
        publisherStyles = publisherStyles,
        scrollMode = scrollMode,
        textAlign = textAlign.ifBlank { "JUSTIFY" },
        updatedAtMs = updatedAtMs.coerceAtLeast(0L)
    )

    companion object {
        fun fromUiModel(state: ReaderBookState): UserReadingStateDocument = UserReadingStateDocument(
            bookId = state.bookId,
            lastPageIndex = state.lastPageIndex,
            totalPages = state.totalPages,
            personalProgressFraction = state.personalProgressFraction,
            preferredFormat = state.preferredFormat,
            fontSizeSp = state.fontSizeSp,
            useSerifFont = state.useSerifFont,
            readerPaperTheme = state.readerPaperTheme,
            bookmarks = state.bookmarks.map { BookmarkEmbedded.fromUiModel(it) },
            highlights = state.highlights.map { HighlightQuoteEmbedded.fromUiModel(it) },
            bookTitle = state.bookTitle,
            bookAuthor = state.bookAuthor,
            bookGenre = state.bookGenre,
            bookSynopsis = state.bookSynopsis,
            bookCoverUrl = state.bookCoverUrl,
            bookSourceLabel = state.bookSourceLabel,
            bookMirrorUrls = state.bookMirrorUrls,
            updatedAtMs = state.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            readiumLocatorJson = state.readiumLocatorJson?.takeIf { it.isNotBlank() },
            fontScale = state.fontScale,
            fontFamilyKey = state.fontFamilyKey,
            lineHeight = state.lineHeight,
            pageMargins = state.pageMargins,
            publisherStyles = state.publisherStyles,
            scrollMode = state.scrollMode,
            textAlign = state.textAlign
        )
    }
}

/**
 * Documento de control de acceso a la Beta privada en `beta_access/{uid}`.
 */
data class BetaAccessDocument(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val status: String = "",
    @ServerTimestamp
    val requestedAt: Timestamp? = null
)
