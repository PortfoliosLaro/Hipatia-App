package com.uncamporojo.hipatia.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.domain.integration.ExternalBookEntry
import com.uncamporojo.hipatia.domain.integration.ExternalBookPlatform
import com.uncamporojo.hipatia.domain.integration.ExternalBookSyncMapper
import com.uncamporojo.hipatia.domain.integration.ExternalImportPreview
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserBookRatingUiModel
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MistbookSyncSheet(
    userBookRatings: List<UserBookRatingUiModel>,
    userBookLists: List<UserBookListUiModel>,
    readBooks: List<BookUiModel>,
    isBusy: Boolean,
    onImportEntries: (List<ExternalBookEntry>) -> Unit,
    onNotifyInfo: (String) -> Unit,
    onNotifyError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<ExternalImportPreview?>(null) }
    var includeDuplicates by remember { mutableStateOf(false) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }.orEmpty()
        }.onSuccess { content ->
            val parsed = ExternalBookSyncMapper.parseAndPreview(
                rawContent = content,
                existingRatings = userBookRatings,
                existingLists = userBookLists,
                existingReadBooks = readBooks,
                platform = ExternalBookPlatform.MISTBOOK
            )
            if (parsed.totalParsed == 0) {
                onNotifyError("No se encontraron libros válidos en el archivo CSV/JSON.")
            } else {
                preview = parsed
            }
        }.onFailure { err ->
            onNotifyError(err.message ?: "No se pudo leer el archivo seleccionado.")
        }
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val csv = ExternalBookSyncMapper.exportToCsv(userBookRatings, userBookLists, readBooks)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(csv)
            }
        }.onSuccess {
            onNotifyInfo("Biblioteca exportada en formato CSV compatible con Mistbook.")
        }.onFailure { err ->
            onNotifyError(err.message ?: "No se pudo exportar el archivo CSV.")
        }
    }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = ExternalBookSyncMapper.exportToJson(userBookRatings, userBookLists, readBooks)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(json)
            }
        }.onSuccess {
            onNotifyInfo("Biblioteca exportada en formato JSON compatible con Mistbook.")
        }.onFailure { err ->
            onNotifyError(err.message ?: "No se pudo exportar el archivo JSON.")
        }
    }

    HipatiaModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Sync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Integración con Mistbook",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "CSV / JSON",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = "Importa tu historial, estanterías y valoraciones desde Mistbook (también compatible con Goodreads y The StoryGraph) o exporta tu biblioteca de Hipatia.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HipatiaCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Importar desde Mistbook",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            openDocumentLauncher.launch(
                                arrayOf("text/*", "application/json", "text/csv", "*/*")
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Seleccionar archivo CSV o JSON")
                    }

                    preview?.let { data ->
                        Text(
                            text = "Formato ${data.detectedFormat} · ${data.newEntries.size} nuevos · ${data.duplicateEntries.size} ya existentes",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (data.duplicateEntries.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = includeDuplicates,
                                    onCheckedChange = { includeDuplicates = it }
                                )
                                Text(
                                    text = "Actualizar también valoraciones/notas en duplicados (${data.duplicateEntries.size})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        val entriesToImport = remember(data, includeDuplicates) {
                            if (includeDuplicates) data.newEntries + data.duplicateEntries else data.newEntries
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(entriesToImport.take(25)) { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${entry.author} · ${entry.status.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    entry.rating?.let { stars ->
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Outlined.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = stars.toString(),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onImportEntries(entriesToImport)
                                onDismiss()
                            },
                            enabled = entriesToImport.isNotEmpty() && !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Importar ${entriesToImport.size} libros a Hipatia")
                        }
                    }
                }
            }

            HipatiaCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Exportar biblioteca de Hipatia",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { createCsvLauncher.launch("hipatia_mistbook_export.csv") },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CSV")
                        }
                        OutlinedButton(
                            onClick = { createJsonLauncher.launch("hipatia_mistbook_export.json") },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("JSON")
                        }
                    }
                }
            }
        }
    }
}
