package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.domain.library.ManualReadingProgressRules
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import kotlin.math.roundToInt

/**
 * Diálogo para registrar manualmente la página actual leída en un lector o edición externa,
 * validando que no supere el total de páginas del libro y mostrando el porcentaje equivalente.
 */
@Composable
fun ManualProgressDialog(
    book: BookUiModel,
    readerState: ReaderBookState?,
    onConfirm: (page: Int, totalPages: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val knownTotalPages = remember(book.id, book.pages, readerState?.totalPages) {
        ManualReadingProgressRules.resolveEffectiveTotalPages(
            bookPages = book.pages,
            readerTotalPages = readerState?.totalPages ?: 0
        )
    }
    val hasKnownTotal = knownTotalPages > 0

    var totalPagesInput by remember(book.id, knownTotalPages) {
        mutableStateOf(if (hasKnownTotal) knownTotalPages.toString() else "")
    }
    val initialPage = remember(book.id, book.personalProgressFraction, knownTotalPages) {
        ManualReadingProgressRules.fractionToPage(
            progressFraction = book.personalProgressFraction,
            totalPages = knownTotalPages
        )
    }
    var pageInput by remember(book.id, initialPage) {
        mutableStateOf(if (initialPage > 0) initialPage.toString() else "")
    }

    val parsedTotal = totalPagesInput.trim().toIntOrNull() ?: 0
    val parsedPage = pageInput.trim().toIntOrNull()
    val totalError = if (hasKnownTotal) null else {
        if (totalPagesInput.isBlank()) null else ManualReadingProgressRules.validateTotalPages(parsedTotal)
    }
    val pageError = when {
        pageInput.isBlank() -> null
        parsedPage == null -> "Introduce un número entero válido."
        parsedTotal > 0 -> ManualReadingProgressRules.validateManualPage(parsedPage, parsedTotal)
        else -> if (parsedPage < 0) "La página no puede ser negativa." else null
    }

    val previewFraction = if (parsedPage != null && parsedTotal > 0 && pageError == null && totalError == null) {
        ManualReadingProgressRules.pageToProgressFraction(parsedPage, parsedTotal)
    } else {
        book.personalProgressFraction.coerceIn(0f, 1f)
    }
    val previewPct = (previewFraction * 100f).roundToInt().coerceIn(0, 100)
    val canSave = parsedPage != null && parsedTotal > 0 && totalError == null && pageError == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Registrar progreso manual",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Si estás leyendo fuera de Hipatia (papel, Kindle u otro lector), apunta tu página actual. Al abrirlo aquí continuarás en ese punto.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!hasKnownTotal) {
                    OutlinedTextField(
                        value = totalPagesInput,
                        onValueChange = { raw ->
                            totalPagesInput = raw.filter { it.isDigit() }.take(7)
                        },
                        label = { Text("Total de páginas de tu edición") },
                        placeholder = { Text("Ej. 320") },
                        singleLine = true,
                        isError = totalError != null,
                        supportingText = totalError?.let { err -> { Text(err) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val current = (parsedPage ?: 0).coerceAtLeast(0)
                            val next = (current - 1).coerceAtLeast(0)
                            pageInput = next.toString()
                        },
                        enabled = (parsedPage ?: 0) > 0,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "Restar página"
                        )
                    }

                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { raw ->
                            pageInput = raw.filter { it.isDigit() }.take(7)
                        },
                        label = {
                            val maxLabel = if (parsedTotal > 0) "Página (0–$parsedTotal)" else "Página actual"
                            Text(maxLabel)
                        },
                        placeholder = { Text("0") },
                        singleLine = true,
                        isError = pageError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val current = (parsedPage ?: 0).coerceAtLeast(0)
                            val next = if (parsedTotal > 0) {
                                (current + 1).coerceAtMost(parsedTotal)
                            } else {
                                current + 1
                            }
                            pageInput = next.toString()
                        },
                        enabled = parsedTotal <= 0 || (parsedPage ?: 0) < parsedTotal,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Sumar página"
                        )
                    }
                }

                if (pageError != null) {
                    Text(
                        text = pageError,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (parsedPage != null && parsedTotal > 0 && pageError == null) {
                            "Pág. $parsedPage de $parsedTotal"
                        } else {
                            "Progreso calculado"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$previewPct%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                LinearProgressIndicator(
                    progress = { previewFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safePage = parsedPage ?: return@Button
                    if (parsedTotal > 0) {
                        onConfirm(safePage, parsedTotal)
                    }
                },
                enabled = canSave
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
