package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.domain.library.BookListRules
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing

private const val MAX_LIST_DESCRIPTION_LENGTH = 300

/**
 * Hoja modal reutilizable para añadir o quitar un libro de las listas de lectura del usuario
 * y crear nuevas listas personalizadas con control de privacidad.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookListPickerSheet(
    book: BookUiModel,
    userBookLists: List<UserBookListUiModel>,
    clubMemberships: List<UserClubMembershipUiModel>,
    activeClubId: String?,
    onToggleBookInList: (listId: String, book: BookUiModel) -> Unit,
    onCreateList: (name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bookKey = remember(book.md5Hash, book.title, book.author) {
        BookRatingKey.from(book.md5Hash, book.title, book.author)
    }
    val orderedLists = remember(userBookLists) {
        userBookLists.sortedByDescending { it.isDefaultFutureReads || it.id == BookListRules.DEFAULT_FUTURE_READS_ID }
    }
    val clubsById = remember(clubMemberships) { clubMemberships.associateBy { it.clubId } }

    var showCreateForm by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var draftDescription by remember { mutableStateOf("") }
    var selectedVisibility by remember { mutableStateOf(BookListVisibility.PRIVATE) }
    var selectedClubId by remember(clubMemberships, activeClubId) {
        mutableStateOf(
            activeClubId?.takeIf { id -> clubMemberships.any { it.clubId == id } }
                ?: clubMemberships.firstOrNull()?.clubId
        )
    }

    HipatiaModalSheet(
        onDismissRequest = onDismiss,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Guardar en lista",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))

            Text(
                text = "${book.title} · ${book.author}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(HipatiaTextSpacing.sectionSpacing))

            if (orderedLists.isEmpty()) {
                HipatiaCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Todavía no tienes listas de lectura. Crea tu primera lista abajo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    orderedLists.forEach { list ->
                        val isFutureReads = list.isDefaultFutureReads || list.id == BookListRules.DEFAULT_FUTURE_READS_ID
                        val isInList = list.items.any { it.ratingKey == bookKey }
                        val clubLabel = list.sharedClubId?.let { clubsById[it]?.clubName }
                        BookListPickerRow(
                            list = list,
                            isFutureReads = isFutureReads,
                            isChecked = isInList,
                            sharedClubName = clubLabel,
                            onToggle = { onToggleBookInList(list.id, book) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(HipatiaTextSpacing.sectionSpacing))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(HipatiaTextSpacing.sectionSpacing))

            if (!showCreateForm) {
                OutlinedButton(
                    onClick = { showCreateForm = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Crear nueva lista")
                }
            } else {
                HipatiaCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Nueva lista de lectura",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(HipatiaTextSpacing.cardHeaderSpacing))

                        OutlinedTextField(
                            value = draftName,
                            onValueChange = { next ->
                                if (next.length <= BookListRules.MAX_LIST_NAME_LENGTH) {
                                    draftName = next
                                }
                            },
                            label = { Text("Nombre") },
                            placeholder = { Text("Ej. Clásicos pendientes") },
                            singleLine = true,
                            supportingText = {
                                Text("${draftName.length}/${BookListRules.MAX_LIST_NAME_LENGTH}")
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = draftDescription,
                            onValueChange = { next ->
                                if (next.length <= MAX_LIST_DESCRIPTION_LENGTH) {
                                    draftDescription = next
                                }
                            },
                            label = { Text("Descripción (opcional)") },
                            placeholder = { Text("Temática o propósito de esta lista") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Privacidad",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BookListVisibility.entries.forEach { visibility ->
                                val isSelected = selectedVisibility == visibility
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedVisibility = visibility },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = visibilityIcon(visibility),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(visibility.label) }
                                )
                            }
                        }

                        if (selectedVisibility == BookListVisibility.CLUB) {
                            Spacer(modifier = Modifier.height(10.dp))
                            if (clubMemberships.isEmpty()) {
                                Text(
                                    text = "Necesitas pertenecer a un club de lectura para compartir una lista con él.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Text(
                                    text = "Club de lectura",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    clubMemberships.forEach { membership ->
                                        FilterChip(
                                            selected = selectedClubId == membership.clubId,
                                            onClick = { selectedClubId = membership.clubId },
                                            label = {
                                                Text(
                                                    text = membership.clubName,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val normalizedName = BookListRules.normalizeListName(draftName)
                        val canCreate = normalizedName != null &&
                            (selectedVisibility != BookListVisibility.CLUB || !selectedClubId.isNullOrBlank())

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    showCreateForm = false
                                    draftName = ""
                                    draftDescription = ""
                                    selectedVisibility = BookListVisibility.PRIVATE
                                }
                            ) {
                                Text("Cancelar")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                enabled = canCreate,
                                onClick = {
                                    val validName = normalizedName ?: return@Button
                                    val clubIdArg = if (selectedVisibility == BookListVisibility.CLUB) {
                                        selectedClubId
                                    } else {
                                        null
                                    }
                                    onCreateList(
                                        validName,
                                        draftDescription.trim().take(MAX_LIST_DESCRIPTION_LENGTH),
                                        selectedVisibility,
                                        clubIdArg
                                    )
                                    showCreateForm = false
                                    draftName = ""
                                    draftDescription = ""
                                    selectedVisibility = BookListVisibility.PRIVATE
                                }
                            ) {
                                Text("Crear lista")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookListPickerRow(
    list: UserBookListUiModel,
    isFutureReads: Boolean,
    isChecked: Boolean,
    sharedClubName: String?,
    onToggle: () -> Unit
) {
    val containerColor = if (isChecked) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    HipatiaCard(
        selected = isChecked,
        onClick = onToggle,
        containerColor = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = { onToggle() }
            )

            Spacer(modifier = Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isFutureReads) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = list.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isFutureReads) FontWeight.Bold else FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                val countLabel = if (list.items.size == 1) "1 libro" else "${list.items.size} libros"
                val visibilityLabel = if (list.visibility == BookListVisibility.CLUB && !sharedClubName.isNullOrBlank()) {
                    "${list.visibility.label} · $sharedClubName"
                } else {
                    list.visibility.label
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = visibilityIcon(list.visibility),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$visibilityLabel · $countLabel",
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

private fun visibilityIcon(visibility: BookListVisibility) = when (visibility) {
    BookListVisibility.PRIVATE -> Icons.Outlined.Lock
    BookListVisibility.CLUB -> Icons.Outlined.Groups
    BookListVisibility.PUBLIC -> Icons.Outlined.Public
}
