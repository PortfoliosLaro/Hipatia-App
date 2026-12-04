package com.uncamporojo.hipatia.ui.screens.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FormatAlignJustify
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.data.reader.ReaderFontOption
import com.uncamporojo.hipatia.data.reader.ReaderPaperTheme
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Panel modal `Aa` para ajustar en vivo el tema de papel, fuente, escala, interlineado,
 * márgenes, alineación, modo scroll continuo y estilos del editor.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderTypographySheet(
    readerState: ReaderBookState,
    isPdf: Boolean,
    blueLightFilterEnabled: Boolean = true,
    onBlueLightFilterChange: (Boolean) -> Unit = {},
    onUpdateState: ((ReaderBookState) -> ReaderBookState) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedPaper = ReaderPaperTheme.fromKey(readerState.readerPaperTheme)
    val selectedFont = ReaderFontOption.fromKey(readerState.fontFamilyKey, readerState.useSerifFont)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isPdf) "Ajustes de visualización PDF" else "Tipografía y papel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        onUpdateState {
                            it.copy(
                                readerPaperTheme = "AUTO",
                                fontFamilyKey = "ORIGINAL",
                                useSerifFont = true,
                                fontScale = 1.0f,
                                lineHeight = 1.4f,
                                pageMargins = 1.0f,
                                textAlign = "JUSTIFY",
                                scrollMode = false,
                                publisherStyles = true
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Restaurar todo")
                }
            }

            if (!isPdf) {
                // 1. Selector visual de Papel
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Papel",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ReaderPaperTheme.entries.forEach { theme ->
                            PaperThemeCircleItem(
                                theme = theme,
                                selected = theme == selectedPaper,
                                onClick = {
                                    onUpdateState { it.copy(readerPaperTheme = theme.key) }
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()

                // 2. Selector de Fuente
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tipografía",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ReaderFontOption.entries.forEach { font ->
                            FilterChip(
                                selected = font == selectedFont,
                                onClick = {
                                    onUpdateState {
                                        it.copy(
                                            fontFamilyKey = font.key,
                                            useSerifFont = font != ReaderFontOption.SANS,
                                            publisherStyles = if (font != ReaderFontOption.ORIGINAL) false else it.publisherStyles
                                        )
                                    }
                                },
                                label = { Text(font.label) }
                            )
                        }
                    }
                }

                HorizontalDivider()

                // 3. Tamaño de fuente (fontScale: 0.7f..2.2f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val scalePct = (readerState.fontScale * 100f).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tamaño de texto",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (abs(readerState.fontScale - 1.0f) > 0.01f) {
                                IndividualRestoreButton(
                                    onClick = { onUpdateState { it.copy(fontScale = 1.0f) } }
                                )
                            }
                            Text(
                                text = "$scalePct%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val next = ((readerState.fontScale - 0.1f) * 10f).roundToInt() / 10f
                                onUpdateState { it.copy(fontScale = next.coerceIn(0.7f, 2.2f)) }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("A-", fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = readerState.fontScale.coerceIn(0.7f, 2.2f),
                            onValueChange = { value ->
                                val rounded = (value * 20f).roundToInt() / 20f
                                onUpdateState { it.copy(fontScale = rounded.coerceIn(0.7f, 2.2f)) }
                            },
                            valueRange = 0.7f..2.2f,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val next = ((readerState.fontScale + 0.1f) * 10f).roundToInt() / 10f
                                onUpdateState { it.copy(fontScale = next.coerceIn(0.7f, 2.2f)) }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("A+", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 4. Interlineado (1.0f..2.0f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Interlineado",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (abs(readerState.lineHeight - 1.4f) > 0.01f) {
                                IndividualRestoreButton(
                                    onClick = { onUpdateState { it.copy(lineHeight = 1.4f) } }
                                )
                            }
                            Text(
                                text = String.format("%.2fx", readerState.lineHeight.coerceIn(1.0f, 2.0f)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Slider(
                        value = readerState.lineHeight.coerceIn(1.0f, 2.0f),
                        onValueChange = { value ->
                            val rounded = (value * 20f).roundToInt() / 20f
                            onUpdateState {
                                it.copy(
                                    lineHeight = rounded.coerceIn(1.0f, 2.0f),
                                    publisherStyles = false
                                )
                            }
                        },
                        valueRange = 1.0f..2.0f
                    )
                }

                // 5. Márgenes (0.5f..2.0f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Márgenes",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (abs(readerState.pageMargins - 1.0f) > 0.01f) {
                                IndividualRestoreButton(
                                    onClick = { onUpdateState { it.copy(pageMargins = 1.0f) } }
                                )
                            }
                            Text(
                                text = String.format("%.2fx", readerState.pageMargins.coerceIn(0.5f, 2.0f)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Slider(
                        value = readerState.pageMargins.coerceIn(0.5f, 2.0f),
                        onValueChange = { value ->
                            val rounded = (value * 20f).roundToInt() / 20f
                            onUpdateState { it.copy(pageMargins = rounded.coerceIn(0.5f, 2.0f)) }
                        },
                        valueRange = 0.5f..2.0f
                    )
                }

                // 6. Alineación
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Alineación",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isJustified = !readerState.textAlign.equals("START", ignoreCase = true)
                        FilterChip(
                            selected = isJustified,
                            onClick = {
                                onUpdateState {
                                    it.copy(textAlign = "JUSTIFY", publisherStyles = false)
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.FormatAlignJustify,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Justificado") }
                        )
                        FilterChip(
                            selected = !isJustified,
                            onClick = {
                                onUpdateState {
                                    it.copy(textAlign = "START", publisherStyles = false)
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.FormatAlignLeft,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Izquierda") }
                        )
                    }
                }

                HorizontalDivider()
            }

            // 7. Modo Scroll continuo (EPUB y PDF)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Modo scroll continuo",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Desplazamiento vertical fluido en lugar de páginas sueltas",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = readerState.scrollMode,
                    onCheckedChange = { enabled ->
                        onUpdateState { it.copy(scrollMode = enabled) }
                    }
                )
            }

            // 7b. Filtro de luz azul automático (compartido con Opciones generales)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Filtro de luz azul automático",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Activa un filtro cálido al abrir el lector y lo desactiva al salir",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = blueLightFilterEnabled,
                    onCheckedChange = onBlueLightFilterChange
                )
            }

            if (!isPdf) {
                // 8. Estilos del editor (publisherStyles)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Estilos del editor",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Activarlo restaura el CSS original (letras capitales e interlineado del libro); personalizar interlineado, alineación o fuente lo desactiva.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = readerState.publisherStyles,
                        onCheckedChange = { enabled ->
                            onUpdateState { it.copy(publisherStyles = enabled) }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun IndividualRestoreButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        modifier = Modifier.height(28.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Refresh,
            contentDescription = "Restaurar",
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = "Restaurar",
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun PaperThemeCircleItem(
    theme: ReaderPaperTheme,
    selected: Boolean,
    onClick: () -> Unit
) {
    val circleColor = when (theme) {
        ReaderPaperTheme.AUTO -> null
        ReaderPaperTheme.DAY -> Color(0xFFFFFFFF)
        ReaderPaperTheme.PAPYRUS -> Color(0xFFF5ECD7)
        ReaderPaperTheme.NIGHT -> Color(0xFF1E1F22)
        ReaderPaperTheme.AMOLED -> Color(0xFF000000)
    }
    val checkTint = when (theme) {
        ReaderPaperTheme.NIGHT, ReaderPaperTheme.AMOLED -> Color.White
        else -> Color(0xFF1B1B1B)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .then(
                    if (circleColor != null) {
                        Modifier.background(circleColor)
                    } else {
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(Color(0xFFFFFFFF), Color(0xFF1E1F22))
                            )
                        )
                    }
                )
                .border(
                    BorderStroke(if (selected) 2.5.dp else 1.dp, borderColor),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Seleccionado",
                    tint = checkTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Text(
            text = theme.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
