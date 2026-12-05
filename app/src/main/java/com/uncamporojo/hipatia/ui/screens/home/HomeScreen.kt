package com.uncamporojo.hipatia.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.rememberDatePickerState
import com.uncamporojo.hipatia.data.catalog.SearchProviderId
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.domain.club.ClubCalendarUtils
import com.uncamporojo.hipatia.domain.club.ClubDomainRules
import com.uncamporojo.hipatia.domain.club.ProposalValidationResult
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.ui.components.BookCoverThumbnail
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.components.NoClubEmptyStateCard
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ClubUiActions
import com.uncamporojo.hipatia.ui.model.PollUiModel
import com.uncamporojo.hipatia.ui.model.ProgressDisplayMode
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel
import com.uncamporojo.hipatia.ui.model.filterCatalogBooks
import com.uncamporojo.hipatia.ui.model.formatReadingProgressBadge
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    hasActiveClub: Boolean,
    clubMemberships: List<UserClubMembershipUiModel> = emptyList(),
    activeClubName: String? = null,
    currentUserRole: ClubRole? = null,
    currentUid: String? = null,
    bookOfTheMonth: BookUiModel? = null,
    poll: PollUiModel? = null,
    events: List<ClubEventUiModel> = emptyList(),
    pollProposalSearchQuery: String = "",
    pollProposalSearchResults: List<BookUiModel> = emptyList(),
    isSearchingPollProposal: Boolean = false,
    knownBooksForProposal: List<BookUiModel> = emptyList(),
    clubActions: ClubUiActions = ClubUiActions(),
    activeClubId: String? = null,
    progressDisplayMode: ProgressDisplayMode = ProgressDisplayMode.PERCENTAGE,
    isOpeningReader: Boolean = false,
    isVotingPoll: Boolean = false,
    isSavingClubAction: Boolean = false,
    onOpenClubManagementClick: () -> Unit = {},
    onExploreCatalogClick: () -> Unit = {},
    onOpenCalendarClick: () -> Unit = {},
    onOpenCatalogForProposal: (() -> Unit)? = null,
    onOpenCatalogForCreatePoll: (() -> Unit)? = null,
    createPollTriggerNonce: Int = 0,
    pollDraftBooks: List<BookUiModel> = emptyList(),
    onRemovePollDraftBook: (String) -> Unit = {},
    onClearPollDraftBooks: () -> Unit = {},
    onBookClick: (BookUiModel) -> Unit = {},
    onOpenReaderClick: (BookUiModel) -> Unit = onBookClick,
    onUpdateManualProgressClick: (BookUiModel) -> Unit = {},
    onJoinOrCreateClubClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!hasActiveClub) {
        NoClubEmptyStateCard(
            sectionTitle = "Aún no tienes un club de lectura activo",
            sectionDescription = "Únete a un club con un código de invitación privada o funda el tuyo propio para ver el Libro del Mes, participar en las encuestas y seguir las próximas sesiones.",
            onJoinOrCreateClubClick = onJoinOrCreateClubClick,
            modifier = modifier
        )
        return
    }

    val isPrivileged = currentUserRole == ClubRole.ADMIN || currentUserRole == ClubRole.SUPERVISOR
    val today = LocalDate.now()
    val nextEvent = remember(events, today) {
        ClubCalendarUtils.findNextUpcomingEvent(
            events = events,
            today = today,
            yearMonthOf = { it.yearMonth },
            monthLabelOf = { it.monthLabel },
            dayOfMonthOf = { it.dayOfMonth }
        )
    }

    var showCreatePollDialog by rememberSaveable { mutableStateOf(false) }
    var showProposeBookDialog by rememberSaveable { mutableStateOf(false) }
    var showClosePollDialog by rememberSaveable { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(createPollTriggerNonce) {
        if (createPollTriggerNonce > 0) {
            showCreatePollDialog = true
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                ActiveClubHeaderCard(
                    activeClubName = activeClubName,
                    activeClubId = activeClubId,
                    currentUserRole = currentUserRole,
                    clubMemberships = clubMemberships,
                    isSavingClubAction = isSavingClubAction,
                    onSwitchClub = clubActions.onSwitchClub,
                    onOpenClubManagementClick = onOpenClubManagementClick
                )
            }

            item {
                BookOfTheMonthCard(
                    book = bookOfTheMonth,
                    isPrivileged = isPrivileged,
                    progressDisplayMode = progressDisplayMode,
                    isOpeningReader = isOpeningReader,
                    onBookDetailClick = { bookOfTheMonth?.let(onBookClick) },
                    onContinueReadingClick = { bookOfTheMonth?.let(onOpenReaderClick) },
                    onUpdateManualProgressClick = { bookOfTheMonth?.let(onUpdateManualProgressClick) },
                    onOpenClubManagementClick = onOpenClubManagementClick,
                    onExploreCatalogClick = onExploreCatalogClick
                )
            }

            item {
                ActivePollCard(
                    poll = poll,
                    currentUid = currentUid,
                    isPrivileged = isPrivileged,
                    isVotingPoll = isVotingPoll,
                    isSavingClubAction = isSavingClubAction,
                    onVoteOption = clubActions.onVotePollOption,
                    onInspectBookClick = onBookClick,
                    onOpenCreatePollDialog = { showCreatePollDialog = true },
                    onOpenProposeBookDialog = {
                        if (onOpenCatalogForProposal != null) {
                            onOpenCatalogForProposal()
                        } else {
                            showProposeBookDialog = true
                        }
                    },
                    onRemoveProposal = clubActions.onRemovePollProposal,
                    onOpenClosePollDialog = { showClosePollDialog = true },
                    onApplyWinnerAsCurrentBook = { clubActions.onClosePoll(true) }
                )
            }

            item {
                NextMeetingSummaryCard(
                    event = nextEvent,
                    onOpenCalendarClick = onOpenCalendarClick
                )
            }
        }
    }

    if (showCreatePollDialog) {
        CreatePollDialog(
            knownBooks = (pollDraftBooks + knownBooksForProposal).distinctBy { it.id },
            preselectedBooks = pollDraftBooks,
            searchQuery = pollProposalSearchQuery,
            searchResults = pollProposalSearchResults,
            isSearchingRemote = isSearchingPollProposal,
            isSaving = isSavingClubAction,
            onSearchCatalog = clubActions.onSearchBooksForPollWithFilters,
            onOpenCatalogPicker = onOpenCatalogForCreatePoll?.let { openCatalog ->
                {
                    showCreatePollDialog = false
                    openCatalog()
                }
            },
            onConfirm = { title, deadline, deadlineDateIso, initialBooks ->
                clubActions.onCreatePoll(title, deadline, deadlineDateIso, initialBooks)
                onClearPollDraftBooks()
                showCreatePollDialog = false
            },
            onDismiss = { showCreatePollDialog = false }
        )
    }

    if (showProposeBookDialog && poll != null && poll.isOpen) {
        ProposeBookDialog(
            poll = poll,
            currentUid = currentUid.orEmpty(),
            knownBooks = knownBooksForProposal,
            searchQuery = pollProposalSearchQuery,
            searchResults = pollProposalSearchResults,
            isSearchingRemote = isSearchingPollProposal,
            isSaving = isSavingClubAction,
            onSearchCatalog = clubActions.onSearchBooksForPollWithFilters,
            onProposeBook = { selectedBook ->
                clubActions.onProposeBookToPoll(selectedBook)
                clubActions.onClearPollProposalSearch()
                showProposeBookDialog = false
            },
            onDismiss = {
                clubActions.onClearPollProposalSearch()
                showProposeBookDialog = false
            }
        )
    }

    if (showClosePollDialog && poll != null && poll.isOpen) {
        val winnerOption = poll.options.maxByOrNull { it.votes }
        AlertDialog(
            onDismissRequest = { showClosePollDialog = false },
            title = { Text("Cerrar encuesta") },
            text = {
                if (winnerOption != null) {
                    Text(
                        "El libro más votado en «${poll.title}» es «${winnerOption.book.title}» " +
                            "(${winnerOption.votes} votos). ¿Quieres fijarlo automáticamente como el Libro del Mes?"
                    )
                } else {
                    Text("La encuesta «${poll.title}» todavía no tiene opciones. ¿Deseas cerrarla?")
                }
            },
            confirmButton = {
                if (winnerOption != null) {
                    Button(
                        enabled = !isSavingClubAction,
                        onClick = {
                            showClosePollDialog = false
                            clubActions.onClosePoll(true)
                        }
                    ) {
                        Text("Cerrar y fijar ganador")
                    }
                } else {
                    Button(
                        enabled = !isSavingClubAction,
                        onClick = {
                            showClosePollDialog = false
                            clubActions.onClosePoll(false)
                        }
                    ) {
                        Text("Cerrar encuesta")
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (winnerOption != null) {
                        TextButton(
                            enabled = !isSavingClubAction,
                            onClick = {
                                showClosePollDialog = false
                                clubActions.onClosePoll(false)
                            }
                        ) {
                            Text("Solo cerrar")
                        }
                    }
                    TextButton(onClick = { showClosePollDialog = false }) {
                        Text("Cancelar")
                    }
                }
            }
        )
    }
}

