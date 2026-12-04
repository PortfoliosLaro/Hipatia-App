package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage

/**
 * Avatar circular reutilizable que muestra la foto de perfil con Coil y recurre
 * automáticamente a las iniciales del lector si no hay foto o falla la carga.
 */
@Composable
fun UserAvatar(
    photoUrl: String?,
    initials: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val cleanUrl = photoUrl?.trim()?.takeIf { it.isNotBlank() }
    val safeInitials = initials.trim().ifBlank { "HL" }

    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        if (cleanUrl == null) {
            UserAvatarInitialsFallback(
                initials = safeInitials,
                size = size,
                contentColor = contentColor
            )
        } else {
            SubcomposeAsyncImage(
                model = cleanUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    UserAvatarInitialsFallback(
                        initials = safeInitials,
                        size = size,
                        contentColor = contentColor
                    )
                },
                error = {
                    UserAvatarInitialsFallback(
                        initials = safeInitials,
                        size = size,
                        contentColor = contentColor
                    )
                }
            )
        }
    }
}

@Composable
private fun UserAvatarInitialsFallback(
    initials: String,
    size: Dp,
    contentColor: Color
) {
    val textStyle = when {
        size >= 56.dp -> MaterialTheme.typography.titleMedium
        size >= 36.dp -> MaterialTheme.typography.labelLarge
        else -> MaterialTheme.typography.labelMedium
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = textStyle,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}
