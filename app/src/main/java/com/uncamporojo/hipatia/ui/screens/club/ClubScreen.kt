package com.uncamporojo.hipatia.ui.screens.club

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.components.HipatiaModalSheet
import com.uncamporojo.hipatia.ui.components.NoClubEmptyStateCard
import com.uncamporojo.hipatia.ui.mock.HipatiaMockData
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ClubUiActions
import com.uncamporojo.hipatia.ui.model.ThoughtCommentUiModel
import com.uncamporojo.hipatia.ui.model.ThoughtPostUiModel
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode

private val THOUGHT_FILTERS = listOf("Todos", "Capítulos", "Citas", "Debates")
private val THOUGHT_CATEGORIES = listOf("Capítulos", "Citas", "Debates")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClubScreen(
    hasActiveClub: Boolean,
    thoughts: List<ThoughtPostUiModel>,
    currentUid: String = "",
    currentUserRole: ClubRole? = null,
    isPublishingThought: Boolean = false,
    isSavingClubAction: Boolean = false,
    activeThoughtIdForComments: String? = null,
    activeThoughtComments: List<ThoughtCommentUiModel> = emptyList(),
    onNewThoughtSubmit: (chapter: String, quote: String, comment: String, categoryTag: String) -> Unit,
    clubActions: ClubUiActions = ClubUiActions(),
    onJoinOrCreateClubClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!hasActiveClub) {
        NoClubEmptyStateCard(
            sectionTitle = "El muro de pensamientos requiere un club",
            sectionDescription = "Únete a un club de lectura para compartir citas, capítulos y debatir fragmentos con tus compañeros.",
            onJoinOrCreateClubClick = onJoinOrCreateClubClick,
            modifier = modifier
        )
        return
    }

    var selectedFilter by rememberSaveable { mutableStateOf("Todos") }
    var isCreateThoughtDialogOpen by rememberSaveable { mutableStateOf(false) }
    var editingThought by remember { mutableStateOf<ThoughtPostUiModel?>(null) }
    var pendingDeleteThought by remember { mutableStateOf<ThoughtPostUiModel?>(null) }

    val canModerate = currentUserRole == ClubRole.ADMIN || currentUserRole == ClubRole.SUPERVISOR

    val filteredThoughts = remember(thoughts, selectedFilter) {
        if (selectedFilter == "Todos") {
            thoughts
        } else {
            thoughts.filter { it.categoryTag.equals(selectedFilter, ignoreCase = true) }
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Pensamientos del club",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Text(
                        text = "Comparte reflexiones anexando el capítulo y el fragmento exacto de tu lectura.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(THOUGHT_FILTERS) { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(text = filter) }
                            )
                        }
                    }
                }
            }

            if (filteredThoughts.isEmpty()) {
                item {
                    HipatiaCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(HipatiaTextSpacing.titleToDescription)
                        ) {
                            Text(
                                text = "Todavía no hay pensamientos en esta categoría",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pulsa «Nuevo pensamiento» para iniciar la conversación con tu club.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredThoughts, key = { it.id }) { thought ->
                    ThoughtPostCard(
                        thought = thought,
                        currentUid = currentUid,
                        canModerate = canModerate,
                        onToggleLike = { clubActions.onToggleThoughtLike(thought.id) },
                        onOpenComments = { clubActions.onOpenThoughtComments(thought.id) },
                        onEditClick = { editingThought = thought },
                        onDeleteClick = { pendingDeleteThought = thought }
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                if (!isPublishingThought) {
                    isCreateThoughtDialogOpen = true
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null
                )
            },
            text = { Text(text = "Nuevo pensamiento") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }

    if (isCreateThoughtDialogOpen) {
        NewThoughtDialog(
            titleText = "Compartir pensamiento",
            confirmText = "Publicar",
            isSubmitting = isPublishingThought,
            onDismiss = { isCreateThoughtDialogOpen = false },
            onConfirm = { chapter, quote, comment, categoryTag ->
                onNewThoughtSubmit(chapter, quote, comment, categoryTag)
                isCreateThoughtDialogOpen = false
            }
        )
    }

    editingThought?.let { target ->
        NewThoughtDialog(
            titleText = "Editar pensamiento",
            confirmText = "Guardar cambios",
            initialChapter = target.chapterLabel,
            initialQuote = target.fragmentQuote.removeSurrounding("«", "»"),
            initialComment = target.thoughtText,
            initialCategoryTag = target.categoryTag.takeIf { it in THOUGHT_CATEGORIES } ?: THOUGHT_CATEGORIES.first(),
            isSubmitting = isSavingClubAction,
            onDismiss = { editingThought = null },
            onConfirm = { chapter, quote, comment, categoryTag ->
                clubActions.onEditThought(target.id, chapter, quote, comment, categoryTag)
                editingThought = null
            }
        )
    }

    pendingDeleteThought?.let { target ->
        val isAuthor = currentUid.isNotBlank() && target.authorUid == currentUid
        AlertDialog(
            onDismissRequest = { if (!isSavingClubAction) pendingDeleteThought = null },
            title = {
                Text(if (isAuthor) "Eliminar pensamiento" else "Eliminar por moderación")
            },
            text = {
                Text(
                    if (isAuthor) {
                        "¿Seguro que quieres eliminar tu pensamiento y sus respuestas?"
                    } else {
                        "¿Confirmas la eliminación por moderación de este pensamiento de ${target.authorName}?"
                    }
                )
            },
            confirmButton = {
                Button(
                    enabled = !isSavingClubAction,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        clubActions.onDeleteThought(target.id)
                        pendingDeleteThought = null
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(enabled = !isSavingClubAction, onClick = { pendingDeleteThought = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (activeThoughtIdForComments != null) {
        val activeThought = remember(thoughts, activeThoughtIdForComments) {
            thoughts.firstOrNull { it.id == activeThoughtIdForComments }
        }
        ThoughtCommentsBottomSheet(
            thought = activeThought,
            comments = activeThoughtComments,
            currentUid = currentUid,
            canModerate = canModerate,
            isSaving = isSavingClubAction,
            onDismiss = clubActions.onCloseThoughtComments,
            onAddComment = { text ->
                clubActions.onAddThoughtComment(activeThoughtIdForComments, text)
            },
            onDeleteComment = { commentId ->
                clubActions.onDeleteThoughtComment(activeThoughtIdForComments, commentId)
            }
        )
    }
}

@Composable
private fun ThoughtPostCard(
    thought: ThoughtPostUiModel,
    currentUid: String,
    canModerate: Boolean,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isAuthor = currentUid.isNotBlank() && thought.authorUid == currentUid
    val showMenuButton = isAuthor || canModerate
    var menuExpanded by remember { mutableStateOf(false) }

    HipatiaCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = thought.authorInitials,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = thought.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (thought.isEdited) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "(editado)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "${thought.bookTitle} · ${thought.timeAgo}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.weight(0.65f, fill = false)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = thought.chapterLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (showMenuButton) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Opciones del pensamiento",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (isAuthor) {
                                DropdownMenuItem(
                                    text = { Text("Editar pensamiento") },
                                    onClick = {
                                        menuExpanded = false
                                        onEditClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Eliminar pensamiento",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteClick()
                                    }
                                )
                            } else if (canModerate) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Eliminar (moderación)",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteClick()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (thought.fragmentQuote.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FormatQuote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = thought.fragmentQuote,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Text(
                text = thought.thoughtText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val liked = thought.isLikedByCurrentUser
                Surface(
                    shape = CircleShape,
                    color = if (liked) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onToggleLike() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Me gusta",
                            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${thought.likesCount} reacciones",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (liked) FontWeight.Bold else FontWeight.Medium,
                            color = if (liked) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onOpenComments() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Comentarios",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${thought.commentsCount} respuestas",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewThoughtDialog(
    titleText: String,
    confirmText: String,
    initialChapter: String = "",
    initialQuote: String = "",
    initialComment: String = "",
    initialCategoryTag: String = THOUGHT_CATEGORIES.first(),
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (chapter: String, quote: String, comment: String, categoryTag: String) -> Unit
) {
    var chapter by rememberSaveable(initialChapter) { mutableStateOf(initialChapter) }
    var quote by rememberSaveable(initialQuote) { mutableStateOf(initialQuote) }
    var comment by rememberSaveable(initialComment) { mutableStateOf(initialComment) }
    var selectedCategory by rememberSaveable(initialCategoryTag) { mutableStateOf(initialCategoryTag) }
    var localSubmitted by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting && !localSubmitted) onDismiss() },
        title = {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Categoría",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(THOUGHT_CATEGORIES) { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category) }
                        )
                    }
                }
                OutlinedTextField(
                    value = chapter,
                    onValueChange = { chapter = it },
                    label = { Text("Capítulo o sección anexada") },
                    placeholder = { Text("Ej. Capítulo 4 · Primera parte") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quote,
                    onValueChange = { quote = it },
                    label = { Text("Fragmento o cita del libro (opcional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Tu reflexión para el club") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = comment.isNotBlank() && !isSubmitting && !localSubmitted,
                onClick = {
                    if (comment.isNotBlank() && !isSubmitting && !localSubmitted) {
                        localSubmitted = true
                        onConfirm(
                            chapter.trim().ifBlank { "General" },
                            quote.trim(),
                            comment.trim(),
                            selectedCategory
                        )
                    }
                }
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting && !localSubmitted,
                onClick = onDismiss
            ) {
                Text("Cancelar")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThoughtCommentsBottomSheet(
    thought: ThoughtPostUiModel?,
    comments: List<ThoughtCommentUiModel>,
    currentUid: String,
    canModerate: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onAddComment: (String) -> Unit,
    onDeleteComment: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var replyText by rememberSaveable(thought?.id) { mutableStateOf("") }

    HipatiaModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Respuestas",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (thought != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = thought.authorName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = thought.thoughtText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (comments.isEmpty()) {
                Text(
                    text = "Aún no hay respuestas. Sé el primero en responder al club.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(comments, key = { it.id }) { comment ->
                        val canDelete = (currentUid.isNotBlank() && comment.authorUid == currentUid) || canModerate
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    modifier = Modifier.size(32.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = comment.authorInitials,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = comment.authorName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = comment.timeAgo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (canDelete) {
                                    IconButton(
                                        onClick = { onDeleteComment(comment.id) },
                                        enabled = !isSaving,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Eliminar respuesta",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text("Escribe una respuesta…") },
                    maxLines = 3,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = replyText.isNotBlank() && !isSaving,
                    onClick = {
                        val trimmed = replyText.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddComment(trimmed)
                            replyText = ""
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = "Enviar respuesta",
                        tint = if (replyText.isNotBlank() && !isSaving) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ClubScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        ClubScreen(
            hasActiveClub = true,
            thoughts = HipatiaMockData.clubThoughts,
            onNewThoughtSubmit = { _, _, _, _ -> }
        )
    }
}
