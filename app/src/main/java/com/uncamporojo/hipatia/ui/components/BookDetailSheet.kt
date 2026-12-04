package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.data.model.ClubMemberDocument
import com.uncamporojo.hipatia.domain.club.ClubDomainRules
import com.uncamporojo.hipatia.domain.library.BookListRules
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ProgressDisplayMode
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.formatReadingProgressBadge
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Hoja modal de detalle de un libro con metadatos, selector de formato, valoraciones 0.5-5.0,
 * desgloses del club y acciones directas (Descargar, Leer en Hipatia, Abrir en lector externo,
 * Exportar y fijar como Libro del Mes).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailSheet(
    book: BookUiModel,
    progressDisplayMode: ProgressDisplayMode = ProgressDisplayMode.PERCENTAGE,
    preferredExportFormat: String = "EPUB",
    isDownloading: Boolean = false,
    isOpeningReader: Boolean = false,
    isExporting: Boolean = false,
    isEnrichingMetadata: Boolean = false,
    currentUid: String? = null,
    currentClubRole: ClubRole? = null,
    hasActiveClub: Boolean = false,
    clubMembers: List<ClubMemberDocument> = emptyList(),
    personalRating: Float? = null,
    personalReviewNote: String = "",
    userBookLists: List<UserBookListUiModel> = emptyList(),
    isClubBook: Boolean = false,
    onDownloadBook: (BookUiModel) -> Unit = {},
    onDeleteLocalBook: (BookUiModel) -> Unit = {},
    onExportBook: (BookUiModel, String) -> Unit = { _, _ -> },
    onOpenReader: (BookUiModel) -> Unit = {},
    onOpenExternalReader: (BookUiModel, String) -> Unit = { target, _ -> onOpenReader(target) },
    onRateBook: (BookUiModel, Float, String) -> Unit = { _, _, _ -> },
    onDeleteBookRating: (BookUiModel) -> Unit = {},
    onToggleFutureReads: (BookUiModel) -> Unit = {},
    onOpenBookListPicker: (BookUiModel) -> Unit = {},
    onSetAsClubCurrentBook: (BookUiModel) -> Unit = {},
    onUpdateManualProgress: (BookUiModel) -> Unit = {},
    onDismiss: () -> Unit
) {
    var selectedFormat by remember(book.id, preferredExportFormat) {
        val preferred = preferredExportFormat.trim().uppercase()
        mutableStateOf(
            if (preferred in book.availableFormats) preferred
            else book.availableFormats.firstOrNull() ?: "EPUB"
        )
    }

    val savedPersonalRating = remember(book.id, personalRating, book.userRating) {
        (personalRating ?: book.userRating)?.let { ClubDomainRules.normalizeHalfStarRating(it) }
    }
    val savedPersonalNote = remember(book.id, personalReviewNote, book.userReviewNote) {
        personalReviewNote.ifBlank { book.userReviewNote }
    }
    var draftRating by remember(book.id, savedPersonalRating) {
        mutableStateOf(savedPersonalRating)
    }
    var draftNote by remember(book.id, savedPersonalNote) {
        mutableStateOf(savedPersonalNote)
    }
    var showConfirmRateDialog by remember { mutableStateOf(false) }
    var showConfirmDeleteRatingDialog by remember { mutableStateOf(false) }

    val bookKey = remember(book.md5Hash, book.title, book.author) {
        BookRatingKey.from(book.md5Hash, book.title, book.author)
    }
    val isInFutureReads = remember(userBookLists, bookKey) {
        userBookLists
            .firstOrNull { it.isDefaultFutureReads || it.id == BookListRules.DEFAULT_FUTURE_READS_ID }
            ?.items
            ?.any { it.ratingKey == bookKey } == true
    }

    val isBusy = isDownloading || isOpeningReader
    val isPrivileged = currentClubRole == ClubRole.ADMIN || currentClubRole == ClubRole.SUPERVISOR
    val membersByUid = remember(clubMembers) { clubMembers.associateBy { it.uid } }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    HipatiaModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                BookCoverThumbnail(
                    coverUrl = book.coverUrl,
                    title = book.title,
                    pages = book.pages,
                    fileSizeLabel = book.fileSizeLabel,
                    showFullPagesSuffix = true,
                    modifier = Modifier.size(width = 92.dp, height = 134.dp)
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val pagesInfo = if (book.pages > 0) " · ${book.pages} págs." else ""
                    Text(
                        text = "${book.genre} · ${book.languageLabel}$pagesInfo · ${book.fileSizeLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        book.availableFormats.forEach { format ->
                            FilterChip(
                                selected = selectedFormat == format,
                                onClick = { selectedFormat = format },
                                label = {
                                    Text(
                                        text = format,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (book.personalProgressFraction > 0f) {
                val formattedProgress = formatReadingProgressBadge(
                    progressFraction = book.personalProgressFraction,
                    totalPages = book.pages,
                    mode = progressDisplayMode,
                    includeRemaining = true
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tu progreso de lectura",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = formattedProgress,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { book.personalProgressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { onUpdateManualProgress(book) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Actualizar página manual")
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onUpdateManualProgress(book) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Registrar progreso manual (página)")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isInFutureReads) {
                    FilledTonalButton(
                        onClick = { onToggleFutureReads(book) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Futuras lecturas",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onToggleFutureReads(book) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Futuras lecturas",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = { onOpenBookListPicker(book) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Añadir a lista",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            PersonalRatingCard(
                draftRating = draftRating,
                savedRating = savedPersonalRating,
                draftNote = draftNote,
                savedNote = savedPersonalNote,
                onDraftRatingChanged = { newRating ->
                    draftRating = ClubDomainRules.normalizeHalfStarRating(newRating)
                },
                onDraftNoteChanged = { nextNote ->
                    if (nextNote.length <= BookListRules.MAX_REVIEW_NOTE_LENGTH) {
                        draftNote = nextNote
                    }
                },
                onRequestSave = {
                    if (draftRating != null) {
                        showConfirmRateDialog = true
                    }
                },
                onRequestDelete = {
                    showConfirmDeleteRatingDialog = true
                }
            )

            if (hasActiveClub && isClubBook) {
                Spacer(modifier = Modifier.height(14.dp))
                ClubBookRatingsCard(
                    book = book,
                    currentUid = currentUid,
                    membersByUid = membersByUid
                )

                if (isPrivileged) {
                    Spacer(modifier = Modifier.height(14.dp))
                    ClubMemberProgressBreakdownCard(
                        book = book,
                        currentUid = currentUid,
                        membersByUid = membersByUid
                    )
                }
            }

            if (hasActiveClub && isPrivileged) {
                Spacer(modifier = Modifier.height(14.dp))
                val isAlreadyCurrent = book.clubStatus == "CURRENT"
                FilledTonalButton(
                    onClick = { onSetAsClubCurrentBook(book) },
                    enabled = !isBusy && !isAlreadyCurrent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAlreadyCurrent) {
                            "Ya es el Libro del Mes actual"
                        } else {
                            "Fijar como Libro del Mes"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Sinopsis",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
            if (isEnrichingMetadata && LibrarySanitizer.isPlaceholderSynopsis(book.synopsis, book.title)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Consultando sinopsis y ficha editorial…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                SelectionContainer {
                    Text(
                        text = LibrarySanitizer.stripHtmlAndNormalize(book.synopsis, book.synopsis),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            HipatiaCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Fuente: ${book.sourceLabel} · Idioma: ${book.languageLabel} · Formato: $selectedFormat",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "Descarga directa desde repositorios configurados y tu cuenta de Z-Library",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!book.isDownloaded) {
                    Button(
                        onClick = { onDownloadBook(book) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Descargando…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Descargar",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = { onOpenReader(book) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isOpeningReader) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Abriendo en el Lector…")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.AutoStories,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (book.personalProgressFraction > 0f) {
                                    "Leer en Hipatia · Continuar"
                                } else {
                                    "Leer en Hipatia"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenExternalReader(book, selectedFormat) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Abrir en lector externo",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onExportBook(book, selectedFormat) },
                            enabled = !isBusy && !isExporting,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Exportando…",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.IosShare,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Exportar $selectedFormat",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { onDeleteLocalBook(book) },
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Eliminar descarga",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    val pendingRating = draftRating
    if (showConfirmRateDialog && pendingRating != null) {
        val ratingLabel = String.format(Locale.getDefault(), "%.1f", pendingRating)
        AlertDialog(
            onDismissRequest = { showConfirmRateDialog = false },
            title = { Text("Confirmar valoración") },
            text = { Text("¿Confirmas fijar esta valoración de $ratingLabel ★?") },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmRateDialog = false
                        onRateBook(
                            book,
                            pendingRating,
                            BookListRules.normalizeReviewNote(draftNote)
                        )
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRateDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showConfirmDeleteRatingDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDeleteRatingDialog = false },
            title = { Text("Eliminar valoración") },
            text = { Text("¿Confirmas que quieres eliminar tu valoración y nota de este libro?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDeleteRatingDialog = false
                        onDeleteBookRating(book)
                    }
                ) {
                    Text(
                        text = "Eliminar",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDeleteRatingDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun PersonalRatingCard(
    draftRating: Float?,
    savedRating: Float?,
    draftNote: String,
    savedNote: String,
    onDraftRatingChanged: (Float) -> Unit,
    onDraftNoteChanged: (String) -> Unit,
    onRequestSave: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val hasChanges = draftRating != savedRating || draftNote.trim() != savedNote.trim()

    HipatiaCard(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tu valoración (0.5–5.0)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (draftRating != null) {
                        String.format(Locale.getDefault(), "%.1f / 5.0 ★", draftRating)
                    } else {
                        "Sin valorar"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val next = ((draftRating ?: 1.0f) - 0.5f).coerceIn(0.5f, 5.0f)
                        onDraftRatingChanged(next)
                    },
                    enabled = draftRating == null || draftRating > 0.5f
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = "Restar media estrella"
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val displayed = draftRating ?: 0f
                    for (star in 1..5) {
                        val icon = when {
                            displayed >= star -> Icons.Filled.Star
                            displayed >= star - 0.5f -> Icons.AutoMirrored.Filled.StarHalf
                            else -> Icons.Outlined.StarOutline
                        }
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = "$star estrellas",
                                tint = if (displayed >= star - 0.5f) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(32.dp)
                            )
                            Row(modifier = Modifier.matchParentSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable { onDraftRatingChanged(star - 0.5f) }
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable { onDraftRatingChanged(star.toFloat()) }
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = {
                        val next = ((draftRating ?: 0f) + 0.5f).coerceIn(0.5f, 5.0f)
                        onDraftRatingChanged(next)
                    },
                    enabled = draftRating == null || draftRating < 5.0f
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Sumar media estrella"
                    )
                }
            }

            Text(
                text = "Toca la mitad izquierda o derecha de cada estrella para elegir medias estrellas.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = draftNote,
                onValueChange = onDraftNoteChanged,
                placeholder = { Text("Escribe una nota personal o reseña (opcional)") },
                minLines = 2,
                maxLines = 4,
                supportingText = {
                    Text("${draftNote.length}/${BookListRules.MAX_REVIEW_NOTE_LENGTH}")
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onRequestSave,
                enabled = draftRating != null && (savedRating == null || hasChanges),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Guardar valoración")
            }

            if (savedRating != null) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onRequestDelete,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Eliminar valoración",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun ClubBookRatingsCard(
    book: BookUiModel,
    currentUid: String?,
    membersByUid: Map<String, ClubMemberDocument>
) {
    val sortedRatings = remember(book.ratingsByUser, membersByUid) {
        book.ratingsByUser.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Float>> { it.value }
                    .thenBy { membersByUid[it.key]?.displayName ?: it.key }
            )
    }

    HipatiaCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Valoraciones del club",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                val totalRatings = maxOf(book.ratingsCount, book.ratingsByUser.size)
                val avgText = book.clubRating?.let {
                    String.format(Locale.getDefault(), "%.1f ★ (%d)", it, totalRatings)
                } ?: "Sin media"
                Text(
                    text = avgText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (sortedRatings.isEmpty()) {
                Text(
                    text = "Todavía ningún miembro del club ha puntuado este libro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sortedRatings.forEach { (uid, rawScore) ->
                        val member = membersByUid[uid]
                        val displayName = resolveMemberLabel(uid, currentUid, member)
                        val initials = member?.initials?.takeIf { it.isNotBlank() } ?: "HL"
                        val score = ClubDomainRules.normalizeHalfStarRating(rawScore)
                        val reviewNote = book.reviewNotesByUser[uid]?.trim().orEmpty()

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemberInitialsChip(initials = initials)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = String.format(Locale.getDefault(), "%.1f", score),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (reviewNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = reviewNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 34.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubMemberProgressBreakdownCard(
    book: BookUiModel,
    currentUid: String?,
    membersByUid: Map<String, ClubMemberDocument>
) {
    val sortedProgress = remember(book.progressByUser, membersByUid) {
        book.progressByUser.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Float>> { it.value.coerceIn(0f, 1f) }
                    .thenBy { membersByUid[it.key]?.displayName ?: it.key }
            )
    }

    HipatiaCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Progreso por miembro",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Moderación",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (sortedProgress.isEmpty()) {
                Text(
                    text = "Aún no hay progreso de lectura registrado por los miembros.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sortedProgress.forEach { (uid, rawFraction) ->
                        val fraction = rawFraction.coerceIn(0f, 1f)
                        val percent = (fraction * 100f).roundToInt()
                        val member = membersByUid[uid]
                        val displayName = resolveMemberLabel(uid, currentUid, member)
                        val initials = member?.initials?.takeIf { it.isNotBlank() } ?: "HL"

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemberInitialsChip(initials = initials)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberInitialsChip(initials: String) {
    Surface(
        modifier = Modifier.size(26.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initials.take(3),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

private fun resolveMemberLabel(
    uid: String,
    currentUid: String?,
    member: ClubMemberDocument?
): String {
    val baseName = member?.displayName?.takeIf { it.isNotBlank() }
        ?: "Lector (${uid.take(6)})"
    return if (!currentUid.isNullOrBlank() && uid == currentUid) {
        "$baseName (Tú)"
    } else {
        baseName
    }
}
