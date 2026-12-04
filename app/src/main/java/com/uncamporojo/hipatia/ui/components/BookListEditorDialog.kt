package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.domain.library.BookListRules
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel

/**
 * Diálogo compartido para crear o editar metadatos y privacidad de una lista personal de lectura.
 */
@Composable
fun BookListEditorDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    initialDescription: String,
    initialVisibility: BookListVisibility,
    initialSharedClubId: String?,
    clubMemberships: List<UserClubMembershipUiModel>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var visibility by remember { mutableStateOf(initialVisibility) }
    var selectedClubId by remember {
        mutableStateOf(initialSharedClubId ?: clubMemberships.firstOrNull()?.clubId)
    }

    val normalizedName = BookListRules.normalizeListName(name)
    val requiresClub = visibility == BookListVisibility.CLUB
    val hasValidClub = !requiresClub || (!selectedClubId.isNullOrBlank() && clubMemberships.isNotEmpty())
    val canSubmit = normalizedName != null && hasValidClub

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= BookListRules.MAX_LIST_NAME_LENGTH) name = it },
                    label = { Text("Nombre de la lista") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 300) description = it },
                    label = { Text("Descripción (opcional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Privacidad",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BookListVisibility.entries.forEach { option ->
                        val enabled = option != BookListVisibility.CLUB || clubMemberships.isNotEmpty()
                        FilterChip(
                            selected = visibility == option,
                            enabled = enabled,
                            onClick = {
                                visibility = option
                                if (option == BookListVisibility.CLUB && selectedClubId.isNullOrBlank()) {
                                    selectedClubId = clubMemberships.firstOrNull()?.clubId
                                }
                            },
                            label = { Text(option.label, maxLines = 1) }
                        )
                    }
                }

                if (visibility == BookListVisibility.CLUB) {
                    if (clubMemberships.isEmpty()) {
                        Text(
                            text = "Únete a un club de lectura para compartir una lista con sus miembros.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (clubMemberships.size > 1) {
                        Text(
                            text = "Club con el que se comparte",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            clubMemberships.forEach { membership ->
                                FilterChip(
                                    selected = selectedClubId == membership.clubId,
                                    onClick = { selectedClubId = membership.clubId },
                                    label = {
                                        Text(
                                            text = membership.clubName.ifBlank { "Club de lectura" },
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    } else {
                        val clubName = clubMemberships.first().clubName.ifBlank { "tu club de lectura" }
                        Text(
                            text = "Visible para los miembros de $clubName.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = {
                    val cleanName = normalizedName ?: return@Button
                    val cleanClubId = if (visibility == BookListVisibility.CLUB) selectedClubId else null
                    onConfirm(cleanName, description.trim(), visibility, cleanClubId)
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * Confirmación compartida para eliminar una lista personalizada de lectura.
 */
@Composable
fun BookListDeleteConfirmDialog(
    listName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eliminar lista") },
        text = {
            Text("¿Seguro que quieres eliminar la lista «$listName»? Esta acción no se puede deshacer.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Eliminar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
