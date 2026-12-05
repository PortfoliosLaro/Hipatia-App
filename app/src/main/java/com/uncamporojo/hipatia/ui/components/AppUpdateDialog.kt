package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.uncamporojo.hipatia.domain.update.AppReleaseInfo
import com.uncamporojo.hipatia.ui.session.AppUpdateDialogState
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Diálogo modal opcional para informar sobre una nueva versión de Hipatia en GitHub Releases,
 * mostrar notas de la versión, descargar el APK compatible e iniciar el instalador del sistema.
 */
@Composable
fun AppUpdateDialog(
    state: AppUpdateDialogState,
    onStartDownload: (AppReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onDismissLater: () -> Unit,
    onSkipVersion: (String) -> Unit,
    onRequestInstallPermission: () -> Unit,
    onInstallApk: (AppReleaseInfo, File) -> Unit,
    onOpenInBrowser: (String) -> Unit
) {
    if (state is AppUpdateDialogState.Hidden) return

    val isDownloading = state is AppUpdateDialogState.Downloading

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) {
                onDismissLater()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading
        ),
        icon = {
            val icon = when (state) {
                is AppUpdateDialogState.Downloading -> Icons.Outlined.Download
                is AppUpdateDialogState.ReadyToInstall ->
                    if (state.needsPermission) Icons.Outlined.Security else Icons.Outlined.SystemUpdate
                else -> Icons.Outlined.SystemUpdate
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            val titleText = when (state) {
                is AppUpdateDialogState.Available ->
                    "Nueva versión disponible (${state.release.versionName})"
                is AppUpdateDialogState.Downloading ->
                    "Descargando ${state.release.versionName}"
                is AppUpdateDialogState.ReadyToInstall ->
                    if (state.needsPermission) {
                        "Permiso de instalación necesario"
                    } else {
                        "Actualización lista (${state.release.versionName})"
                    }
                is AppUpdateDialogState.Error ->
                    "No se pudo actualizar"
                AppUpdateDialogState.Hidden -> ""
            }
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            when (state) {
                is AppUpdateDialogState.Available -> AvailableContent(release = state.release)
                is AppUpdateDialogState.Downloading -> DownloadingContent(progress = state.progress)
                is AppUpdateDialogState.ReadyToInstall -> ReadyToInstallContent(state = state)
                is AppUpdateDialogState.Error -> ErrorContent(message = state.message)
                AppUpdateDialogState.Hidden -> Unit
            }
        },
        confirmButton = {
            when (state) {
                is AppUpdateDialogState.Available -> {
                    val asset = state.release.apkAsset
                    if (asset != null) {
                        Button(onClick = { onStartDownload(state.release) }) {
                            Text("Actualizar")
                        }
                    } else {
                        Button(onClick = { onOpenInBrowser(state.release.htmlUrl) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abrir en navegador")
                        }
                    }
                }
                is AppUpdateDialogState.Downloading -> {
                    TextButton(onClick = onCancelDownload) {
                        Text("Cancelar")
                    }
                }
                is AppUpdateDialogState.ReadyToInstall -> {
                    if (state.needsPermission) {
                        Button(onClick = onRequestInstallPermission) {
                            Text("Conceder permiso")
                        }
                    } else {
                        Button(onClick = { onInstallApk(state.release, state.apkFile) }) {
                            Text("Instalar ahora")
                        }
                    }
                }
                is AppUpdateDialogState.Error -> {
                    if (state.release.apkAsset != null) {
                        Button(onClick = { onStartDownload(state.release) }) {
                            Text("Reintentar")
                        }
                    } else {
                        Button(onClick = { onOpenInBrowser(state.release.htmlUrl) }) {
                            Text("Abrir en navegador")
                        }
                    }
                }
                AppUpdateDialogState.Hidden -> Unit
            }
        },
        dismissButton = {
            when (state) {
                is AppUpdateDialogState.Available -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onSkipVersion(state.release.tagName) }) {
                            Text("Omitir")
                        }
                        TextButton(onClick = onDismissLater) {
                            Text("Más tarde")
                        }
                    }
                }
                is AppUpdateDialogState.ReadyToInstall -> {
                    TextButton(onClick = onDismissLater) {
                        Text("Más tarde")
                    }
                }
                is AppUpdateDialogState.Error -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.release.apkAsset != null) {
                            TextButton(onClick = { onOpenInBrowser(state.release.htmlUrl) }) {
                                Text("Abrir en navegador")
                            }
                        }
                        TextButton(onClick = onDismissLater) {
                            Text("Cerrar")
                        }
                    }
                }
                is AppUpdateDialogState.Downloading,
                AppUpdateDialogState.Hidden -> Unit
            }
        }
    )
}

@Composable
private fun AvailableContent(release: AppReleaseInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val asset = release.apkAsset
        if (asset != null && asset.sizeBytes > 0L) {
            Text(
                text = "Tamaño aproximado: ${formatMegabytes(asset.sizeBytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        val notes = release.releaseNotes.ifBlank {
            "Hay una nueva actualización disponible con mejoras y correcciones."
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MarkdownReleaseNotes(notes = notes)
        }
    }
}

@Composable
private fun DownloadingContent(progress: Float?) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (progress != null) {
            val pct = (progress * 100f).roundToInt().coerceIn(0, 100)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Descargando instalador…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
            )
        } else {
            Text(
                text = "Descargando instalador…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun ReadyToInstallContent(state: AppUpdateDialogState.ReadyToInstall) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val body = if (state.needsPermission) {
            if (state.permissionDeniedOnce) {
                "Android aún no tiene activado el permiso para instalar aplicaciones desde Hipatia. Actívalo en Ajustes para continuar."
            } else {
                "Para instalar la actualización, permite a Hipatia instalar aplicaciones desde esta fuente en Ajustes."
            }
        } else {
            "La descarga ha terminado. Pulsa en «Instalar ahora» para abrir el instalador del sistema."
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ErrorContent(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}

@Composable
private fun MarkdownReleaseNotes(notes: String) {
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val lines = notes.replace("\r\n", "\n").lines()

    lines.forEach { rawLine ->
        val line = rawLine.trim()
        when {
            line.isEmpty() -> Spacer(modifier = Modifier.size(2.dp))
            line.startsWith("#") -> {
                val heading = line.dropWhile { it == '#' }.trim()
                if (heading.isNotEmpty()) {
                    Text(
                        text = buildInlineMarkdown(heading, codeBg, primaryColor),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            line.startsWith("- ") || line.startsWith("* ") -> {
                val bulletText = line.substring(2).trim()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                    Text(
                        text = buildInlineMarkdown(bulletText, codeBg, primaryColor),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            else -> {
                Text(
                    text = buildInlineMarkdown(line, codeBg, primaryColor),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun buildInlineMarkdown(
    text: String,
    codeBg: Color,
    primaryColor: Color
): AnnotatedString = buildAnnotatedString {
    val cleaned = MARKDOWN_LINK_REGEX.replace(text) { it.groupValues[1] }
    var i = 0
    while (i < cleaned.length) {
        when {
            cleaned.startsWith("**", i) -> {
                val end = cleaned.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = primaryColor)) {
                        append(cleaned.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(cleaned[i])
                    i++
                }
            }
            cleaned[i] == '`' -> {
                val end = cleaned.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
                        append(cleaned.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(cleaned[i])
                    i++
                }
            }
            cleaned[i] == '*' -> {
                val end = cleaned.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(cleaned.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(cleaned[i])
                    i++
                }
            }
            else -> {
                append(cleaned[i])
                i++
            }
        }
    }
}

private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\(([^)]+)\)""")
