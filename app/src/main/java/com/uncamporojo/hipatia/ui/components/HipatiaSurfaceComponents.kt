package com.uncamporojo.hipatia.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.R
import com.uncamporojo.hipatia.domain.profile.HipatiaBadgeId

/**
 * Tarjeta base de Hipatia con elevación plana, borde sutil y resaltado opcional de selección.
 */
@Composable
fun HipatiaCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = MaterialTheme.shapes.medium,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        content = content
    )
}

/**
 * Variante interactiva de [HipatiaCard] con soporte de pulsación.
 */
@Composable
fun HipatiaCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = MaterialTheme.shapes.medium,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        content = content
    )
}

/**
 * Hoja modal estándar de Hipatia con esquinas superiores amplias y tirador sutil.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HipatiaModalSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.outlineVariant
            )
        },
        content = content
    )
}

/**
 * Mapea cada insignia literaria de [HipatiaBadgeId] a su VectorDrawable editorial correspondiente.
 */
@DrawableRes
fun hipatiaBadgeDrawableRes(id: HipatiaBadgeId): Int = when (id) {
    HipatiaBadgeId.FIRST_BOOK -> R.drawable.ic_badge_first_book
    HipatiaBadgeId.READER_5,
    HipatiaBadgeId.READER_15,
    HipatiaBadgeId.READER_30 -> R.drawable.ic_badge_reader_5
    HipatiaBadgeId.FIRST_RATING,
    HipatiaBadgeId.CRITIC_5 -> R.drawable.ic_badge_critic_5
    HipatiaBadgeId.CRITIC_15,
    HipatiaBadgeId.REVIEW_AUTHOR_5 -> R.drawable.ic_badge_critic_15
    HipatiaBadgeId.CLUB_MEMBER,
    HipatiaBadgeId.MULTI_CLUB,
    HipatiaBadgeId.CLUB_FOUNDER -> R.drawable.ic_badge_club_founder
    HipatiaBadgeId.THOUGHT_SHARER,
    HipatiaBadgeId.THOUGHT_CONVERSATIONALIST_5,
    HipatiaBadgeId.PROFILE_COMPLETE -> R.drawable.ic_badge_thought_sharer
    HipatiaBadgeId.LIST_CURATOR,
    HipatiaBadgeId.LIST_ARCHITECT_3,
    HipatiaBadgeId.SHOWCASE_CURATOR,
    HipatiaBadgeId.COLLECTOR_10_LISTED -> R.drawable.ic_badge_list_curator
}
