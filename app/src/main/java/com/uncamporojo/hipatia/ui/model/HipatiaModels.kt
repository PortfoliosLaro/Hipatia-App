package com.uncamporojo.hipatia.ui.model

import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.data.catalog.search.FuzzyMatcher
import com.uncamporojo.hipatia.data.catalog.search.QueryIntentParser
import kotlin.math.roundToInt

/**
 * Roles jerárquicos dentro de un Club de Lectura de Hipatia.
 */
enum class ClubRole(val label: String, val badgeDescription: String) {
    ADMIN(
        label = "Administrador",
        badgeDescription = "Control total del club, miembros, invitaciones y lecturas"
    ),
    SUPERVISOR(
        label = "Supervisor",
        badgeDescription = "Moderación de debates, encuestas y calendario del club"
    ),
    MEMBER(
        label = "Miembro",
        badgeDescription = "Participación en lecturas, pensamientos y votaciones"
    );

    companion object {
        fun fromWireName(raw: String?): ClubRole? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
        }
    }
}

/**
 * Nivel de privacidad de una lista personal de lectura.
 */
enum class BookListVisibility(val label: String) {
    PRIVATE("Privada"),
    CLUB("Solo mi club"),
    PUBLIC("Pública");

    companion object {
        fun fromWireName(raw: String?): BookListVisibility {
            if (raw.isNullOrBlank()) return PRIVATE
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: PRIVATE
        }
    }
}

/**
 * Preferencia del usuario para visualizar su progresión de lectura en las tarjetas,
 * ficha del libro, inicio y pie del lector digital sin solapamientos.
 */
enum class ProgressDisplayMode(val label: String, val description: String) {
    PERCENTAGE(
        label = "Porcentaje (%)",
        description = "Muestra el porcentaje completado y el restante"
    ),
    PAGE(
        label = "Página",
        description = "Muestra la página actual sobre el total del libro"
    ),
    LOCATION(
        label = "Posición (Loc)",
        description = "Muestra la posición digital exacta dentro de la obra"
    );

    companion object {
        fun fromWireName(raw: String?): ProgressDisplayMode {
            if (raw.isNullOrBlank()) return PERCENTAGE
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: PERCENTAGE
        }
    }
}

/**
 * Formatea una única etiqueta limpia de progresión de lectura según la preferencia elegida por el usuario,
 * evitando que porcentaje, página y posición se solapen en pantalla.
 */
fun formatReadingProgressBadge(
    progressFraction: Float,
    totalPages: Int,
    mode: ProgressDisplayMode,
    includeRemaining: Boolean = false
): String {
    val safeFraction = progressFraction.coerceIn(0f, 1f)
    val effectiveTotalPages = if (totalPages > 0) totalPages else 250
    val currentPage = if (safeFraction <= 0f) {
        1
    } else {
        (safeFraction * effectiveTotalPages).roundToInt().coerceIn(1, effectiveTotalPages)
    }
    val locMultiplier = 18
    val totalLoc = (effectiveTotalPages * locMultiplier).coerceAtLeast(18)
    val currentLoc = if (safeFraction <= 0f) {
        1
    } else {
        (safeFraction * totalLoc).roundToInt().coerceIn(1, totalLoc)
    }
    val pct = (safeFraction * 100f).roundToInt().coerceIn(0, 100)

    return when (mode) {
        ProgressDisplayMode.PERCENTAGE -> {
            if (includeRemaining) "$pct% completado (${100 - pct}% restante)" else "$pct%"
        }
        ProgressDisplayMode.PAGE -> {
            if (totalPages > 0) {
                "Pág. $currentPage de $totalPages"
            } else {
                "Pág. $currentPage"
            }
        }
        ProgressDisplayMode.LOCATION -> {
            "Posición $currentLoc de $totalLoc"
        }
    }
}

/**
 * Capítulo estructurado de un libro para el lector digital integrado.
 */
data class BookChapterContent(
    val id: String,
    val title: String,
    val paragraphs: List<String>
)

/**
 * Marcador de página del lector digital.
 */
data class KindleBookmark(
    val id: String,
    val pageIndex: Int,
    val chapterTitle: String,
    val locNumber: Int,
    val createdAtLabel: String,
    val locatorJson: String? = null
)

/**
 * Cita o fragmento subrayado con nota personal dentro del lector digital.
 */
data class KindleHighlightQuote(
    val id: String,
    val chapterTitle: String,
    val pageIndex: Int,
    val locNumber: Int,
    val quoteText: String,
    val personalNote: String,
    val isSharedToClub: Boolean = false,
    val locatorJson: String? = null,
    val highlightColorHex: String = "#F6D55C"
)

/**
 * Métricas en vivo del lector digital de Hipatia.
 */