@Composable
private fun ActiveClubHeaderCard(
    activeClubName: String?,
    activeClubId: String?,
    currentUserRole: ClubRole?,
    clubMemberships: List<UserClubMembershipUiModel>,
    isSavingClubAction: Boolean,
    onSwitchClub: (String) -> Unit,
    onOpenClubManagementClick: () -> Unit
) {
    HipatiaCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeClubName?.takeIf { it.isNotBlank() } ?: "Club de lectura",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentUserRole != null) {
                            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                            Text(
                                text = "Tu rol: ${currentUserRole.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val canManageClub = currentUserRole == ClubRole.ADMIN || currentUserRole == ClubRole.SUPERVISOR
                AssistChip(
                    onClick = onOpenClubManagementClick,
                    label = { Text(if (canManageClub) "Gestionar" else "Detalles") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            if (clubMemberships.size > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Cambiar de club activo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(clubMemberships, key = { it.clubId }) { membership ->
                        val isSelected = if (!activeClubId.isNullOrBlank()) {
                            membership.clubId == activeClubId
                        } else {
                            membership.clubName == activeClubName
                        }
                        FilterChip(
                            selected = isSelected,
                            enabled = !isSavingClubAction,
                            onClick = {
                                if (!isSelected) {
                                    onSwitchClub(membership.clubId)
                                }
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            label = {
                                Text(
                                    text = "${membership.clubName} (${membership.role.label})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookOfTheMonthCard(
    book: BookUiModel?,
    isPrivileged: Boolean,
    progressDisplayMode: ProgressDisplayMode,
    isOpeningReader: Boolean,
    onBookDetailClick: () -> Unit,
    onContinueReadingClick: () -> Unit,
    onUpdateManualProgressClick: () -> Unit,
    onOpenClubManagementClick: () -> Unit,
    onExploreCatalogClick: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            if (book == null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Libro del Mes",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Aún no hay Libro del Mes",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                Text(
                    text = if (isPrivileged) {
                        "Elige un libro desde el catálogo o la gestión del club, o abre una encuesta para que los miembros voten."
                    } else {
                        "Cuando la administración del club seleccione la lectura actual aparecerá aquí."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (isPrivileged) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenClubManagementClick,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Elegir Libro del Mes",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onExploreCatalogClick,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Biblioteca",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onExploreCatalogClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Explorar catálogo")
                    }
                }
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = book.readMonthLabel?.takeIf { it.isNotBlank() } ?: "Libro elegido del mes",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                if (book.isDownloaded) {
                    Text(
                        text = "Disponible offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.Top) {
                BookCoverThumbnail(
                    coverUrl = book.coverUrl,
                    title = book.title,
                    pages = book.pages,
                    fileSizeLabel = book.fileSizeLabel,
                    modifier = Modifier
                        .size(width = 86.dp, height = 124.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = !isOpeningReader, onClick = onBookDetailClick)
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = book.genre,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (book.currentChapterGoal.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = book.currentChapterGoal,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val formattedPersonalProgress = formatReadingProgressBadge(
                progressFraction = book.personalProgressFraction,
                totalPages = book.pages,
                mode = progressDisplayMode,
                includeRemaining = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tu progreso personal",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formattedPersonalProgress,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            LinearProgressIndicator(
                progress = { book.personalProgressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaterialTheme.shapes.extraSmall),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onUpdateManualProgressClick) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Registrar pág.",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val collectivePercent = (book.progressFraction.coerceIn(0f, 1f) * 100).roundToInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Progreso medio del grupo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$collectivePercent%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            LinearProgressIndicator(
                progress = { book.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaterialTheme.shapes.extraSmall),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBookDetailClick,
                    enabled = !isOpeningReader,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ficha y descarga",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onContinueReadingClick,
                    enabled = !isOpeningReader,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isOpeningReader) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Abriendo…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoStories,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Continuar lectura",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePollCard(
    poll: PollUiModel?,
    currentUid: String?,
    isPrivileged: Boolean,
    isVotingPoll: Boolean,
    isSavingClubAction: Boolean,
    onVoteOption: (String) -> Unit,
    onInspectBookClick: (BookUiModel) -> Unit,
    onOpenCreatePollDialog: () -> Unit,
    onOpenProposeBookDialog: () -> Unit,
    onRemoveProposal: (String) -> Unit,
    onOpenClosePollDialog: () -> Unit,
    onApplyWinnerAsCurrentBook: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            if (poll == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.HowToVote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Encuesta del club",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "No hay ninguna votación activa en este momento.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isPrivileged) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onOpenCreatePollDialog,
                        enabled = !isSavingClubAction,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Crear encuesta")
                    }
                }
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HowToVote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = poll.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (poll.deadlineLabel.isNotBlank()) {
                            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                            Text(
                                text = poll.deadlineLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = if (poll.isOpen) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = if (poll.isOpen) "Abierta" else "Cerrada",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (poll.isOpen) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (poll.options.isEmpty()) {
                Text(
                    text = "Todavía no hay candidatos propuestos. ¡Propón un libro para iniciar la votación!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (poll.isOpen) {
                Text(
                    text = "Tus votos: ${poll.selectedOptionIds.size}/${ClubDomainRules.MAX_VOTES_PER_USER} · Máx. 1 en propuesta propia (toca un voto para retirarlo)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                poll.options.forEach { option ->
                    val isSelected = option.id in poll.selectedOptionIds
                    val percentage = poll.percentageFor(option.id)
                    val isOwnProposal = !currentUid.isNullOrBlank() && option.proposedByUid == currentUid
                    val canRemoveOwn = poll.isOpen && isOwnProposal && option.votes == 0

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = poll.isOpen && !isVotingPoll) {
                                onVoteOption(option.id)
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (isSelected) {
                                        Icons.Outlined.CheckCircle
                                    } else {
                                        Icons.Outlined.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.book.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                                    val pagesPart = if (option.book.pages > 0) " · ${option.book.pages} págs." else ""
                                    Text(
                                        text = "${option.book.author}$pagesPart",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "$percentage% (${option.votes})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LinearProgressIndicator(
                                progress = { percentage / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(MaterialTheme.shapes.extraSmall),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                },
                                trackColor = MaterialTheme.colorScheme.surface
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isOwnProposal) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = "Tu propuesta",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (canRemoveOwn) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        TextButton(
                                            enabled = !isSavingClubAction,
                                            onClick = { onRemoveProposal(option.id) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Retirar",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                TextButton(
                                    onClick = { onInspectBookClick(option.book) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Ver ficha en catálogo →",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (poll.isOpen || isPrivileged) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (poll.isOpen) {
                val proposalsUsed = poll.proposalsUsedByCurrentUser
                val canProposeMore = proposalsUsed < ClubDomainRules.MAX_PROPOSALS_PER_USER
                OutlinedButton(
                    onClick = onOpenProposeBookDialog,
                    enabled = canProposeMore && !isSavingClubAction,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Proponer libro ($proposalsUsed/${ClubDomainRules.MAX_PROPOSALS_PER_USER})")
                }
            }

            if (isPrivileged) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (poll.isOpen) {
                        Button(
                            onClick = onOpenClosePollDialog,
                            enabled = !isSavingClubAction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Cerrar encuesta",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (poll.options.isNotEmpty()) {
                        Button(
                            onClick = onApplyWinnerAsCurrentBook,
                            enabled = !isSavingClubAction,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Aplicar ganador como Libro del Mes",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenCreatePollDialog,
                        enabled = !isSavingClubAction,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Crear encuesta",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private val POLL_SEARCH_LANGUAGES = listOf("Todos", "Español", "Inglés")
private val POLL_SEARCH_PROVIDERS = listOf(
    SearchProviderId.AUTO to "Auto",
    SearchProviderId.ANNAS_ARCHIVE to "Anna's",
    SearchProviderId.ZLIBRARY to "Z-Lib",
    SearchProviderId.LIBGEN to "LibGen",
    SearchProviderId.WELIB to "WeLib"
)

@Composable
private fun PollBookSearchControls(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedLanguage: String,
    onLanguageChange: (String) -> Unit,
    selectedProvider: SearchProviderId,
    onProviderChange: (SearchProviderId) -> Unit,
    isSearchingRemote: Boolean,
    onSearchCatalog: (query: String, provider: SearchProviderId, language: String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Buscar por título, autor o género") },
            singleLine = true,
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Limpiar")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    if (query.trim().length >= 2) {
                        onSearchCatalog(query.trim(), selectedProvider, selectedLanguage)
                    }
                }
            ),
            modifier = Modifier.fillMaxWidth()
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(POLL_SEARCH_LANGUAGES) { lang ->
                FilterChip(
                    selected = selectedLanguage == lang,
                    onClick = {
                        onLanguageChange(lang)
                        if (query.trim().length >= 2) {
                            onSearchCatalog(query.trim(), selectedProvider, lang)
                        }
                    },
                    label = { Text(lang, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(POLL_SEARCH_PROVIDERS) { (providerId, label) ->
                FilterChip(
                    selected = selectedProvider == providerId,
                    onClick = {
                        onProviderChange(providerId)
                        if (query.trim().length >= 2) {
                            onSearchCatalog(query.trim(), providerId, selectedLanguage)
                        }
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        OutlinedButton(
            onClick = { onSearchCatalog(query.trim(), selectedProvider, selectedLanguage) },
            enabled = query.trim().length >= 2 && !isSearchingRemote,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isSearchingRemote) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Buscando en Biblioteca…")
            } else {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buscar en catálogo de Biblioteca")
            }
        }
    }
}

@Composable
private fun ProposeBookDialog(
    poll: PollUiModel,
    currentUid: String,
    knownBooks: List<BookUiModel>,
    searchQuery: String,
    searchResults: List<BookUiModel>,
    isSearchingRemote: Boolean,
    isSaving: Boolean,
    onSearchCatalog: (query: String, provider: SearchProviderId, language: String) -> Unit,
    onProposeBook: (BookUiModel) -> Unit,
    onDismiss: () -> Unit
) {
    var localQuery by rememberSaveable(poll.id) { mutableStateOf(searchQuery) }
    var selectedLanguage by rememberSaveable(poll.id) { mutableStateOf("Todos") }
    var selectedProvider by rememberSaveable(poll.id) { mutableStateOf(SearchProviderId.AUTO) }
    val filteredKnownBooks = remember(knownBooks, localQuery, selectedLanguage) {
        filterCatalogBooks(knownBooks, localQuery)
            .distinctBy { it.id }
            .let { list ->
                if (selectedLanguage == "Todos") list
                else list.filter { it.languageLabel.equals(selectedLanguage, ignoreCase = true) }
            }
    }
    val knownKeys = remember(filteredKnownBooks) {
        filteredKnownBooks.map { BookRatingKey.from(it.md5Hash, it.title, it.author) }.toSet()
    }
    val remoteExtraResults = remember(searchResults, knownKeys) {
        searchResults.filterNot {
            BookRatingKey.from(it.md5Hash, it.title, it.author) in knownKeys
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Proponer libro") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Busca en el catálogo de Biblioteca o elige un libro guardado (${poll.proposalsUsedByCurrentUser}/${ClubDomainRules.MAX_PROPOSALS_PER_USER} propuestas usadas).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                PollBookSearchControls(
                    query = localQuery,
                    onQueryChange = { localQuery = it },
                    selectedLanguage = selectedLanguage,
                    onLanguageChange = { selectedLanguage = it },
                    selectedProvider = selectedProvider,
                    onProviderChange = { selectedProvider = it },
                    isSearchingRemote = isSearchingRemote,
                    onSearchCatalog = onSearchCatalog
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredKnownBooks.isNotEmpty()) {
                        item {
                            Text(
                                text = "Biblioteca y club",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(filteredKnownBooks, key = { "local_${it.id}" }) { book ->
                            ProposalCandidateRow(
                                book = book,
                                poll = poll,
                                currentUid = currentUid,
                                isSaving = isSaving,
                                onSelect = { onProposeBook(book) }
                            )
                        }
                    }

                    if (remoteExtraResults.isNotEmpty()) {
                        item {
                            Text(
                                text = "Resultados del catálogo",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        items(remoteExtraResults, key = { "remote_${it.id}" }) { book ->
                            ProposalCandidateRow(
                                book = book,
                                poll = poll,
                                currentUid = currentUid,
                                isSaving = isSaving,
                                onSelect = { onProposeBook(book) }
                            )
                        }
                    }

                    if (filteredKnownBooks.isEmpty() && remoteExtraResults.isEmpty() && !isSearchingRemote) {
                        item {
                            Text(
                                text = if (localQuery.isBlank()) {
                                    "No hay libros guardados todavía. Escribe al menos 2 letras y pulsa «Buscar en catálogo remoto»."
                                } else {
                                    "Sin coincidencias locales. Pulsa «Buscar en catálogo remoto» para encontrar «${localQuery.trim()}»."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun ProposalCandidateRow(
    book: BookUiModel,
    poll: PollUiModel,
    currentUid: String,
    isSaving: Boolean,
    onSelect: () -> Unit
) {
    val validation = remember(poll.options, poll.isOpen, currentUid, book.md5Hash, book.title, book.author) {
        val candidateKey = BookRatingKey.from(book.md5Hash, book.title, book.author)
        ClubDomainRules.canProposeBook(
            existingOptions = poll.options,
            currentUid = currentUid,
            candidateRatingKey = candidateKey,
            isPollOpen = poll.isOpen,
            ratingKeyOf = { option ->
                option.ratingKey.ifBlank {
                    BookRatingKey.from(option.book.md5Hash, option.book.title, option.book.author)
                }
            },
            proposedByUidOf = { it.proposedByUid }
        )
    }

    val statusHint = when (validation) {
        ProposalValidationResult.ALLOWED -> null
        ProposalValidationResult.DUPLICATE_BOOK -> "Ya propuesto"
        ProposalValidationResult.MAX_PROPOSALS_REACHED -> "Límite 2/2"
        ProposalValidationResult.POLL_CLOSED -> "Cerrada"
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = validation == ProposalValidationResult.ALLOWED && !isSaving) {
                onSelect()
            }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (statusHint != null) {
                Text(
                    text = statusHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Text(
                    text = "Proponer",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePollDialog(
    knownBooks: List<BookUiModel>,
    preselectedBooks: List<BookUiModel> = emptyList(),
    searchQuery: String,
    searchResults: List<BookUiModel>,
    isSearchingRemote: Boolean,
    isSaving: Boolean,
    onSearchCatalog: (query: String, provider: SearchProviderId, language: String) -> Unit,
    onOpenCatalogPicker: (() -> Unit)? = null,
    onConfirm: (title: String, deadlineLabel: String, deadlineDateIso: String?, initialBooks: List<BookUiModel>) -> Unit,
    onDismiss: () -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var selectedDeadlineIso by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var bookFilter by rememberSaveable { mutableStateOf(searchQuery) }
    var selectedLanguage by rememberSaveable { mutableStateOf("Todos") }
    var selectedProvider by rememberSaveable { mutableStateOf(SearchProviderId.AUTO) }
    val selectedBooksMap = remember(preselectedBooks) {
        androidx.compose.runtime.mutableStateMapOf<String, BookUiModel>().apply {
            preselectedBooks.take(20).forEach { put(it.id, it) }
        }
    }

    val selectedDate = remember(selectedDeadlineIso) {
        selectedDeadlineIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    val deadlineLabel = remember(selectedDate) {
        selectedDate?.let { date ->
            val formatter = java.time.format.DateTimeFormatter.ofPattern(
                "d MMM yyyy",
                java.util.Locale.forLanguageTag("es-ES")
            )
            "Cierra el ${date.format(formatter)}"
        }.orEmpty()
    }

    val filteredKnownBooks = remember(knownBooks, bookFilter, selectedLanguage) {
        filterCatalogBooks(knownBooks.distinctBy { it.id }, bookFilter).let { list ->
            if (selectedLanguage == "Todos") list
            else list.filter { it.languageLabel.equals(selectedLanguage, ignoreCase = true) }
        }
    }
    val knownIds = remember(filteredKnownBooks) { filteredKnownBooks.map { it.id }.toSet() }
    val availableBooks = remember(filteredKnownBooks, searchResults, knownIds) {
        filteredKnownBooks + searchResults.filterNot { it.id in knownIds }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva encuesta del club") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título de la encuesta") },
                    placeholder = { Text("Ej. Lectura de diciembre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = deadlineLabel.ifBlank { "Fecha límite (opcional)" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (selectedDeadlineIso != null) {
                        IconButton(onClick = { selectedDeadlineIso = null }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Quitar fecha límite"
                            )
                        }
                    }
                }
                if (selectedDeadlineIso != null) {
                    Text(
                        text = "Se sincronizará con el calendario del club y avisará 24 h antes y el mismo día.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = "Libros iniciales (${selectedBooksMap.size} seleccionados, opcional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (onOpenCatalogPicker != null) {
                    OutlinedButton(
                        onClick = onOpenCatalogPicker,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Elegir ediciones desde Catálogo")
                    }
                }

                PollBookSearchControls(
                    query = bookFilter,
                    onQueryChange = { bookFilter = it },
                    selectedLanguage = selectedLanguage,
                    onLanguageChange = { selectedLanguage = it },
                    selectedProvider = selectedProvider,
                    onProviderChange = { selectedProvider = it },
                    isSearchingRemote = isSearchingRemote,
                    onSearchCatalog = onSearchCatalog
                )

                if (availableBooks.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(availableBooks, key = { it.id }) { book ->
                            val isChecked = selectedBooksMap.containsKey(book.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .clickable {
                                        if (isChecked) {
                                            selectedBooksMap.remove(book.id)
                                        } else if (selectedBooksMap.size < 20) {
                                            selectedBooksMap[book.id] = book
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        if (checked && !isChecked && selectedBooksMap.size < 20) {
                                            selectedBooksMap[book.id] = book
                                        } else if (!checked) {
                                            selectedBooksMap.remove(book.id)
                                        }
                                    }
                                )
                                BookCoverThumbnail(
                                    coverUrl = book.coverUrl,
                                    title = book.title,
                                    pages = book.pages,
                                    fileSizeLabel = book.fileSizeLabel,
                                    modifier = Modifier.size(32.dp, 46.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = book.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = book.author,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty() && !isSaving,
                onClick = {
                    onConfirm(
                        title.trim(),
                        deadlineLabel,
                        selectedDeadlineIso,
                        selectedBooksMap.values.toList()
                    )
                }
            ) {
                Text("Publicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )

    if (showDatePicker) {
        val initialMillis = (selectedDate ?: LocalDate.now().plusDays(7))
            .atStartOfDay(java.time.ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = java.time.Instant.ofEpochMilli(millis)
                                .atZone(java.time.ZoneOffset.UTC)
                                .toLocalDate()
                            selectedDeadlineIso = picked.toString()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun NextMeetingSummaryCard(
    event: ClubEventUiModel?,
    onOpenCalendarClick: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            if (event == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Próxima cita del club",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sin sesiones programadas todavía",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                        Text(
                            text = "Consulta el calendario cuando el club programe la siguiente tertulia.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onOpenCalendarClick) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Calendario")
                    }
                }
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(54.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = event.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = event.monthLabel.take(3).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Próxima cita del club",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = event.timeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = event.categoryLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                TextButton(onClick = onOpenCalendarClick) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Ir al calendario")
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        HomeScreen(
            hasActiveClub = true,
            activeClubName = "Círculo Alejandría",
            currentUserRole = ClubRole.ADMIN,
            currentUid = "uid_1",
            clubMemberships = listOf(
                UserClubMembershipUiModel("c1", "Círculo Alejandría", "HIP-1", ClubRole.ADMIN),
                UserClubMembershipUiModel("c2", "Lectores Nocturnos", "HIP-2", ClubRole.MEMBER)
            ),
            bookOfTheMonth = BookUiModel(
                id = "preview_book",
                title = "El nombre de la rosa",
                author = "Umberto Eco",
                genre = "Novela histórica",
                synopsis = "Un misterio en una abadía medieval.",
                pages = 592,
                personalProgressFraction = 0.42f,
                progressFraction = 0.55f
            ),
            poll = PollUiModel(
                id = "preview_poll",
                title = "Próxima lectura",
                deadlineLabel = "Cierra el domingo",
                options = emptyList()
            ),
            events = listOf(
                ClubEventUiModel(
                    id = "preview_evt",
                    dayOfMonth = 24,
                    monthLabel = "Diciembre",
                    yearMonth = "2026-12",
                    title = "Tertulia mensual",
                    description = "Debate de cierre",
                    timeLabel = "19:30 h",
                    categoryLabel = "Debate"
                )
            )
        )
    }
}
