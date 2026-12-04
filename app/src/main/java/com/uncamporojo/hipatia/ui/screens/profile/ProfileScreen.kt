package com.uncamporojo.hipatia.ui.screens.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import com.canhub.cropper.CropImageView
import com.uncamporojo.hipatia.data.model.ClubMemberDocument
import com.uncamporojo.hipatia.domain.club.ClubDomainRules
import com.uncamporojo.hipatia.domain.library.BookListRules
import com.uncamporojo.hipatia.domain.profile.ProfileBadgeSpec
import com.uncamporojo.hipatia.domain.validation.AuthValidators
import com.uncamporojo.hipatia.ui.components.BookCoverThumbnail
import com.uncamporojo.hipatia.ui.components.BookListDeleteConfirmDialog
import com.uncamporojo.hipatia.ui.components.BookListEditorDialog
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.components.UserAvatar
import com.uncamporojo.hipatia.ui.components.hipatiaBadgeDrawableRes
import com.uncamporojo.hipatia.ui.mock.HipatiaMockData
import com.uncamporojo.hipatia.ui.model.BookListItemUiModel
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ClubUiActions
import com.uncamporojo.hipatia.ui.model.ShowcaseBookUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserBookRatingUiModel
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel
import com.uncamporojo.hipatia.ui.model.UserProfileUiModel
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode
import java.util.Locale