data class KindleReadingMetrics(
    val currentPage: Int,
    val totalPages: Int,
    val currentLoc: Int,
    val totalLoc: Int,
    val completedPercent: Int,
    val remainingPercent: Int,
    val progressFraction: Float,
    val estimatedRemainingMinutes: Int
)

/**
 * Estado persistido localmente por libro para el lector digital.
 * Se conserva aunque el usuario elimine el fichero binario (.epub/.pdf) descargado.
 */
data class ReaderBookState(
    val bookId: String,
    val lastPageIndex: Int = 0,
    val totalPages: Int = 1,
    val personalProgressFraction: Float = 0f,
    val preferredFormat: String = "EPUB",
    val fontSizeSp: Int = 18,
    val useSerifFont: Boolean = true,
    val readerPaperTheme: String = "AUTO", // AUTO, DAY, PAPYRUS, NIGHT, AMOLED
    val bookmarks: List<KindleBookmark> = emptyList(),
    val highlights: List<KindleHighlightQuote> = emptyList(),
    val bookTitle: String = "",
    val bookAuthor: String = "",
    val bookGenre: String = "",
    val bookSynopsis: String = "",
    val bookCoverUrl: String? = null,
    val bookSourceLabel: String = "",
    val bookMirrorUrls: List<String> = emptyList(),
    val readiumLocatorJson: String? = null,
    val fontScale: Float = 1.0f,
    val fontFamilyKey: String = "ORIGINAL",
    val lineHeight: Float = 1.4f,
    val pageMargins: Float = 1.0f,
    val publisherStyles: Boolean = true,
    val scrollMode: Boolean = false,
    val textAlign: String = "JUSTIFY",
    val updatedAtMs: Long = 0L
)

data class BookUiModel(
    val id: String,
    val title: String,
    val author: String,
    val genre: String,
    val synopsis: String,
    val pages: Int,
    val currentChapterGoal: String = "",
    val progressFraction: Float = 0f,
    val personalProgressFraction: Float = 0f,
    val clubRating: Float? = null,
    val availableFormats: List<String> = listOf("EPUB", "PDF"),
    val isDownloaded: Boolean = false,
    val readMonthLabel: String? = null,
    val sourceLabel: String = "Archivo Federado",
    val md5Hash: String = "",
    val mirrorUrls: List<String> = emptyList(),
    val languageLabel: String = "Español",
    val fileSizeLabel: String = "1.4 MB",
    val hasCompleteMetadata: Boolean = true,
    val coverUrl: String? = null,
    val localEpubPath: String? = null,
    val localPdfPath: String? = null,
    val chapters: List<BookChapterContent> = emptyList(),
    val clubStatus: String? = null,
    val userRating: Float? = null,
    val ratingsCount: Int = 0,
    val ratingsByUser: Map<String, Float> = emptyMap(),
    val progressByUser: Map<String, Float> = emptyMap(),
    val reviewNotesByUser: Map<String, String> = emptyMap(),
    val userReviewNote: String = ""
)

data class PollOptionUiModel(
    val id: String,
    val book: BookUiModel,
    val votes: Int,
    val proposedByUid: String = "",
    val coverUrl: String? = null,
    val ratingKey: String = ""
)

data class PollUiModel(
    val id: String,
    val title: String,
    val deadlineLabel: String,
    val options: List<PollOptionUiModel>,
    val selectedOptionId: String? = null,
    val selectedOptionIds: List<String> = listOfNotNull(selectedOptionId),
    val isOpen: Boolean = true,
    val proposalsUsedByCurrentUser: Int = 0
) {
    val totalVotes: Int
        get() = options.sumOf { it.votes }

    fun percentageFor(optionId: String): Int {
        val total = totalVotes
        if (total <= 0) return 0
        val optionVotes = options.firstOrNull { it.id == optionId }?.votes ?: 0
        return ((optionVotes.toFloat() / total.toFloat()) * 100f).roundToInt()
    }

    fun voteFor(optionId: String): PollUiModel {
        val currentVotes = selectedOptionIds.ifEmpty { listOfNotNull(selectedOptionId) }
        val isRemoving = optionId in currentVotes
        val updatedVotes = if (isRemoving) {
            currentVotes - optionId
        } else {
            (currentVotes + optionId).distinct().take(2)
        }
        val updatedOptions = options.map { option ->
            when {
                option.id == optionId && isRemoving -> option.copy(votes = (option.votes - 1).coerceAtLeast(0))
                option.id == optionId && !isRemoving -> option.copy(votes = option.votes + 1)
                else -> option
            }
        }
        return copy(
            options = updatedOptions,
            selectedOptionId = updatedVotes.firstOrNull(),
            selectedOptionIds = updatedVotes
        )
    }
}

