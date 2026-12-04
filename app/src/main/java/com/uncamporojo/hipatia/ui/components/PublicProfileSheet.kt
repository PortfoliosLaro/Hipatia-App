package com.uncamporojo.hipatia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.domain.profile.ProfileBadgesEngine
import com.uncamporojo.hipatia.ui.model.BookListItemUiModel
import com.uncamporojo.hipatia.ui.model.PublicProfileUiModel
import com.uncamporojo.hipatia.ui.model.ShowcaseBookUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing

/**
 * Hoja modal de perfil público de un compañero de club de lectura.
 * Muestra avatar, nombre, alias, descripción, escaparate de hasta 4 libros,
 * logros desbloqueados y listas de lectura compartidas.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PublicProfileSheet(
    profile: PublicProfileUiModel?,
    isLoading: Boolean,
    onOpenListBook: (BookListItemUiModel) -> Unit = {},
    onOpenShowcaseBook: (ShowcaseBookUiModel) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Cargando perfil de lector...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                profile == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Perfil no disponible",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                        Text(
                            text = "No se pudo cargar este perfil en este momento.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(onClick = onDismiss) {
                            Text("Cerrar")
                        }
                    }
                }

                else -> {
                    PublicProfileHeader(profile = profile)

                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.sectionSpacing))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.sectionSpacing))

                    PublicProfileShowcaseSection(
                        books = profile.showcaseBooks.take(4),
                        onOpenShowcaseBook = onOpenShowcaseBook
                    )

                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.sectionSpacing))

                    PublicProfileBadgesSection(
                        unlockedBadgeIds = profile.unlockedBadgeIds
                    )

                    Spacer(modifier = Modifier.height(HipatiaTextSpacing.sectionSpacing))

                    PublicProfileSharedListsSection(
                        sharedLists = profile.sharedLists,
                        onOpenListBook = onOpenListBook
                    )
                }
            }
        }
    }
}

@Composable
private fun PublicProfileHeader(profile: PublicProfileUiModel) {
    val formattedHandle = remember(profile.handle) {
        val trimmed = profile.handle.trim()
        when {
            trimmed.isBlank() -> "@lector"
            trimmed.startsWith("@") -> trimmed
            else -> "@$trimmed"
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatar(
            photoUrl = profile.photoUrl,
            initials = profile.initials,
            size = 64.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile.displayName.ifBlank { "Lector de Hipatia" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formattedHandle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (profile.bio.isNotBlank()) {
        Spacer(modifier = Modifier.height(HipatiaTextSpacing.cardHeaderSpacing))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = profile.bio,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun PublicProfileShowcaseSection(
    books: List<ShowcaseBookUiModel>,
    onOpenShowcaseBook: (ShowcaseBookUiModel) -> Unit
) {
    SectionHeaderRow(
        icon = Icons.Outlined.AutoStories,
        title = "Escaparate"
    )
    Spacer(modifier = Modifier.height(HipatiaTextSpacing.cardHeaderSpacing))

    if (books.isEmpty()) {
        Text(
            text = "Aún no ha añadido libros a su escaparate.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(books, key = { "${it.ratingKey}_${it.bookId}" }) { book ->
                HipatiaCard(
                    onClick = { onOpenShowcaseBook(book) },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.width(106.dp)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        BookCoverThumbnail(
                            coverUrl = book.coverUrl,
                            title = book.title,
                            pages = 0,
                            fileSizeLabel = "",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (book.author.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = book.author,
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PublicProfileBadgesSection(unlockedBadgeIds: List<String>) {
    val allBadges = remember {
        ProfileBadgesEngine.evaluate(
            booksReadCount = 0,
            ratingsCount = 0,
            thoughtsSharedCount = 0,
            listsCount = 0,
            isClubAdminInAny = false
        )
    }
    val unlockedSet = remember(unlockedBadgeIds) { unlockedBadgeIds.toSet() }
    val unlockedBadges = remember(allBadges, unlockedSet) {
        allBadges.filter { unlockedSet.contains(it.id.name) }
    }

    SectionHeaderRow(
        icon = Icons.Outlined.EmojiEvents,
        title = "Logros e insignias (${unlockedBadges.size}/${allBadges.size})"
    )
    Spacer(modifier = Modifier.height(HipatiaTextSpacing.cardHeaderSpacing))

    if (unlockedBadges.isEmpty()) {
        Text(
            text = "Todavía no ha desbloqueado insignias.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            unlockedBadges.forEach { badge ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(hipatiaBadgeDrawableRes(badge.id)),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = badge.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicProfileSharedListsSection(
    sharedLists: List<UserBookListUiModel>,
    onOpenListBook: (BookListItemUiModel) -> Unit
) {
    SectionHeaderRow(
        icon = Icons.Outlined.CollectionsBookmark,
        title = "Listas compartidas"
    )
    Spacer(modifier = Modifier.height(HipatiaTextSpacing.cardHeaderSpacing))

    if (sharedLists.isEmpty()) {
        Text(
            text = "No tiene listas compartidas en este club de lectura.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            sharedLists.forEach { bookList ->
                HipatiaCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bookList.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = bookList.visibility.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (bookList.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                            Text(
                                text = bookList.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (bookList.items.isEmpty()) {
                            Text(
                                text = "Lista sin libros todavía.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                bookList.items.forEach { item ->
                                    HipatiaCard(
                                        onClick = { onOpenListBook(item) },
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            BookCoverThumbnail(
                                                coverUrl = item.coverUrl,
                                                title = item.title,
                                                pages = 0,
                                                fileSizeLabel = "",
                                                modifier = Modifier.size(width = 34.dp, height = 48.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (item.author.isNotBlank()) {
                                                    Text(
                                                        text = item.author,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
