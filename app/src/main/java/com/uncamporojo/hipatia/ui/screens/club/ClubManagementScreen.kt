package com.uncamporojo.hipatia.ui.screens.club

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.data.model.ClubDocument
import com.uncamporojo.hipatia.data.model.ClubMemberDocument
import com.uncamporojo.hipatia.domain.club.ClubCalendarUtils
import com.uncamporojo.hipatia.domain.club.ClubDomainRules
import com.uncamporojo.hipatia.domain.club.LeaveClubPolicy
import com.uncamporojo.hipatia.ui.components.BookCoverThumbnail
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.components.NoClubEmptyStateCard
import com.uncamporojo.hipatia.ui.components.UserAvatar
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ClubUiActions
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel
import com.uncamporojo.hipatia.ui.model.filterCatalogBooks
import com.uncamporojo.hipatia.ui.session.HipatiaSessionUiState
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode
import java.time.YearMonth
import kotlin.math.roundToInt

/**
 * Pantalla dedicada «Gestionar club» / «Detalles del club» con soporte multi-club, edición de metadatos,
 * gestión de código de invitación, Libro del Mes, administración de miembros/roles/propiedad
 * e historial de lecturas del club.
 */
@Composable
fun ClubManagementScreen(
    state: HipatiaSessionUiState,
    actions: ClubUiActions,
    onNavigateToLibrary: () -> Unit,
    onAddAnotherClubClick: () -> Unit,
    onBookClick: (BookUiModel) -> Unit,
    modifier: Modifier = Modifier,
    onShowMessage: (String) -> Unit = {}
) {
    val user = state.userProfile
    if (!user.hasActiveClub) {
        if (state.clubMemberships.isEmpty()) {
            NoClubEmptyStateCard(
                sectionTitle = "No tienes ningún club activo",
                sectionDescription = "Únete a un club de lectura con un código de invitación o funda uno nuevo.",
                onJoinOrCreateClubClick = onAddAnotherClubClick,
                modifier = modifier
            )
            return
        }
    }

    val context = LocalContext.current
    val club = state.activeClubDocument
    val actorUid = user.uid
    val actorRole = remember(state.clubMembers, actorUid, user.clubRole) {
        state.clubMembers.firstOrNull { it.uid == actorUid }?.let { ClubRole.fromWireName(it.role) }
            ?: user.clubRole
    }
    val ownerUid = club?.ownerUid.orEmpty()
    val isOwner = actorUid.isNotBlank() && ownerUid == actorUid
    val isAdmin = actorRole == ClubRole.ADMIN
    val isAdminOrSupervisor = actorRole == ClubRole.ADMIN || actorRole == ClubRole.SUPERVISOR
    val isSaving = state.isSavingClubAction

    val clubName = club?.name?.ifBlank { user.clubName.orEmpty() } ?: user.clubName.orEmpty()
    val clubDescription = club?.description.orEmpty()
    val inviteCode = club?.inviteCode?.ifBlank { user.clubInviteCode.orEmpty() } ?: user.clubInviteCode.orEmpty()
    val memberCount = (club?.memberCount ?: state.clubMembers.size).coerceAtLeast(state.clubMembers.size)
    val adminCount = remember(state.clubMembers) {
        state.clubMembers.count { ClubRole.fromWireName(it.role) == ClubRole.ADMIN }
    }
    val leavePolicy = remember(memberCount, actorRole, adminCount, isOwner) {
        ClubDomainRules.evaluateLeaveAction(
            memberCount = memberCount,
            currentRole = actorRole,
            adminCount = adminCount,
            isOwner = isOwner
        )
    }

    val sortedMembers = remember(state.clubMembers, ownerUid) {
        state.clubMembers.sortedWith(
            compareBy<ClubMemberDocument>(
                { it.uid != ownerUid },
                {
                    when (ClubRole.fromWireName(it.role)) {
                        ClubRole.ADMIN -> 0
                        ClubRole.SUPERVISOR -> 1
                        ClubRole.MEMBER, null -> 2
                    }
                },
                { it.displayName.lowercase() }
            )
        )
    }

    val availablePickerBooks = remember(
        state.downloadedBooks,
        state.catalogBooks,
        state.readBooks,
        state.bookOfTheMonth
    ) {
        val currentId = state.bookOfTheMonth?.id
        (state.downloadedBooks + state.catalogBooks + state.readBooks)
            .distinctBy { it.id }
            .filter { it.id != currentId }
    }

    var isEditMetadataOpen by rememberSaveable { mutableStateOf(false) }
    var isRotateCodeOpen by rememberSaveable { mutableStateOf(false) }
    var isBookPickerOpen by rememberSaveable { mutableStateOf(false) }
    var isChapterGoalDialogOpen by rememberSaveable { mutableStateOf(false) }
    var isMarkReadDialogOpen by rememberSaveable { mutableStateOf(false) }
    var pendingRemoveMember by remember { mutableStateOf<ClubMemberDocument?>(null) }
    var pendingTransferMember by remember { mutableStateOf<ClubMemberDocument?>(null) }
    var isLeaveConfirmOpen by rememberSaveable { mutableStateOf(false) }
    var isDeleteClubDialogOpen by rememberSaveable { mutableStateOf(false) }
    var isSuccessorNoticeOpen by rememberSaveable { mutableStateOf(false) }
    var isTransferAndLeaveOpen by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ClubSwitcherCard(
                    memberships = state.clubMemberships,
                    activeClubId = user.activeClubId,
                    isSaving = isSaving,
                    onSwitchClub = actions.onSwitchClub,
                    onAddAnotherClubClick = onAddAnotherClubClick
                )
            }

            if (user.hasActiveClub) {
                item {
                    ClubInfoCard(
                        clubName = clubName,
                        description = clubDescription,
                        inviteCode = inviteCode,
                        memberCount = memberCount,
                        actorRole = actorRole,
                        isOwner = isOwner,
                        isAdmin = isAdmin,
                        isAdminOrSupervisor = isAdminOrSupervisor,
                        isSaving = isSaving,
                        onEditClick = { isEditMetadataOpen = true },
                        onCopyInviteCode = {
                            if (inviteCode.isNotBlank()) {
                                copyTextToClipboard(context, "Código del club", inviteCode)
                                onShowMessage("Código copiado: $inviteCode")
                            }
                        },
                        onRotateCodeClick = { isRotateCodeOpen = true }
                    )
                }

                item {
                    BookOfTheMonthManagementCard(
                        book = state.bookOfTheMonth,
                        isAdminOrSupervisor = isAdminOrSupervisor,
                        isSaving = isSaving,
                        onBookClick = onBookClick,
                        onEditChapterGoalClick = { isChapterGoalDialogOpen = true },
                        onMarkAsReadClick = { isMarkReadDialogOpen = true },
                        onPickBookClick = { isBookPickerOpen = true },
                        onNavigateToLibrary = onNavigateToLibrary
                    )
                }

                item {
                    ClubMembersCard(
                        members = sortedMembers,
                        actorUid = actorUid,
                        actorRole = actorRole,
                        ownerUid = ownerUid,
                        leavePolicy = leavePolicy,
                        isSaving = isSaving,
                        onMemberClick = { member -> actions.onOpenPublicProfile(member.uid) },
                        onChangeRole = { targetUid, role ->
                            actions.onUpdateMemberRole(targetUid, role)
                        },
                        onRequestRemoveMember = { member -> pendingRemoveMember = member },
                        onRequestTransferOwnership = { member -> pendingTransferMember = member },
                        onLeaveButtonClick = {
                            when (leavePolicy) {
                                LeaveClubPolicy.ALLOW_LEAVE -> isLeaveConfirmOpen = true
                                LeaveClubPolicy.DELETE_LAST_MEMBER -> isDeleteClubDialogOpen = true
                                LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN -> isSuccessorNoticeOpen = true
                                LeaveClubPolicy.REQUIRE_TRANSFER_OWNERSHIP -> isTransferAndLeaveOpen = true
                            }
                        }
                    )
                }

                item {
                    ClubReadingHistoryCard(
                        readBooks = state.readBooks,
                        onBookClick = onBookClick
                    )
                }
            }
        }
    }

    if (isEditMetadataOpen) {
        EditClubMetadataDialog(
            initialName = clubName,
            initialDescription = clubDescription,
            canEditName = isAdmin,
            isSaving = isSaving,
            onDismiss = { isEditMetadataOpen = false },
            onConfirm = { newName, newDescription ->
                actions.onUpdateClubMetadata(
                    if (isAdmin) newName else null,
                    newDescription
                )
                isEditMetadataOpen = false
            }
        )
    }

    if (isRotateCodeOpen) {
        RotateInviteCodeDialog(
            currentCode = inviteCode,
            isSaving = isSaving,
            onDismiss = { isRotateCodeOpen = false },
            onConfirm = {
                actions.onRotateInviteCode()
                isRotateCodeOpen = false
            }
        )
    }

    if (isChapterGoalDialogOpen && state.bookOfTheMonth != null) {
        EditChapterGoalDialog(
            book = state.bookOfTheMonth,
            isSaving = isSaving,
            onDismiss = { isChapterGoalDialogOpen = false },
            onConfirm = { goal ->
                actions.onSetClubCurrentBook(state.bookOfTheMonth, goal, false)
                isChapterGoalDialogOpen = false
            }
        )
    }

    if (isMarkReadDialogOpen && state.bookOfTheMonth != null) {
        MarkBookAsReadDialog(
            book = state.bookOfTheMonth,
            isSaving = isSaving,
            onDismiss = { isMarkReadDialogOpen = false },
            onConfirm = { monthLabel ->
                actions.onMarkClubBookAsRead(state.bookOfTheMonth.id, monthLabel)
                isMarkReadDialogOpen = false
            }
        )
    }

    if (isBookPickerOpen) {
        PickClubCurrentBookDialog(
            books = availablePickerBooks,
            hasCurrentBook = state.bookOfTheMonth != null,
            isSaving = isSaving,
            onDismiss = { isBookPickerOpen = false },
            onNavigateToLibrary = {
                isBookPickerOpen = false
                onNavigateToLibrary()
            },
            onConfirmBook = { chosenBook, chapterGoal, markPreviousAsRead ->
                actions.onSetClubCurrentBook(chosenBook, chapterGoal, markPreviousAsRead)
                isBookPickerOpen = false
            }
        )
    }

    pendingRemoveMember?.let { member ->
        AlertDialog(
            onDismissRequest = { if (!isSaving) pendingRemoveMember = null },
            title = { Text("Expulsar miembro") },
            text = {
                Text(
                    "¿Seguro que quieres expulsar a ${member.displayName.ifBlank { member.handle }} del club? " +
                        "Perderá el acceso inmediato al contenido compartido."
                )
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        actions.onRemoveMember(member.uid)
                        pendingRemoveMember = null
                    }
                ) {
                    Text("Expulsar")
                }
            },
            dismissButton = {
                TextButton(enabled = !isSaving, onClick = { pendingRemoveMember = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    pendingTransferMember?.let { member ->
        AlertDialog(
            onDismissRequest = { if (!isSaving) pendingTransferMember = null },
            title = { Text("Transferir propiedad del club") },
            text = {
                Text(
                    "¿Quieres nombrar a ${member.displayName.ifBlank { member.handle }} como nuevo " +
                        "propietario fundador del club? Mantendrás tu rol de Administrador."
                )
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        actions.onTransferClubOwnership(member.uid)
                        pendingTransferMember = null
                    }
                ) {
                    Text("Transferir")
                }
            },
            dismissButton = {
                TextButton(enabled = !isSaving, onClick = { pendingTransferMember = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (isLeaveConfirmOpen) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) isLeaveConfirmOpen = false },
            title = { Text("Salir del club") },
            text = {
                Text(
                    "¿Seguro que quieres abandonar «$clubName»? Podrás volver a unirte más adelante si tienes un código de invitación válido."
                )
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        actions.onLeaveClub()
                        isLeaveConfirmOpen = false
                    }
                ) {
                    Text("Salir del club")
                }
            },
            dismissButton = {
                TextButton(enabled = !isSaving, onClick = { isLeaveConfirmOpen = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (isDeleteClubDialogOpen) {
        DeleteClubAsLastMemberDialog(
            clubName = clubName,
            isSaving = isSaving,
            onDismiss = { isDeleteClubDialogOpen = false },
            onConfirmDelete = {
                actions.onDeleteClubAsLastMember()
                isDeleteClubDialogOpen = false
            }
        )
    }

    if (isSuccessorNoticeOpen) {
        AlertDialog(
            onDismissRequest = { isSuccessorNoticeOpen = false },
            title = { Text("Nombra un Administrador sucesor") },
            text = {
                Text(
                    "Hay otros miembros en el club y eres el único Administrador. " +
                        "Antes de salir, usa el menú (⋮) de otro miembro para ascenderlo a Administrador."
                )
            },
            confirmButton = {
                Button(onClick = { isSuccessorNoticeOpen = false }) {
                    Text("Entendido")
                }
            }
        )
    }

    if (isTransferAndLeaveOpen) {
        val eligibleAdmins = remember(state.clubMembers, actorUid) {
            state.clubMembers.filter {
                it.uid != actorUid && ClubRole.fromWireName(it.role) == ClubRole.ADMIN
            }
        }
        TransferOwnershipAndLeaveDialog(
            clubName = clubName,
            eligibleAdmins = eligibleAdmins,
            isSaving = isSaving,
            onDismiss = { isTransferAndLeaveOpen = false },
            onConfirm = { successorUid ->
                actions.onTransferOwnershipAndLeaveClub(successorUid)
                isTransferAndLeaveOpen = false
            }
        )
    }
}

@Composable
private fun ClubSwitcherCard(
    memberships: List<UserClubMembershipUiModel>,
    activeClubId: String?,
    isSaving: Boolean,
    onSwitchClub: (String) -> Unit,
    onAddAnotherClubClick: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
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
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (memberships.isNotEmpty()) {
                            "Mis clubes (${memberships.size})"
                        } else {
                            "Mis clubes"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedButton(
                    onClick = onAddAnotherClubClick,
                    enabled = !isSaving,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (memberships.isEmpty()) "Unirse o crear un club" else "Añadir club")
                }
            }

            if (memberships.isNotEmpty()) {
                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                Text(
                    text = if (memberships.size > 1) {
                        "Selecciona el club activo para cambiar de muro, lecturas y calendario:"
                    } else {
                        "Tu club de lectura activo:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    memberships.forEach { membership ->
                        val isActive = membership.clubId == activeClubId
                        val initial = membership.clubName
                            .trim()
                            .firstOrNull()
                            ?.uppercaseChar()
                            ?.toString()
                            ?: "C"

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(enabled = !isActive && !isSaving) {
                                    onSwitchClub(membership.clubId)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(38.dp),
                                    shape = CircleShape,
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = initial,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActive) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = membership.clubName.ifBlank { "Club de lectura" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = membership.role.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                if (isActive) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Activo",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onSwitchClub(membership.clubId) },
                                        enabled = !isSaving,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(
                                            text = "Cambiar",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubInfoCard(
    clubName: String,
    description: String,
    inviteCode: String,
    memberCount: Int,
    actorRole: ClubRole?,
    isOwner: Boolean,
    isAdmin: Boolean,
    isAdminOrSupervisor: Boolean,
    isSaving: Boolean,
    onEditClick: () -> Unit,
    onCopyInviteCode: () -> Unit,
    onRotateCodeClick: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = clubName.ifBlank { "Club de lectura" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RolePill(label = actorRole?.label ?: "Miembro", emphasized = isAdminOrSupervisor)
                        if (isOwner) {
                            RolePill(label = "Fundador", emphasized = true)
                        }
                        RolePill(label = "$memberCount miembros", emphasized = false)
                    }
                }
                if (isAdminOrSupervisor) {
                    IconButton(onClick = onEditClick, enabled = !isSaving) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Editar información del club",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = description.ifBlank { "Sin descripción añadida todavía." },
                style = MaterialTheme.typography.bodyMedium,
                color = if (description.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Código de invitación",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = inviteCode.ifBlank { "—" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onCopyInviteCode,
                        enabled = inviteCode.isNotBlank()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copiar código de invitación",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (isAdmin) {
                        IconButton(
                            onClick = onRotateCodeClick,
                            enabled = !isSaving
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Regenerar código de invitación",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookOfTheMonthManagementCard(
    book: BookUiModel?,
    isAdminOrSupervisor: Boolean,
    isSaving: Boolean,
    onBookClick: (BookUiModel) -> Unit,
    onEditChapterGoalClick: () -> Unit,
    onMarkAsReadClick: () -> Unit,
    onPickBookClick: () -> Unit,
    onNavigateToLibrary: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Libro del Mes",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (book == null) {
                Text(
                    text = "Todavía no hay un Libro del Mes activo en este club.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isAdminOrSupervisor) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onPickBookClick, enabled = !isSaving) {
                            Text("Elegir libro")
                        }
                        OutlinedButton(onClick = onNavigateToLibrary) {
                            Text("Ir a Biblioteca")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBookClick(book) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BookCoverThumbnail(
                        coverUrl = book.coverUrl,
                        title = book.title,
                        pages = book.pages,
                        fileSizeLabel = book.fileSizeLabel,
                        modifier = Modifier.size(width = 64.dp, height = 92.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                        Text(
                            text = book.author,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (book.currentChapterGoal.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "Meta: ${book.currentChapterGoal}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { book.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val groupPct = (book.progressFraction.coerceIn(0f, 1f) * 100f).roundToInt()
                        Text(
                            text = "Progreso medio del grupo: $groupPct%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isAdminOrSupervisor) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEditChapterGoalClick,
                            enabled = !isSaving,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Meta", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onMarkAsReadClick,
                            enabled = !isSaving,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Leído", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickBookClick,
                            enabled = !isSaving,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cambiar libro", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(
                            onClick = onNavigateToLibrary,
                            enabled = !isSaving
                        ) {
                            Text("Ir a Biblioteca")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubMembersCard(
    members: List<ClubMemberDocument>,
    actorUid: String,
    actorRole: ClubRole?,
    ownerUid: String,
    leavePolicy: LeaveClubPolicy,
    isSaving: Boolean,
    onMemberClick: (ClubMemberDocument) -> Unit,
    onChangeRole: (targetUid: String, newRole: ClubRole) -> Unit,
    onRequestRemoveMember: (ClubMemberDocument) -> Unit,
    onRequestTransferOwnership: (ClubMemberDocument) -> Unit,
    onLeaveButtonClick: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Miembros y roles (${members.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
            Text(
                text = "Solo el Administrador puede cambiar roles. El fundador no puede ser degradado ni expulsado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            members.forEachIndexed { index, member ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                MemberRow(
                    member = member,
                    actorUid = actorUid,
                    actorRole = actorRole,
                    ownerUid = ownerUid,
                    isSaving = isSaving,
                    onClick = { onMemberClick(member) },
                    onChangeRole = { newRole -> onChangeRole(member.uid, newRole) },
                    onRemoveClick = { onRequestRemoveMember(member) },
                    onTransferOwnershipClick = { onRequestTransferOwnership(member) }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            val (leaveLabel, leaveIcon) = when (leavePolicy) {
                LeaveClubPolicy.DELETE_LAST_MEMBER -> "Eliminar club definitivamente" to Icons.Outlined.DeleteForever
                LeaveClubPolicy.REQUIRE_TRANSFER_OWNERSHIP -> "Transferir propiedad y salir" to Icons.Outlined.SwapHoriz
                LeaveClubPolicy.REQUIRE_SUCCESSOR_ADMIN,
                LeaveClubPolicy.ALLOW_LEAVE -> "Salir del club" to Icons.AutoMirrored.Outlined.ExitToApp
            }

            OutlinedButton(
                onClick = onLeaveButtonClick,
                enabled = !isSaving,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = leaveIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(leaveLabel)
            }
        }
    }
}

@Composable
private fun MemberRow(
    member: ClubMemberDocument,
    actorUid: String,
    actorRole: ClubRole?,
    ownerUid: String,
    isSaving: Boolean,
    onClick: () -> Unit,
    onChangeRole: (ClubRole) -> Unit,
    onRemoveClick: () -> Unit,
    onTransferOwnershipClick: () -> Unit
) {
    val memberRole = ClubRole.fromWireName(member.role) ?: ClubRole.MEMBER
    val isMemberOwner = member.uid == ownerUid && ownerUid.isNotBlank()
    val isSelf = member.uid == actorUid && actorUid.isNotBlank()
    val canManageRole = ClubDomainRules.canManageMemberRole(
        actorRole = actorRole,
        actorUid = actorUid,
        targetUid = member.uid,
        targetRole = memberRole,
        ownerUid = ownerUid
    )
    val canRemove = ClubDomainRules.canRemoveMember(
        actorRole = actorRole,
        actorUid = actorUid,
        targetUid = member.uid,
        targetRole = memberRole,
        ownerUid = ownerUid
    )
    val canTransfer = ClubDomainRules.canTransferOwnership(
        actorUid = actorUid,
        ownerUid = ownerUid,
        targetUid = member.uid,
        targetRole = memberRole
    )
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                photoUrl = null,
                initials = member.initials.ifBlank { "HL" },
                size = 40.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = member.displayName.ifBlank { "Lector" },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSelf) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "(Tú)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (member.handle.isNotBlank()) {
                    Text(
                        text = if (member.handle.startsWith("@")) member.handle else "@${member.handle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RolePill(
                        label = memberRole.label,
                        emphasized = memberRole != ClubRole.MEMBER
                    )
                    if (isMemberOwner) {
                        RolePill(label = "Fundador", emphasized = true)
                    }
                }
            }
        }

        if (canManageRole || canRemove || canTransfer) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    enabled = !isSaving
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "Acciones sobre ${member.displayName}"
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (canManageRole) {
                        ClubRole.entries
                            .filter { it != memberRole }
                            .forEach { targetRoleOption ->
                                DropdownMenuItem(
                                    text = { Text("Cambiar a ${targetRoleOption.label}") },
                                    onClick = {
                                        menuExpanded = false
                                        onChangeRole(targetRoleOption)
                                    }
                                )
                            }
                    }
                    if (canTransfer) {
                        DropdownMenuItem(
                            text = { Text("Transferir propiedad") },
                            onClick = {
                                menuExpanded = false
                                onTransferOwnershipClick()
                            }
                        )
                    }
                    if (canRemove) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Expulsar del club",
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRemoveClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubReadingHistoryCard(
    readBooks: List<BookUiModel>,
    onBookClick: (BookUiModel) -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Historial de lecturas (${readBooks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(
                modifier = Modifier.height(
                    if (readBooks.isEmpty()) HipatiaTextSpacing.titleToDescription else HipatiaTextSpacing.cardHeaderSpacing
                )
            )

            if (readBooks.isEmpty()) {
                Text(
                    text = "Aún no hay lecturas completadas en el historial del club.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                readBooks.forEachIndexed { index, book ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onBookClick(book) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BookCoverThumbnail(
                            coverUrl = book.coverUrl,
                            title = book.title,
                            pages = book.pages,
                            fileSizeLabel = book.fileSizeLabel,
                            modifier = Modifier.size(width = 44.dp, height = 64.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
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
                            if (!book.readMonthLabel.isNullOrBlank()) {
                                Text(
                                    text = book.readMonthLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = book.clubRating?.let { formatRatingOneDecimal(it) } ?: "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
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
private fun RolePill(
    label: String,
    emphasized: Boolean
) {
    Surface(
        shape = CircleShape,
        color = if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            color = if (emphasized) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun EditClubMetadataDialog(
    initialName: String,
    initialDescription: String,
    canEditName: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String) -> Unit
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var description by rememberSaveable(initialDescription) { mutableStateOf(initialDescription) }

    val isNameValid = !canEditName || name.trim().length in 3..100

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Editar información del club") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canEditName) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nombre del club") },
                        singleLine = true,
                        isError = !isNameValid,
                        supportingText = {
                            if (!isNameValid) Text("Entre 3 y 100 caracteres.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción del club") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isNameValid && !isSaving,
                onClick = { onConfirm(name.trim(), description.trim()) }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun RotateInviteCodeDialog(
    currentCode: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Regenerar código de invitación") },
        text = {
            Text(
                text = "Se generará un nuevo código de invitación y el anterior ($currentCode) caducará al instante.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = onConfirm
            ) {
                Text("Regenerar código")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun DeleteClubAsLastMemberDialog(
    clubName: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var confirmedIrreversible by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                if (step == 1) {
                    "Eliminar club definitivamente"
                } else {
                    "Confirmar eliminación definitiva"
                }
            )
        },
        text = {
            if (step == 1) {
                Text(
                    text = "Eres el único miembro restante en «$clubName». Si eliminas el club, se borrarán de forma irreversible todos sus libros, encuestas, pensamientos, comentarios y eventos del calendario, y su código de invitación quedará inactivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Esta acción eliminará «$clubName» de forma permanente y no se puede deshacer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = !isSaving) {
                                confirmedIrreversible = !confirmedIrreversible
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = confirmedIrreversible,
                            onCheckedChange = { confirmedIrreversible = it },
                            enabled = !isSaving
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Entiendo que el club y todos sus datos se borrarán de forma irreversible",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (step == 1) {
                Button(
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { step = 2 }
                ) {
                    Text("Continuar")
                }
            } else {
                Button(
                    enabled = confirmedIrreversible && !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = onConfirmDelete
                ) {
                    Text("Eliminar club definitivamente")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun EditChapterGoalDialog(
    book: BookUiModel,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var goal by rememberSaveable(book.id, book.currentChapterGoal) {
        mutableStateOf(book.currentChapterGoal)
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Meta de lectura") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Libro actual: ${book.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it },
                    label = { Text("Meta de capítulo o sección") },
                    placeholder = { Text("Ej. Capítulos 1–6 para el viernes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = { onConfirm(goal.trim()) }
            ) {
                Text("Actualizar meta")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun MarkBookAsReadDialog(
    book: BookUiModel,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (monthLabel: String) -> Unit
) {
    val defaultMonthLabel = remember { ClubCalendarUtils.buildMonthGrid(YearMonth.now()).title }
    var monthLabel by rememberSaveable(book.id) { mutableStateOf(defaultMonthLabel) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Marcar libro como leído") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "«${book.title}» pasará al historial de lecturas del club.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = monthLabel,
                    onValueChange = { monthLabel = it },
                    label = { Text("Mes de lectura") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = { onConfirm(monthLabel.trim().ifBlank { defaultMonthLabel }) }
            ) {
                Text("Confirmar")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun PickClubCurrentBookDialog(
    books: List<BookUiModel>,
    hasCurrentBook: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    onConfirmBook: (book: BookUiModel, chapterGoal: String, markPreviousAsRead: Boolean) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var chapterGoal by rememberSaveable { mutableStateOf("") }
    var markPreviousAsRead by rememberSaveable { mutableStateOf(hasCurrentBook) }

    val filteredBooks = remember(books, query) { filterCatalogBooks(books, query) }
    val selectedBook = remember(filteredBooks, books, selectedBookId) {
        books.firstOrNull { it.id == selectedBookId }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Elegir Libro del Mes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Filtrar Biblioteca / Catálogo") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (filteredBooks.isEmpty()) {
                    Text(
                        text = "No hay libros locales que coincidan. Puedes buscar y fijar cualquiera desde la pestaña Biblioteca.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onNavigateToLibrary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Explorar Biblioteca")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredBooks, key = { it.id }) { book ->
                            val isSelected = book.id == selectedBookId
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBookId = book.id }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedBookId = book.id }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = book.title,
                                            style = MaterialTheme.typography.labelLarge,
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

                OutlinedTextField(
                    value = chapterGoal,
                    onValueChange = { chapterGoal = it },
                    label = { Text("Meta inicial de capítulos (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (hasCurrentBook) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { markPreviousAsRead = !markPreviousAsRead },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = markPreviousAsRead,
                            onCheckedChange = { markPreviousAsRead = it }
                        )
                        Text(
                            text = "Guardar el libro actual en el historial como leído",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedBook != null && !isSaving,
                onClick = {
                    selectedBook?.let {
                        onConfirmBook(it, chapterGoal.trim(), markPreviousAsRead)
                    }
                }
            ) {
                Text("Fijar libro")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun TransferOwnershipAndLeaveDialog(
    clubName: String,
    eligibleAdmins: List<ClubMemberDocument>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (successorUid: String) -> Unit
) {
    var selectedUid by rememberSaveable { mutableStateOf(eligibleAdmins.firstOrNull()?.uid.orEmpty()) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Transferir propiedad y salir") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Como fundador de «$clubName», elige al Administrador que pasará a ser propietario del club antes de abandonarlo:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                eligibleAdmins.forEach { admin ->
                    val isSelected = selectedUid == admin.uid
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedUid = admin.uid }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { selectedUid = admin.uid }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = admin.displayName.ifBlank { "Administrador" },
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (admin.handle.isNotBlank()) {
                                Text(
                                    text = admin.handle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedUid.isNotBlank() && !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                onClick = { onConfirm(selectedUid) }
            ) {
                Text("Transferir y salir")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

private fun formatRatingOneDecimal(rating: Float): String {
    val rounded = (rating * 10f).roundToInt() / 10f
    return if (rounded % 1f == 0f) {
        "${rounded.toInt()}.0 ★"
    } else {
        "$rounded ★"
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Preview(showBackground = true)
@Composable
private fun ClubManagementScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        ClubManagementScreen(
            state = HipatiaSessionUiState(
                activeClubDocument = ClubDocument(
                    id = "club_1",
                    name = "Alejandría Nocturna",
                    description = "Lecturas de filosofía, ensayo y ficción especulativa.",
                    inviteCode = "HIPATIA-415-NILO",
                    ownerUid = "u1",
                    memberCount = 3
                ),
                clubMembers = listOf(
                    ClubMemberDocument(uid = "u1", displayName = "Elena", handle = "@elena", initials = "EL", role = "ADMIN"),
                    ClubMemberDocument(uid = "u2", displayName = "Marco", handle = "@marco", initials = "MA", role = "SUPERVISOR"),
                    ClubMemberDocument(uid = "u3", displayName = "Lucía", handle = "@lucia", initials = "LU", role = "MEMBER")
                )
            ),
            actions = ClubUiActions(),
            onNavigateToLibrary = {},
            onAddAnotherClubClick = {},
            onBookClick = {}
        )
    }
}
