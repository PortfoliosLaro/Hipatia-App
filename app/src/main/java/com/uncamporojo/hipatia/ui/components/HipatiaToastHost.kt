package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

enum class HipatiaToastType {
    SUCCESS,
    INFO,
    ERROR
}

data class HipatiaToastEvent(
    val message: String,
    val type: HipatiaToastType
)

private val SUCCESS_CONFIRMATION_TOKENS = listOf(
    "guardad",
    "cread",
    "actualizad",
    "copiad",
    "unid",
    "valoración",
    "valoracion",
    "eliminad",
    "enviad",
    "publicad",
    "cerrad",
    "aplicad",
    "completad",
    "transferid"
)

/**
 * Clasifica un mensaje de aviso in-app en SUCCESS, INFO o ERROR para darle el estilo adecuado.
 */
fun classifyToastMessage(message: String, isError: Boolean): HipatiaToastType {
    if (isError) return HipatiaToastType.ERROR
    val normalized = message.lowercase(Locale.ROOT)
    return if (SUCCESS_CONFIRMATION_TOKENS.any { token -> normalized.contains(token) }) {
        HipatiaToastType.SUCCESS
    } else {
        HipatiaToastType.INFO
    }
}

private data class HipatiaToastStyle(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color,
    val iconColor: Color,
    val icon: ImageVector
)

@Composable
fun HipatiaToastHost(
    hostState: SnackbarHostState,
    toastType: HipatiaToastType = HipatiaToastType.INFO,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
    ) { snackbarData ->
        val style = when (toastType) {
            HipatiaToastType.SUCCESS -> HipatiaToastStyle(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                borderColor = MaterialTheme.colorScheme.primary,
                iconColor = MaterialTheme.colorScheme.primary,
                icon = Icons.Outlined.CheckCircle
            )

            HipatiaToastType.INFO -> HipatiaToastStyle(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                borderColor = MaterialTheme.colorScheme.secondary,
                iconColor = MaterialTheme.colorScheme.secondary,
                icon = Icons.Outlined.Info
            )

            HipatiaToastType.ERROR -> HipatiaToastStyle(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                borderColor = MaterialTheme.colorScheme.error,
                iconColor = MaterialTheme.colorScheme.error,
                icon = Icons.Outlined.ErrorOutline
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 520.dp),
                shape = MaterialTheme.shapes.medium,
                color = style.containerColor,
                contentColor = style.contentColor,
                border = BorderStroke(1.dp, style.borderColor.copy(alpha = 0.55f)),
                shadowElevation = 6.dp,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = null,
                        tint = style.iconColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = snackbarData.visuals.message,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = style.contentColor,
                        modifier = Modifier.weight(1f)
                    )
                    snackbarData.visuals.actionLabel?.let { actionLabel ->
                        TextButton(
                            onClick = { snackbarData.performAction() }
                        ) {
                            Text(
                                text = actionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = style.iconColor
                            )
                        }
                    }
                }
            }
        }
    }
}