data class ThoughtPostUiModel(
    val id: String,
    val authorName: String,
    val authorInitials: String,
    val timeAgo: String,
    val bookTitle: String,
    val chapterLabel: String,
    val fragmentQuote: String,
    val thoughtText: String,
    val likesCount: Int,
    val commentsCount: Int,
    val categoryTag: String = "Capítulos",
    val authorRole: ClubRole = ClubRole.MEMBER,
    val authorUid: String = "",
    val isLikedByCurrentUser: Boolean = false,
    val isEdited: Boolean = false
)

data class ClubEventUiModel(
    val id: String,
    val dayOfMonth: Int,
    val monthLabel: String,
    val title: String,
    val description: String,
    val timeLabel: String,
    val categoryLabel: String,
    val yearMonth: String = ""
)

data class UserClubMembershipUiModel(
    val clubId: String,
    val clubName: String,
    val inviteCode: String,
    val role: ClubRole = ClubRole.MEMBER
)

data class UserBookRatingUiModel(
    val ratingKey: String,
    val bookId: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    val rating: Float,
    val reviewNote: String = "",
    val updatedAtMs: Long = 0L
)

data class BookListItemUiModel(
    val ratingKey: String,
    val bookId: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null,
    val addedAtMs: Long = 0L
)

data class UserBookListUiModel(
    val id: String,
    val ownerUid: String = "",
    val name: String,
    val description: String = "",
    val visibility: BookListVisibility = BookListVisibility.PRIVATE,
    val sharedClubId: String? = null,
    val isDefaultFutureReads: Boolean = false,
    val items: List<BookListItemUiModel> = emptyList()
)

data class ThoughtCommentUiModel(
    val id: String,
    val authorUid: String,
    val authorName: String,
    val authorInitials: String,
    val authorRole: ClubRole = ClubRole.MEMBER,
    val text: String,
    val timeAgo: String
)

data class ShowcaseBookUiModel(
    val ratingKey: String,
    val bookId: String,
    val title: String,
    val author: String,
    val coverUrl: String? = null
)

data class PublicProfileUiModel(
    val uid: String,
    val displayName: String,
    val handle: String,
    val initials: String,
    val photoUrl: String? = null,
    val bio: String = "",
    val showcaseBooks: List<ShowcaseBookUiModel> = emptyList(),
    val unlockedBadgeIds: List<String> = emptyList(),
    val sharedLists: List<UserBookListUiModel> = emptyList()
)

data class UserProfileUiModel(
    val uid: String = "",
    val name: String = "Lector de Hipatia",
    val handle: String = "@lector",
    val email: String = "",
    val initials: String = "HL",
    val photoUrl: String? = null,
    val bio: String = "",
    val showcaseBooks: List<ShowcaseBookUiModel> = emptyList(),
    val activeClubId: String? = null,
    val clubName: String? = null,
    val clubInviteCode: String? = null,
    val clubRole: ClubRole? = null,
    val booksReadCount: Int = 0,
    val thoughtsSharedCount: Int = 0,
    val hasCompletedClubOnboarding: Boolean = false
) {
    val hasActiveClub: Boolean
        get() = !activeClubId.isNullOrBlank() && !clubName.isNullOrBlank()
}

fun filterCatalogBooks(books: List<BookUiModel>, query: String): List<BookUiModel> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return books
    val intent = QueryIntentParser.parse(trimmed)
    val intentText = intent.searchText.takeIf { it.isNotBlank() && it != trimmed }
    val normalizedQuery = ShadowCatalogRepository.normalizeForMatch(trimmed)
    val queryTokens = ShadowCatalogRepository.extractSearchTokens(trimmed)
    val fuzzyTokens = ShadowCatalogRepository.extractSearchTokens(intent.titleText)

    return books.filter { book ->
        if (book.title.contains(trimmed, ignoreCase = true) ||
            book.author.contains(trimmed, ignoreCase = true) ||
            book.genre.contains(trimmed, ignoreCase = true) ||
            book.md5Hash.contains(trimmed, ignoreCase = true)
        ) {
            return@filter true
        }
        if (normalizedQuery.isBlank()) return@filter false
        val normalizedBookText = ShadowCatalogRepository.normalizeForMatch(
            "${book.title} ${book.author} ${book.genre} ${book.md5Hash}"
        )
        if (normalizedBookText.contains(normalizedQuery) ||
            (queryTokens.isNotEmpty() && queryTokens.all { normalizedBookText.contains(it) })
        ) {
            return@filter true
        }
        if (intentText != null) {
            val intentTokens = ShadowCatalogRepository.extractSearchTokens(intentText)
            if (intentTokens.isNotEmpty() && intentTokens.all { normalizedBookText.contains(it) }) {
                return@filter true
            }
        }
        val bookWords = normalizedBookText.split(' ').filter { it.isNotBlank() }
        fuzzyTokens.isNotEmpty() && fuzzyTokens.all { FuzzyMatcher.bestSimilarity(it, bookWords) >= 0.85 }
    }
}