@Composable
fun ProfileScreen(
    user: UserProfileUiModel,
    clubMemberships: List<UserClubMembershipUiModel> = emptyList(),
    clubMembers: List<ClubMemberDocument> = emptyList(),
    userBookRatings: List<UserBookRatingUiModel> = emptyList(),
    userBookLists: List<UserBookListUiModel> = emptyList(),
    activeClubId: String? = null,
    clubActions: ClubUiActions = ClubUiActions(),
    onJoinOrCreateClubClick: () -> Unit = {},
    onOpenClubManagementClick: () -> Unit = {},
    onRatedBookClick: (UserBookRatingUiModel) -> Unit = {},
    onListBookClick: (BookListItemUiModel) -> Unit = {},
    profileBadges: List<ProfileBadgeSpec> = emptyList(),
    onOpenAchievementsClick: () -> Unit = {},
    isUploadingAvatar: Boolean = false,
    availableShowcaseCandidates: List<ShowcaseBookUiModel> = emptyList(),
    onShowcaseBookClick: (ShowcaseBookUiModel) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val resolvedActiveClubId = activeClubId ?: user.activeClubId
    val effectiveMemberships = remember(clubMemberships, user, resolvedActiveClubId) {
        if (clubMemberships.isNotEmpty()) {
            clubMemberships
        } else if (user.hasActiveClub && !resolvedActiveClubId.isNullOrBlank()) {
            listOf(
                UserClubMembershipUiModel(
                    clubId = resolvedActiveClubId,
                    clubName = user.clubName.orEmpty(),
                    inviteCode = user.clubInviteCode.orEmpty(),
                    role = user.clubRole ?: ClubRole.MEMBER
                )
            )
        } else {
            emptyList()
        }
    }

    val orderedBookLists = remember(userBookLists) {
        userBookLists.sortedByDescending {
            it.isDefaultFutureReads || it.id == BookListRules.DEFAULT_FUTURE_READS_ID
        }
    }

    var showCreateListDialog by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<UserBookListUiModel?>(null) }
    var deletingList by remember { mutableStateOf<UserBookListUiModel?>(null) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showEditShowcaseDialog by remember { mutableStateOf(false) }

    val isInspectionMode = LocalInspectionMode.current
    val launchAvatarPicker: () -> Unit = if (isInspectionMode) {
        { }
    } else {
        val cropLauncher = rememberLauncherForActivityResult(
            contract = CropImageContract(),
            onResult = { result ->
                if (result.isSuccessful) {
                    result.uriContent?.let { croppedUri ->
                        clubActions.onUploadAvatarUri(croppedUri.toString())
                    }
                }
            }
        )
        val photoPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
            onResult = { selectedUri: Uri? ->
                if (selectedUri != null) {
                    cropLauncher.launch(
                        CropImageContractOptions(
                            uri = selectedUri,
                            cropImageOptions = CropImageOptions(
                                cropShape = CropImageView.CropShape.OVAL,
                                fixAspectRatio = true,
                                aspectRatioX = 1,
                                aspectRatioY = 1
                            )
                        )
                    )
                }
            }
        )
        val action: () -> Unit = {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
        action
    }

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
                ReaderIdentityCard(
                    user = user,
                    isUploadingAvatar = isUploadingAvatar,
                    onChangePhotoClick = launchAvatarPicker,
                    onEditProfileClick = { showEditProfileDialog = true }
                )
            }

            item {
                ReadingStatsRow(user = user)
            }

            item {
                ShowcaseSection(
                    showcaseBooks = user.showcaseBooks,
                    canEdit = availableShowcaseCandidates.isNotEmpty() || user.showcaseBooks.isNotEmpty(),
                    onShowcaseBookClick = onShowcaseBookClick,
                    onEditShowcaseClick = { showEditShowcaseDialog = true }
                )
            }

            item {
                ProfileBadgesSection(
                    badges = profileBadges,
                    onOpenAchievementsClick = onOpenAchievementsClick
                )
            }

            item {
                ClubMembershipCard(
                    user = user,
                    clubMemberships = clubMemberships,
                    onSwitchClub = clubActions.onSwitchClub,
                    onJoinOrCreateClubClick = onJoinOrCreateClubClick,
                    onOpenClubManagementClick = onOpenClubManagementClick
                )
            }

            item {
                MyBookListsSectionHeader(
                    count = orderedBookLists.size,
                    onNewListClick = { showCreateListDialog = true }
                )
            }

            if (orderedBookLists.isEmpty()) {
                item {
                    EmptyBookListsCard(onNewListClick = { showCreateListDialog = true })
                }
            } else {
                items(orderedBookLists, key = { it.id }) { bookList ->
                    UserBookListCard(
                        bookList = bookList,
                        clubMemberships = effectiveMemberships,
                        onEditClick = { editingList = bookList },
                        onDeleteClick = { deletingList = bookList },
                        onListBookClick = onListBookClick
                    )
                }
            }

            item {
                MyBookRatingsSectionHeader(count = userBookRatings.size)
            }

            if (userBookRatings.isEmpty()) {
                item {
                    EmptyRatingsCard()
                }
            } else {
                items(userBookRatings, key = { it.ratingKey }) { rating ->
                    UserBookRatingRow(
                        rating = rating,
                        onClick = { onRatedBookClick(rating) }
                    )
                }
            }

            if (user.hasActiveClub && clubMembers.isNotEmpty()) {
                item {
                    Text(
                        text = "Miembros en ${user.clubName ?: "el club"} (${clubMembers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(clubMembers, key = { it.uid }) { member ->
                    ClubMemberRoleRow(
                        member = member,
                        onClick = { clubActions.onOpenPublicProfile(member.uid) }
                    )
                }
            }

            item {
                CloudSyncStatusCard()
            }
        }
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            initialDisplayName = user.name,
            initialHandle = user.handle,
            initialBio = user.bio,
            onDismiss = { showEditProfileDialog = false },
            onConfirm = { displayName, bio, handle ->
                clubActions.onUpdateProfile(displayName, bio, handle)
                showEditProfileDialog = false
            }
        )
    }

    if (showEditShowcaseDialog) {
        ShowcaseEditorDialog(
            candidates = availableShowcaseCandidates,
            initialSelection = user.showcaseBooks,
            onDismiss = { showEditShowcaseDialog = false },
            onConfirm = { selected ->
                clubActions.onUpdateShowcaseBooks(selected)
                showEditShowcaseDialog = false
            }
        )
    }

    if (showCreateListDialog) {
        BookListEditorDialog(
            title = "Nueva lista",
            confirmLabel = "Crear lista",
            initialName = "",
            initialDescription = "",
            initialVisibility = BookListVisibility.PRIVATE,
            initialSharedClubId = resolvedActiveClubId ?: effectiveMemberships.firstOrNull()?.clubId,
            clubMemberships = effectiveMemberships,
            onDismiss = { showCreateListDialog = false },
            onConfirm = { name, description, visibility, sharedClubId ->
                clubActions.onCreateBookList(name, description, visibility, sharedClubId)
                showCreateListDialog = false
            }
        )
    }

    editingList?.let { target ->
        BookListEditorDialog(
            title = "Editar lista",
            confirmLabel = "Guardar",
            initialName = target.name,
            initialDescription = target.description,
            initialVisibility = target.visibility,
            initialSharedClubId = target.sharedClubId ?: resolvedActiveClubId ?: effectiveMemberships.firstOrNull()?.clubId,
            clubMemberships = effectiveMemberships,
            onDismiss = { editingList = null },
            onConfirm = { name, description, visibility, sharedClubId ->
                clubActions.onUpdateBookList(target.id, name, description, visibility, sharedClubId)
                editingList = null
            }
        )
    }

    deletingList?.let { target ->
        BookListDeleteConfirmDialog(
            listName = target.name,
            onDismiss = { deletingList = null },
            onConfirm = {
                clubActions.onDeleteBookList(target.id)
                deletingList = null
            }
        )
    }
}

@Composable
private fun ReaderIdentityCard(
    user: UserProfileUiModel,
    isUploadingAvatar: Boolean,
    onChangePhotoClick: () -> Unit,
    onEditProfileClick: () -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier.clickable(enabled = !isUploadingAvatar, onClick = onChangePhotoClick)
            ) {
                UserAvatar(
                    photoUrl = user.photoUrl,
                    initials = user.initials,
                    size = 72.dp
                )
                Surface(
                    modifier = Modifier
                        .offset(x = 4.dp, y = 4.dp)
                        .zIndex(2f)
                        .size(28.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isUploadingAvatar) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = "Cambiar foto de perfil",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = user.name,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
            val formattedHandle = if (user.handle.startsWith("@")) user.handle else "@${user.handle}"
            Text(
                text = "$formattedHandle · ${user.email}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (user.bio.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = user.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            if (user.clubRole != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = user.clubRole.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onChangePhotoClick,
                    enabled = !isUploadingAvatar,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isUploadingAvatar) "Subiendo..." else "Cambiar foto",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onEditProfileClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Editar perfil",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ShowcaseSection(
    showcaseBooks: List<ShowcaseBookUiModel>,
    canEdit: Boolean,
    onShowcaseBookClick: (ShowcaseBookUiModel) -> Unit,
    onEditShowcaseClick: () -> Unit
) {
    val displayedBooks = remember(showcaseBooks) { showcaseBooks.take(4) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Escaparate (${displayedBooks.size}/4)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            TextButton(onClick = onEditShowcaseClick) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Editar escaparate")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (displayedBooks.isEmpty()) {
            HipatiaCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Destaca hasta 4 libros favoritos de tus valoraciones o listas para mostrarlos en tu perfil público.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canEdit) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(onClick = onEditShowcaseClick) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Editar escaparate")
                        }
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(displayedBooks, key = { "${it.ratingKey}_${it.bookId}" }) { book ->
                    HipatiaCard(
                        onClick = { onShowcaseBookClick(book) },
                        modifier = Modifier.width(112.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            BookCoverThumbnail(
                                coverUrl = book.coverUrl,
                                title = book.title,
                                pages = 0,
                                fileSizeLabel = "",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (book.author.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = book.author,
                                    style = MaterialTheme.typography.labelSmall,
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileBadgesSection(
    badges: List<ProfileBadgeSpec>,
    onOpenAchievementsClick: () -> Unit
) {
    val unlockedCount = remember(badges) { badges.count { it.unlocked } }
    val previewBadges = remember(badges) {
        badges.sortedByDescending { it.unlocked }.take(4)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (badges.isNotEmpty()) {
                    "Logros e insignias ($unlockedCount/${badges.size})"
                } else {
                    "Logros e insignias"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (badges.isNotEmpty()) {
                TextButton(onClick = onOpenAchievementsClick) {
                    Text("Ver todos")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (previewBadges.isEmpty()) {
            HipatiaCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tus insignias de lectura aparecerán aquí conforme completes libros, reseñas y actividades en tu club.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2,
                modifier = Modifier.fillMaxWidth()
            ) {
                previewBadges.forEach { badge ->
                    val containerColor = if (badge.unlocked) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    }
                    HipatiaCard(
                        selected = badge.unlocked,
                        containerColor = containerColor,
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (badge.unlocked) 1f else 0.72f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(hipatiaBadgeDrawableRes(badge.id)),
                                    contentDescription = if (badge.unlocked) "Desbloqueado" else "Bloqueado",
                                    tint = if (badge.unlocked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = badge.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                            Text(
                                text = badge.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingStatsRow(user: UserProfileUiModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HipatiaCard(
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = user.booksReadCount.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Libros leídos",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HipatiaCard(
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.Forum,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = user.thoughtsSharedCount.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "Pensamientos",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ClubMembershipCard(
    user: UserProfileUiModel,
    clubMemberships: List<UserClubMembershipUiModel>,
    onSwitchClub: (String) -> Unit,
    onJoinOrCreateClubClick: () -> Unit,
    onOpenClubManagementClick: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var copiedCode by remember { mutableStateOf(false) }
    val isPrivileged = user.clubRole == ClubRole.ADMIN || user.clubRole == ClubRole.SUPERVISOR

    val effectiveMemberships = remember(clubMemberships, user) {
        if (clubMemberships.isNotEmpty()) {
            clubMemberships
        } else if (user.hasActiveClub && !user.activeClubId.isNullOrBlank()) {
            listOf(
                UserClubMembershipUiModel(
                    clubId = user.activeClubId,
                    clubName = user.clubName.orEmpty(),
                    inviteCode = user.clubInviteCode.orEmpty(),
                    role = user.clubRole ?: ClubRole.MEMBER
                )
            )
        } else {
            emptyList()
        }
    }

    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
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
                    Column {
                        Text(
                            text = "Mis clubes",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = user.clubName ?: "Sin club activo",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (user.hasActiveClub) {
                    TextButton(onClick = onOpenClubManagementClick) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isPrivileged) "Gestionar" else "Detalles")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            if (effectiveMemberships.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    effectiveMemberships.forEach { membership ->
                        val isActive = membership.clubId == user.activeClubId
                        val initial = membership.clubName
                            .trim()
                            .firstOrNull()
                            ?.uppercaseChar()
                            ?.toString()
                            ?: "C"

                        HipatiaCard(
                            selected = isActive,
                            onClick = { onSwitchClub(membership.clubId) },
                            enabled = !isActive,
                            containerColor = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(40.dp),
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

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = membership.clubName.ifBlank { "Club de lectura" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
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
                                                contentDescription = "Club activo",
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

                if (user.hasActiveClub && !user.clubInviteCode.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Código de invitación del club activo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = user.clubInviteCode,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(user.clubInviteCode))
                                copiedCode = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedCode) "Copiado" else "Copiar")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onJoinOrCreateClubClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GroupAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Añadir club",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (user.hasActiveClub) {
                        Button(
                            onClick = onOpenClubManagementClick,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isPrivileged) "Gestionar" else "Detalles",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Aún no te has unido a ningún club de lectura. Puedes unirte con un código de invitación privada o fundar uno nuevo como Administrador.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onJoinOrCreateClubClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GroupAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unirse o crear un club")
                }
            }
        }
    }
}

@Composable
private fun MyBookListsSectionHeader(
    count: Int,
    onNewListClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Mis listas ($count)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        TextButton(onClick = onNewListClick) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Nueva lista")
        }
    }
}

@Composable
private fun EmptyBookListsCard(onNewListClick: () -> Unit) {
    HipatiaCard(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Todavía no tienes listas de lectura sincronizadas. Crea una lista personalizada o guarda libros en «Futuras lecturas».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onNewListClick) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Nueva lista")
            }
        }
    }
}

@Composable
private fun UserBookListCard(
    bookList: UserBookListUiModel,
    clubMemberships: List<UserClubMembershipUiModel>,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onListBookClick: (BookListItemUiModel) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val visibilityIcon = when (bookList.visibility) {
        BookListVisibility.PRIVATE -> Icons.Outlined.Lock
        BookListVisibility.CLUB -> Icons.Outlined.Groups
        BookListVisibility.PUBLIC -> Icons.Outlined.Public
    }
    val sharedClubName = remember(bookList.sharedClubId, clubMemberships) {
        bookList.sharedClubId?.let { id ->
            clubMemberships.firstOrNull { it.clubId == id }?.clubName?.takeIf { it.isNotBlank() }
        }
    }
    val itemCountLabel = if (bookList.items.size == 1) "1 libro" else "${bookList.items.size} libros"

    HipatiaCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (bookList.isDefaultFutureReads) {
                                Icons.Outlined.BookmarkBorder
                            } else {
                                visibilityIcon
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bookList.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val visibilitySuffix = if (bookList.visibility == BookListVisibility.CLUB && sharedClubName != null) {
                        "${bookList.visibility.label} ($sharedClubName)"
                    } else {
                        bookList.visibility.label
                    }
                    Text(
                        text = "$itemCountLabel · $visibilitySuffix",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Editar lista",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (BookListRules.canDeleteList(bookList.isDefaultFutureReads)) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Eliminar lista",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (bookList.items.isNotEmpty()) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (expanded) "Ocultar libros" else "Ver libros",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (bookList.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                Text(
                    text = bookList.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (expanded && bookList.items.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bookList.items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onListBookClick(item) }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BookCoverThumbnail(
                                coverUrl = item.coverUrl,
                                title = item.title,
                                pages = 0,
                                fileSizeLabel = "",
                                modifier = Modifier.size(width = 34.dp, height = 50.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.author.ifBlank { "Autor desconocido" },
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
    }
}

@Composable
private fun MyBookRatingsSectionHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Mis valoraciones ($count)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "0.5 – 5.0 ★",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun EmptyRatingsCard() {
    HipatiaCard(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Todavía no has puntuado ningún libro. Abre cualquier ficha del catálogo para guardar tu valoración.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun UserBookRatingRow(
    rating: UserBookRatingUiModel,
    onClick: () -> Unit
) {
    val normalized = ClubDomainRules.normalizeHalfStarRating(rating.rating)
    HipatiaCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverThumbnail(
                coverUrl = rating.coverUrl,
                title = rating.title,
                pages = 0,
                fileSizeLabel = "",
                modifier = Modifier.size(width = 44.dp, height = 64.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rating.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = rating.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (star in 1..5) {
                        val icon = when {
                            normalized >= star -> Icons.Filled.Star
                            normalized >= star - 0.5f -> Icons.AutoMirrored.Filled.StarHalf
                            else -> Icons.Outlined.StarOutline
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = String.format(Locale.getDefault(), "%.1f", normalized),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (rating.reviewNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = rating.reviewNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ClubMemberRoleRow(
    member: ClubMemberDocument,
    onClick: () -> Unit
) {
    val role = ClubRole.fromWireName(member.role) ?: ClubRole.MEMBER
    HipatiaCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                photoUrl = null,
                initials = member.initials.ifBlank { "HL" },
                size = 38.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "@${member.handle.removePrefix("@")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = role.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun EditProfileDialog(
    initialDisplayName: String,
    initialHandle: String,
    initialBio: String,
    onDismiss: () -> Unit,
    onConfirm: (displayName: String, bio: String, handle: String) -> Unit
) {
    var displayName by remember { mutableStateOf(initialDisplayName) }
    var handle by remember { mutableStateOf(AuthValidators.normalizeHandle(initialHandle)) }
    var bio by remember { mutableStateOf(initialBio.take(300)) }

    val cleanName = displayName.trim()
    val cleanHandle = AuthValidators.normalizeHandle(handle)
    val isHandleValid = AuthValidators.isValidHandle(cleanHandle)
    val canSubmit = cleanName.isNotBlank() && isHandleValid && bio.length <= 300

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar perfil") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { if (it.length <= 60) displayName = it },
                    label = { Text("Nombre visible") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = { raw ->
                        handle = raw.removePrefix("@").take(20)
                    },
                    label = { Text("Alias (@usuario)") },
                    prefix = { Text("@") },
                    singleLine = true,
                    isError = handle.isNotBlank() && !isHandleValid,
                    supportingText = {
                        Text(
                            text = if (handle.isNotBlank() && !isHandleValid) {
                                "Usa de 3 a 20 caracteres: letras minúsculas, números, punto o guion bajo."
                            } else {
                                "Será tu identificador público en el club."
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= 300) bio = it },
                    label = { Text("Descripción (bio)") },
                    maxLines = 4,
                    supportingText = { Text("${bio.length}/300") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = { onConfirm(cleanName, bio.trim(), cleanHandle) }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun ShowcaseEditorDialog(
    candidates: List<ShowcaseBookUiModel>,
    initialSelection: List<ShowcaseBookUiModel>,
    onDismiss: () -> Unit,
    onConfirm: (List<ShowcaseBookUiModel>) -> Unit
) {
    val selectedKeys = remember {
        mutableStateListOf<String>().apply {
            initialSelection.take(4).forEach { add("${it.ratingKey}_${it.bookId}") }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar escaparate (${selectedKeys.size}/4)") },
        text = {
            if (candidates.isEmpty()) {
                Text(
                    text = "Valora o guarda libros en tus listas primero para poder destacar hasta 4 títulos en tu escaparate.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Selecciona hasta 4 libros para mostrar en tu perfil:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(candidates, key = { "${it.ratingKey}_${it.bookId}" }) { book ->
                            val key = "${book.ratingKey}_${book.bookId}"
                            val isSelected = selectedKeys.contains(key)
                            val canSelectMore = selectedKeys.size < 4
                            val enabled = isSelected || canSelectMore

                            HipatiaCard(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        selectedKeys.remove(key)
                                    } else if (canSelectMore) {
                                        selectedKeys.add(key)
                                    }
                                },
                                enabled = enabled,
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BookCoverThumbnail(
                                        coverUrl = book.coverUrl,
                                        title = book.title,
                                        pages = 0,
                                        fileSizeLabel = "",
                                        modifier = Modifier.size(width = 36.dp, height = 52.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = book.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = book.author.ifBlank { "Autor desconocido" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Checkbox(
                                        checked = isSelected,
                                        enabled = enabled,
                                        onCheckedChange = { checked ->
                                            if (checked && canSelectMore && !isSelected) {
                                                selectedKeys.add(key)
                                            } else if (!checked) {
                                                selectedKeys.remove(key)
                                            }
                                        }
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
                onClick = {
                    val byKey = candidates.associateBy { "${it.ratingKey}_${it.bookId}" }
                    val selectedBooks = selectedKeys.mapNotNull { byKey[it] }.take(4)
                    onConfirm(selectedBooks)
                }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun CloudSyncStatusCard() {
    HipatiaCard(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Sincronización en tiempo real activa",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                Text(
                    text = "Tus clubes, valoraciones, progreso y rol se actualizan al instante.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        ProfileScreen(
            user = HipatiaMockData.currentUser.copy(
                activeClubId = "c1",
                clubName = "Círculo Alejandría",
                clubInviteCode = "HIP-415",
                clubRole = ClubRole.ADMIN
            ),
            clubMemberships = listOf(
                UserClubMembershipUiModel("c1", "Círculo Alejandría", "HIP-415", ClubRole.ADMIN),
                UserClubMembershipUiModel("c2", "Lectores Nocturnos", "HIP-202", ClubRole.MEMBER)
            ),
            userBookRatings = listOf(
                UserBookRatingUiModel(
                    ratingKey = "bk_1",
                    bookId = "b1",
                    title = "El nombre de la rosa",
                    author = "Umberto Eco",
                    rating = 4.5f
                )
            )
        )
    }
}
