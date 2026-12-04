package com.uncamporojo.hipatia.ui.screens.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilePresent
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.data.catalog.SearchProviderId
import com.uncamporojo.hipatia.data.catalog.ShadowCatalogRepository
import com.uncamporojo.hipatia.domain.library.BookListRules
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.ui.components.BookCoverThumbnail
import com.uncamporojo.hipatia.ui.components.BookListDeleteConfirmDialog
import com.uncamporojo.hipatia.ui.components.BookListEditorDialog
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.components.NoClubEmptyStateCard
import com.uncamporojo.hipatia.ui.components.SwipeableTabScaffold
import com.uncamporojo.hipatia.ui.mock.HipatiaMockData
import com.uncamporojo.hipatia.ui.model.BookListItemUiModel
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ProgressDisplayMode
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import com.uncamporojo.hipatia.ui.model.UserClubMembershipUiModel
import com.uncamporojo.hipatia.ui.model.filterCatalogBooks
import com.uncamporojo.hipatia.ui.model.formatReadingProgressBadge
import com.uncamporojo.hipatia.ui.theme.HipatiaTextSpacing
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode

private val LIBRARY_TABS = listOf("Leídos", "Descargados", "Listas", "Catálogo")

private val LANGUAGE_FILTER_OPTIONS = listOf(
    "Todos",
    "Español",
    "Inglés",
    "Francés",
    "Alemán",
    "Italiano",
    "Portugués"
)

private val FILE_TYPE_FILTER_OPTIONS = listOf("Todos", "EPUB", "PDF")

private val YEAR_FILTER_OPTIONS = listOf(
    "Todos",
    "2025",
    "2024",
    "2023",
    "2020-2022",
    "2010-2019",
    "2000-2009",
    "1980-1999",
    "Anterior a 1980"
)

private val SORT_FILTER_OPTIONS = listOf("Relevancia", "Reciente")

/**
 * Pantalla principal de Biblioteca de Hipatia con cuatro pestañas (`Leídos`, `Descargados`, `Listas`, `Catálogo`)
 * e integración de buscador avanzado, sugerencias en tiempo real, Tendencias/Categorías y paginación.
 */
@Composable
fun LibraryScreen(
    hasActiveClub: Boolean,
    readBooks: List<BookUiModel>,
    downloadedBooks: List<BookUiModel>,
    catalogBooks: List<BookUiModel>,
    onBookClick: (BookUiModel) -> Unit,
    onOpenReaderClick: (BookUiModel) -> Unit = onBookClick,
    onOpenExternalReaderClick: (BookUiModel) -> Unit = onOpenReaderClick,
    onDownloadBookClick: (BookUiModel) -> Unit = onBookClick,
    onDeleteLocalBookClick: (BookUiModel) -> Unit = {},
    onExportBookClick: (BookUiModel, String) -> Unit = { book, _ -> onBookClick(book) },
    userBookLists: List<UserBookListUiModel> = emptyList(),
    clubMemberships: List<UserClubMembershipUiModel> = emptyList(),
    activeClubId: String? = null,
    onCreateBookList: (name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit = { _, _, _, _ -> },
    onUpdateBookList: (listId: String, name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit = { _, _, _, _, _ -> },
    onDeleteBookList: (listId: String) -> Unit = {},
    onToggleFutureReads: (BookUiModel) -> Unit = {},
    onOpenBookListPicker: (BookUiModel) -> Unit = {},
    onListBookClick: (BookListItemUiModel) -> Unit = {},
    onRemoveBookFromList: (String, BookListItemUiModel) -> Unit = { _, _ -> },
    progressDisplayMode: ProgressDisplayMode = ProgressDisplayMode.PERCENTAGE,
    discoveryCategories: List<String> = listOf(
        "Populares",
        "Fantasía y Sci-Fi",
        "Clásicos",
        "Filosofía e Historia",
        "Misterio y Novela"
    ),
    selectedDiscoveryCategory: String = "Populares",
    onSelectDiscoveryCategory: (String) -> Unit = {},
    onRefreshDiscoveryCatalog: () -> Unit = {},
    onEnsureDiscoveryLoaded: () -> Unit = {},
    trendingItems: List<ShadowCatalogRepository.TrendingCoverItem> = emptyList(),
    isTrendingLoading: Boolean = false,
    onTrendingBookClick: ((String) -> Unit)? = null,
    catalogSearchQuery: String? = null,
    onCatalogSearchQueryChange: ((String) -> Unit)? = null,
    searchSuggestions: List<String> = emptyList(),
    isLoadingSuggestions: Boolean = false,
    onSuggestionSelected: (String) -> Unit = { onCatalogSearchQueryChange?.invoke(it) },
    onClearSearchSuggestions: () -> Unit = {},
    selectedSource: SearchProviderId = SearchProviderId.AUTO,
    onSourceChange: (SearchProviderId) -> Unit = {},
    selectedLanguage: String = "Todos",
    onLanguageChange: (String) -> Unit = {},
    selectedFileType: String = "Todos",
    onFileTypeChange: (String) -> Unit = {},
    selectedYear: String = "Todos",
    onYearChange: (String) -> Unit = {},
    selectedSort: String = "Relevancia",
    onSortChange: (String) -> Unit = {},
    authorFilter: String = "",
    onAuthorFilterChange: (String) -> Unit = {},
    publisherFilter: String = "",
    onPublisherFilterChange: (String) -> Unit = {},
    onResetSearchFilters: () -> Unit = {},
    catalogPage: Int = 1,
    hasMoreRemotePages: Boolean = false,
    isLoadingNextPage: Boolean = false,
    onLoadNextCatalogPage: () -> Unit = {},
    isCatalogSearching: Boolean = false,
    catalogStatusLabel: String = "Selección popular del catálogo",
    downloadingBookIds: Set<String> = emptySet(),
    openingReaderBookId: String? = null,
    isExportingBook: Boolean = false,
    isPollPickerMode: Boolean = false,
    pollPickerActionLabel: String = "Seleccionar",
    pollPickerSelectedKeys: Set<String> = emptySet(),
    onSelectBookForPoll: (BookUiModel) -> Unit = {},
    onFinishPollPicker: () -> Unit = {},
    onJoinOrCreateClubClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var internalSearchQuery by rememberSaveable { mutableStateOf("") }

    val effectiveQuery = catalogSearchQuery ?: internalSearchQuery
    val displayedCatalog = remember(catalogBooks, effectiveQuery, onCatalogSearchQueryChange) {
        if (onCatalogSearchQueryChange != null) {
            catalogBooks
        } else {
            filterCatalogBooks(catalogBooks, effectiveQuery)
        }
    }

    val futureReadsKeys = remember(userBookLists) {
        userBookLists
            .firstOrNull { it.isDefaultFutureReads || it.id == BookListRules.DEFAULT_FUTURE_READS_ID }
            ?.items
            ?.mapTo(hashSetOf()) { it.ratingKey }
            ?: emptySet()
    }

    if (isPollPickerMode) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            CatalogSearchSection(
                searchQuery = effectiveQuery,
                onSearchQueryChange = { newValue ->
                    internalSearchQuery = newValue
                    onCatalogSearchQueryChange?.invoke(newValue)
                },
                searchSuggestions = searchSuggestions,
                isLoadingSuggestions = isLoadingSuggestions,
                onSuggestionSelected = { suggestion ->
                    internalSearchQuery = suggestion
                    onSuggestionSelected(suggestion)
                },
                onClearSearchSuggestions = onClearSearchSuggestions,
                selectedSource = selectedSource,
                onSourceChange = onSourceChange,
                selectedLanguage = selectedLanguage,
                onLanguageChange = onLanguageChange,
                selectedFileType = selectedFileType,
                onFileTypeChange = onFileTypeChange,
                selectedYear = selectedYear,
                onYearChange = onYearChange,
                selectedSort = selectedSort,
                onSortChange = onSortChange,
                authorFilter = authorFilter,
                onAuthorFilterChange = onAuthorFilterChange,
                publisherFilter = publisherFilter,
                onPublisherFilterChange = onPublisherFilterChange,
                onResetSearchFilters = onResetSearchFilters,
                catalogPage = catalogPage,
                hasMoreRemotePages = hasMoreRemotePages,
                isLoadingNextPage = isLoadingNextPage,
                onLoadNextCatalogPage = onLoadNextCatalogPage,
                isSearching = isCatalogSearching,
                statusLabel = catalogStatusLabel,
                discoveryCategories = discoveryCategories,
                selectedDiscoveryCategory = selectedDiscoveryCategory,
                onSelectDiscoveryCategory = onSelectDiscoveryCategory,
                onRefreshDiscoveryCatalog = onRefreshDiscoveryCatalog,
                onEnsureDiscoveryLoaded = onEnsureDiscoveryLoaded,
                trendingItems = trendingItems,
                isTrendingLoading = isTrendingLoading,
                onTrendingBookClick = { title ->
                    internalSearchQuery = title
                    onSuggestionSelected(title)
                },
                progressDisplayMode = progressDisplayMode,
                books = displayedCatalog,
                downloadingBookIds = emptySet(),
                openingReaderBookId = null,
                isExportingBook = false,
                futureReadsKeys = emptySet(),
                isPollPickerMode = true,
                pollPickerActionLabel = pollPickerActionLabel,
                pollPickerSelectedKeys = pollPickerSelectedKeys,
                onSelectBookForPoll = onSelectBookForPoll,
                onFinishPollPicker = onFinishPollPicker,
                onBookClick = onSelectBookForPoll,
                onOpenReaderClick = {},
                onOpenExternalReaderClick = {},
                onDownloadBookClick = {},
                onDeleteLocalBookClick = {},
                onExportBookClick = { _, _ -> },
                onToggleFutureReads = {},
                onOpenBookListPicker = {}
            )
        }
        return
    }

    SwipeableTabScaffold(
        tabs = LIBRARY_TABS,
        selectedIndex = selectedTabIndex,
        onIndexChange = { selectedTabIndex = it },
        modifier = modifier
    ) { page ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (page) {
                0 -> if (hasActiveClub || readBooks.isNotEmpty()) {
                    ReadBooksSection(
                        books = readBooks,
                        progressDisplayMode = progressDisplayMode,
                        downloadingBookIds = downloadingBookIds,
                        openingReaderBookId = openingReaderBookId,
                        isExportingBook = isExportingBook,
                        futureReadsKeys = futureReadsKeys,
                        onBookClick = onBookClick,
                        onOpenReaderClick = onOpenReaderClick,
                        onOpenExternalReaderClick = onOpenExternalReaderClick,
                        onDownloadBookClick = onDownloadBookClick,
                        onDeleteLocalBookClick = onDeleteLocalBookClick,
                        onExportBookClick = onExportBookClick,
                        onToggleFutureReads = onToggleFutureReads,
                        onOpenBookListPicker = onOpenBookListPicker
                    )
                } else {
                    NoClubEmptyStateCard(
                        sectionTitle = "Historial de lecturas vacío",
                        sectionDescription = "Completa cualquier libro en el lector o únete a un club de lectura para consultar el historial de obras leídas. Mientras tanto, puedes usar Descargados y Catálogo.",
                        onJoinOrCreateClubClick = onJoinOrCreateClubClick
                    )
                }
                1 -> DownloadedBooksSection(
                    books = downloadedBooks,
                    progressDisplayMode = progressDisplayMode,
                    downloadingBookIds = downloadingBookIds,
                    openingReaderBookId = openingReaderBookId,
                    isExportingBook = isExportingBook,
                    futureReadsKeys = futureReadsKeys,
                    onBookClick = onBookClick,
                    onOpenReaderClick = onOpenReaderClick,
                    onOpenExternalReaderClick = onOpenExternalReaderClick,
                    onDownloadBookClick = onDownloadBookClick,
                    onDeleteLocalBookClick = onDeleteLocalBookClick,
                    onExportBookClick = onExportBookClick,
                    onToggleFutureReads = onToggleFutureReads,
                    onOpenBookListPicker = onOpenBookListPicker
                )
                2 -> BookListsSection(
                    userBookLists = userBookLists,
                    clubMemberships = clubMemberships,
                    activeClubId = activeClubId,
                    onCreateBookList = onCreateBookList,
                    onUpdateBookList = onUpdateBookList,
                    onDeleteBookList = onDeleteBookList,
                    onListBookClick = onListBookClick,
                    onRemoveBookFromList = onRemoveBookFromList
                )
                else -> CatalogSearchSection(
                    searchQuery = effectiveQuery,
                    onSearchQueryChange = { newValue ->
                        internalSearchQuery = newValue
                        onCatalogSearchQueryChange?.invoke(newValue)
                    },
                    searchSuggestions = searchSuggestions,
                    isLoadingSuggestions = isLoadingSuggestions,
                    onSuggestionSelected = { suggestion ->
                        internalSearchQuery = suggestion
                        onSuggestionSelected(suggestion)
                    },
                    onClearSearchSuggestions = onClearSearchSuggestions,
                    selectedSource = selectedSource,
                    onSourceChange = onSourceChange,
                    selectedLanguage = selectedLanguage,
                    onLanguageChange = onLanguageChange,
                    selectedFileType = selectedFileType,
                    onFileTypeChange = onFileTypeChange,
                    selectedYear = selectedYear,
                    onYearChange = onYearChange,
                    selectedSort = selectedSort,
                    onSortChange = onSortChange,
                    authorFilter = authorFilter,
                    onAuthorFilterChange = onAuthorFilterChange,
                    publisherFilter = publisherFilter,
                    onPublisherFilterChange = onPublisherFilterChange,
                    onResetSearchFilters = onResetSearchFilters,
                    catalogPage = catalogPage,
                    hasMoreRemotePages = hasMoreRemotePages,
                    isLoadingNextPage = isLoadingNextPage,
                    onLoadNextCatalogPage = onLoadNextCatalogPage,
                    isSearching = isCatalogSearching,
                    statusLabel = catalogStatusLabel,
                    discoveryCategories = discoveryCategories,
                    selectedDiscoveryCategory = selectedDiscoveryCategory,
                    onSelectDiscoveryCategory = onSelectDiscoveryCategory,
                    onRefreshDiscoveryCatalog = onRefreshDiscoveryCatalog,
                    onEnsureDiscoveryLoaded = onEnsureDiscoveryLoaded,
                    trendingItems = trendingItems,
                    isTrendingLoading = isTrendingLoading,
                    onTrendingBookClick = { title ->
                        internalSearchQuery = title
                        onTrendingBookClick?.invoke(title) ?: onCatalogSearchQueryChange?.invoke(title)
                    },
                    progressDisplayMode = progressDisplayMode,
                    books = displayedCatalog,
                    downloadingBookIds = downloadingBookIds,
                    openingReaderBookId = openingReaderBookId,
                    isExportingBook = isExportingBook,
                    futureReadsKeys = futureReadsKeys,
                    onBookClick = onBookClick,
                    onOpenReaderClick = onOpenReaderClick,
                    onOpenExternalReaderClick = onOpenExternalReaderClick,
                    onDownloadBookClick = onDownloadBookClick,
                    onDeleteLocalBookClick = onDeleteLocalBookClick,
                    onExportBookClick = onExportBookClick,
                    onToggleFutureReads = onToggleFutureReads,
                    onOpenBookListPicker = onOpenBookListPicker
                )
            }
        }
    }
}

@Composable
private fun ReadBooksSection(
    books: List<BookUiModel>,
    progressDisplayMode: ProgressDisplayMode,
    downloadingBookIds: Set<String>,
    openingReaderBookId: String?,
    isExportingBook: Boolean,
    futureReadsKeys: Set<String>,
    isPollPickerMode: Boolean = false,
    pollPickerActionLabel: String = "Seleccionar",
    pollPickerSelectedKeys: Set<String> = emptySet(),
    onSelectBookForPoll: (BookUiModel) -> Unit = {},
    onFinishPollPicker: () -> Unit = {},
    onBookClick: (BookUiModel) -> Unit,
    onOpenReaderClick: (BookUiModel) -> Unit,
    onOpenExternalReaderClick: (BookUiModel) -> Unit,
    onDownloadBookClick: (BookUiModel) -> Unit,
    onDeleteLocalBookClick: (BookUiModel) -> Unit,
    onExportBookClick: (BookUiModel, String) -> Unit,
    onToggleFutureReads: (BookUiModel) -> Unit,
    onOpenBookListPicker: (BookUiModel) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Historial de libros leídos (${books.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        if (books.isEmpty()) {
            item {
                Text(
                    text = "Aún no hay libros completados registrados en tu historial.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(books, key = { it.id }) { book ->
            val isInFutureReads = remember(book.id, book.md5Hash, book.title, book.author, futureReadsKeys) {
                futureReadsKeys.contains(BookRatingKey.from(book.md5Hash, book.title, book.author))
            }
            LibraryBookCard(
                book = book,
                badgeText = book.readMonthLabel ?: "Completado",
                showRating = true,
                showSourceTag = true,
                showDownloadActions = true,
                progressDisplayMode = progressDisplayMode,
                isDownloading = downloadingBookIds.contains(book.id),
                isOpeningReader = openingReaderBookId == book.id,
                isExporting = isExportingBook,
                isInFutureReads = isInFutureReads,
                onToggleFutureReads = { onToggleFutureReads(book) },
                onOpenBookListPicker = { onOpenBookListPicker(book) },
                onBookClick = { onBookClick(book) },
                onOpenReaderClick = { onOpenReaderClick(book) },
                onOpenExternalReaderClick = { onOpenExternalReaderClick(book) },
                onDeleteLocalBookClick = { onDeleteLocalBookClick(book) },
                onDownloadOrExportClick = {
                    if (book.isDownloaded) {
                        onExportBookClick(book, book.availableFormats.firstOrNull() ?: "EPUB")
                    } else {
                        onDownloadBookClick(book)
                    }
                }
            )
        }
    }
}

@Composable
private fun DownloadedBooksSection(
    books: List<BookUiModel>,
    progressDisplayMode: ProgressDisplayMode,
    downloadingBookIds: Set<String>,
    openingReaderBookId: String?,
    isExportingBook: Boolean,
    futureReadsKeys: Set<String>,
    isPollPickerMode: Boolean = false,
    pollPickerActionLabel: String = "Seleccionar",
    pollPickerSelectedKeys: Set<String> = emptySet(),
    onSelectBookForPoll: (BookUiModel) -> Unit = {},
    onFinishPollPicker: () -> Unit = {},
    onBookClick: (BookUiModel) -> Unit,
    onOpenReaderClick: (BookUiModel) -> Unit,
    onOpenExternalReaderClick: (BookUiModel) -> Unit,
    onDownloadBookClick: (BookUiModel) -> Unit,
    onDeleteLocalBookClick: (BookUiModel) -> Unit,
    onExportBookClick: (BookUiModel, String) -> Unit,
    onToggleFutureReads: (BookUiModel) -> Unit,
    onOpenBookListPicker: (BookUiModel) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Libros guardados en el dispositivo (${books.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                Text(
                    text = "Disponibles al instante sin conexión para el lector integrado, apertura externa o exportación a EPUB/PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (books.isEmpty()) {
            item {
                HipatiaCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No tienes ningún fichero de libro descargado en el dispositivo. Explora la pestaña Catálogo para descargar o abrir cualquier obra en el lector.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
        items(books, key = { it.id }) { book ->
            val isInFutureReads = remember(book.id, book.md5Hash, book.title, book.author, futureReadsKeys) {
                futureReadsKeys.contains(BookRatingKey.from(book.md5Hash, book.title, book.author))
            }
            LibraryBookCard(
                book = book,
                badgeText = "Guardado localmente · ${book.fileSizeLabel}",
                showRating = false,
                showSourceTag = true,
                showDownloadActions = true,
                progressDisplayMode = progressDisplayMode,
                isDownloading = downloadingBookIds.contains(book.id),
                isOpeningReader = openingReaderBookId == book.id,
                isExporting = isExportingBook,
                isInFutureReads = isInFutureReads,
                onToggleFutureReads = { onToggleFutureReads(book) },
                onOpenBookListPicker = { onOpenBookListPicker(book) },
                onBookClick = { onBookClick(book) },
                onOpenReaderClick = { onOpenReaderClick(book) },
                onOpenExternalReaderClick = { onOpenExternalReaderClick(book) },
                onDeleteLocalBookClick = { onDeleteLocalBookClick(book) },
                onDownloadOrExportClick = {
                    if (book.isDownloaded) {
                        onExportBookClick(book, book.availableFormats.firstOrNull() ?: "EPUB")
                    } else {
                        onDownloadBookClick(book)
                    }
                }
            )
        }
    }
}

@Composable
private fun BookListsSection(
    userBookLists: List<UserBookListUiModel>,
    clubMemberships: List<UserClubMembershipUiModel>,
    activeClubId: String?,
    onCreateBookList: (name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit,
    onUpdateBookList: (listId: String, name: String, description: String, visibility: BookListVisibility, sharedClubId: String?) -> Unit,
    onDeleteBookList: (listId: String) -> Unit,
    onListBookClick: (BookListItemUiModel) -> Unit,
    onRemoveBookFromList: (String, BookListItemUiModel) -> Unit
) {
    val orderedLists = remember(userBookLists) {
        userBookLists.sortedByDescending {
            it.isDefaultFutureReads || it.id == BookListRules.DEFAULT_FUTURE_READS_ID
        }
    }
    var selectedListId by rememberSaveable { mutableStateOf("") }
    var listFilterQuery by rememberSaveable(selectedListId) { mutableStateOf("") }
    var showCreateListDialog by rememberSaveable { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<UserBookListUiModel?>(null) }
    var deletingList by remember { mutableStateOf<UserBookListUiModel?>(null) }
    val selectedList = remember(orderedLists, selectedListId) {
        orderedLists.firstOrNull { it.id == selectedListId } ?: orderedLists.firstOrNull()
    }
    val filteredListItems = remember(selectedList, listFilterQuery) {
        val items = selectedList?.items.orEmpty()
        val clean = listFilterQuery.trim()
        if (clean.isEmpty()) {
            items
        } else {
            items.filter {
                it.title.contains(clean, ignoreCase = true) ||
                    it.author.contains(clean, ignoreCase = true)
            }
        }
    }

    LaunchedEffect(orderedLists) {
        if (selectedListId.isBlank() || orderedLists.none { it.id == selectedListId }) {
            selectedListId = orderedLists.firstOrNull()?.id.orEmpty()
        }
    }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tus listas de lectura (${orderedLists.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(onClick = { showCreateListDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nueva lista")
                    }
                }
                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                Text(
                    text = "Crea, edita y organiza tus futuras lecturas y colecciones personales sincronizadas en la nube.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (orderedLists.isEmpty()) {
            item {
                HipatiaCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Todavía no tienes listas sincronizadas. Pulsa «Nueva lista» arriba o guarda cualquier libro en «Futuras lecturas» desde el Catálogo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    orderedLists.forEach { list ->
                        val isSelected = selectedList?.id == list.id
                        val visibilityIcon = when (list.visibility) {
                            BookListVisibility.PRIVATE -> Icons.Outlined.Lock
                            BookListVisibility.CLUB -> Icons.Outlined.Groups
                            BookListVisibility.PUBLIC -> Icons.Outlined.Public
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedListId = list.id },
                            leadingIcon = {
                                Icon(
                                    imageVector = visibilityIcon,
                                    contentDescription = list.visibility.label,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "${list.name} (${list.items.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            selectedList?.let { activeList ->
                item {
                    HipatiaCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeList.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = activeList.visibility.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (activeList.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                                Text(
                                    text = activeList.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { editingList = activeList }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Editar")
                                }
                                if (BookListRules.canDeleteList(activeList.isDefaultFutureReads)) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    TextButton(onClick = { deletingList = activeList }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Eliminar",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeList.items.isEmpty()) {
                    item {
                        HipatiaCard(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Esta lista está vacía. Pulsa el icono de marcador en cualquier libro de Biblioteca o en su ficha para añadirlo.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    item(key = "list_filter_${activeList.id}") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = listFilterQuery,
                                onValueChange = { listFilterQuery = it },
                                label = { Text("Filtrar en «${activeList.name}»") },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(Icons.Outlined.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (listFilterQuery.isNotBlank()) {
                                        IconButton(onClick = { listFilterQuery = "" }) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Limpiar")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Mostrando ${filteredListItems.size} de ${activeList.items.size} libros",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(filteredListItems, key = { "${activeList.id}_${it.ratingKey}" }) { item ->
                        HipatiaCard(
                            onClick = { onListBookClick(item) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BookCoverThumbnail(
                                    coverUrl = item.coverUrl,
                                    title = item.title,
                                    pages = 0,
                                    fileSizeLabel = "",
                                    modifier = Modifier.size(width = 48.dp, height = 70.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.author.ifBlank { "Autor desconocido" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(
                                    onClick = { onRemoveBookFromList(activeList.id, item) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Quitar de la lista",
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

    if (showCreateListDialog) {
        BookListEditorDialog(
            title = "Nueva lista",
            confirmLabel = "Crear lista",
            initialName = "",
            initialDescription = "",
            initialVisibility = BookListVisibility.PRIVATE,
            initialSharedClubId = activeClubId ?: clubMemberships.firstOrNull()?.clubId,
            clubMemberships = clubMemberships,
            onDismiss = { showCreateListDialog = false },
            onConfirm = { name, description, visibility, sharedClubId ->
                onCreateBookList(name, description, visibility, sharedClubId)
                showCreateListDialog = false
            }
        )
    }

    editingList?.let { target ->
        BookListEditorDialog(
            title = "Editar lista",
            confirmLabel = "Guardar",
            initialName = target.name,
            initialDescription = target.description,
            initialVisibility = target.visibility,
            initialSharedClubId = target.sharedClubId ?: activeClubId ?: clubMemberships.firstOrNull()?.clubId,
            clubMemberships = clubMemberships,
            onDismiss = { editingList = null },
            onConfirm = { name, description, visibility, sharedClubId ->
                onUpdateBookList(target.id, name, description, visibility, sharedClubId)
                editingList = null
            }
        )
    }

    deletingList?.let { target ->
        BookListDeleteConfirmDialog(
            listName = target.name,
            onDismiss = { deletingList = null },
            onConfirm = {
                onDeleteBookList(target.id)
                deletingList = null
            }
        )
    }
}

@Composable
private fun CatalogSearchSection(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchSuggestions: List<String>,
    isLoadingSuggestions: Boolean,
    onSuggestionSelected: (String) -> Unit,
    onClearSearchSuggestions: () -> Unit,
    selectedSource: SearchProviderId,
    onSourceChange: (SearchProviderId) -> Unit,
    selectedLanguage: String,
    onLanguageChange: (String) -> Unit,
    selectedFileType: String,
    onFileTypeChange: (String) -> Unit,
    selectedYear: String,
    onYearChange: (String) -> Unit,
    selectedSort: String,
    onSortChange: (String) -> Unit,
    authorFilter: String,
    onAuthorFilterChange: (String) -> Unit,
    publisherFilter: String,
    onPublisherFilterChange: (String) -> Unit,
    onResetSearchFilters: () -> Unit,
    catalogPage: Int,
    hasMoreRemotePages: Boolean,
    isLoadingNextPage: Boolean,
    onLoadNextCatalogPage: () -> Unit,
    isSearching: Boolean,
    statusLabel: String,
    discoveryCategories: List<String>,
    selectedDiscoveryCategory: String,
    onSelectDiscoveryCategory: (String) -> Unit,
    onRefreshDiscoveryCatalog: () -> Unit,
    onEnsureDiscoveryLoaded: () -> Unit,
    trendingItems: List<ShadowCatalogRepository.TrendingCoverItem>,
    isTrendingLoading: Boolean,
    onTrendingBookClick: (String) -> Unit,
    progressDisplayMode: ProgressDisplayMode,
    books: List<BookUiModel>,
    downloadingBookIds: Set<String>,
    openingReaderBookId: String?,
    isExportingBook: Boolean,
    futureReadsKeys: Set<String>,
    isPollPickerMode: Boolean = false,
    pollPickerActionLabel: String = "Seleccionar",
    pollPickerSelectedKeys: Set<String> = emptySet(),
    onSelectBookForPoll: (BookUiModel) -> Unit = {},
    onFinishPollPicker: () -> Unit = {},
    onBookClick: (BookUiModel) -> Unit,
    onOpenReaderClick: (BookUiModel) -> Unit,
    onOpenExternalReaderClick: (BookUiModel) -> Unit,
    onDownloadBookClick: (BookUiModel) -> Unit,
    onDeleteLocalBookClick: (BookUiModel) -> Unit,
    onExportBookClick: (BookUiModel, String) -> Unit,
    onToggleFutureReads: (BookUiModel) -> Unit,
    onOpenBookListPicker: (BookUiModel) -> Unit
) {
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var searchFieldFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // 0 = Tendencias, 1 = Categorías (estilo PelletContainer de OpenlibExtended)
    var discoveryModeIndex by rememberSaveable { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    val isActiveSearch = searchQuery.isNotBlank() || authorFilter.isNotBlank() || publisherFilter.isNotBlank()
    val showTrendingCovers = !isActiveSearch && discoveryModeIndex == 0
    val showCategoriesBrowse = !isActiveSearch && discoveryModeIndex == 1

    LaunchedEffect(Unit) {
        if (!isActiveSearch && trendingItems.isEmpty() && !isTrendingLoading) {
            onEnsureDiscoveryLoaded()
        }
    }

    // Paginación automática al llegar cerca del final de resultados (patrón ScrollController de OpenlibExtended).
    val shouldLoadMoreOnScroll by remember(isActiveSearch, hasMoreRemotePages, isSearching, isLoadingNextPage, books.size) {
        derivedStateOf {
            if (!isActiveSearch || !hasMoreRemotePages || isSearching || isLoadingNextPage || books.isEmpty()) {
                false
            } else {
                val layoutInfo = listState.layoutInfo
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                layoutInfo.totalItemsCount > 0 && lastVisible >= layoutInfo.totalItemsCount - 3
            }
        }
    }
    LaunchedEffect(shouldLoadMoreOnScroll) {
        if (shouldLoadMoreOnScroll) {
            onLoadNextCatalogPage()
        }
    }

    val activeFilterCount = remember(
        selectedSource,
        selectedLanguage,
        selectedFileType,
        selectedYear,
        selectedSort,
        authorFilter,
        publisherFilter
    ) {
        var count = 0
        if (selectedSource != SearchProviderId.AUTO) count++
        if (selectedLanguage != "Todos") count++
        if (selectedFileType != "Todos") count++
        if (selectedYear != "Todos") count++
        if (selectedSort != "Relevancia") count++
        if (authorFilter.isNotBlank()) count++
        if (publisherFilter.isNotBlank()) count++
        count
    }

    val trendingRows = remember(trendingItems) {
        trendingItems.chunked(3)
    }

    PullToRefreshBox(
        isRefreshing = showTrendingCovers && isTrendingLoading,
        onRefresh = {
            if (showTrendingCovers || showCategoriesBrowse) {
                onRefreshDiscoveryCatalog()
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .align(Alignment.TopCenter)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                },
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isPollPickerMode) {
                    HipatiaCard(
                        selected = true,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Modo selección para encuesta",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Busca y elige la edición exacta (idioma, formato y páginas). Las descargas y listas están bloqueadas.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (pollPickerActionLabel == "Añadir") {
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(onClick = onFinishPollPicker) {
                                    Text("Listo (${pollPickerSelectedKeys.size})")
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Catálogo de Biblioteca",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Descarga directa",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Text(
                    text = "Descarga directa de ficheros EPUB y PDF desde repositorios configurados y tu cuenta de Z-Library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isSearching || isLoadingSuggestions) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            onClearSearchSuggestions()
                                            onSearchQueryChange("")
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Limpiar búsqueda",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        },
                        placeholder = { Text("Título, autor, etiqueta o hash MD5…") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                onClearSearchSuggestions()
                                onSearchQueryChange(searchQuery)
                                focusManager.clearFocus()
                            }
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { state ->
                                searchFieldFocused = state.isFocused
                                if (!state.isFocused) onClearSearchSuggestions()
                            }
                    )

                    BadgedBox(
                        badge = {
                            if (activeFilterCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text(activeFilterCount.toString())
                                }
                            }
                        }
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (filtersExpanded || activeFilterCount > 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { filtersExpanded = !filtersExpanded }
                        ) {
                            Box(
                                modifier = Modifier.size(52.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = "Filtros avanzados",
                                    tint = if (filtersExpanded || activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                // Sugerencias en tiempo real (GoogleSuggestApi) debajo del campo al escribir
                if (searchFieldFocused && searchQuery.isNotBlank() && searchSuggestions.isNotEmpty()) {
                    HipatiaCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            searchSuggestions.take(6).forEachIndexed { idx, suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSuggestionSelected(suggestion)
                                            focusManager.clearFocus()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (idx < minOf(searchSuggestions.size, 6) - 1) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Acceso directo en 1 toque al motor de búsqueda (Automático, Z-Library, LibGen, WeLib, Anna's)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SearchProviderId.entries.forEach { provider ->
                        FilterChip(
                            selected = selectedSource == provider,
                            onClick = { onSourceChange(provider) },
                            label = {
                                Text(
                                    text = provider.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                // Panel desplegable de Filtros avanzados
                AnimatedVisibility(visible = filtersExpanded) {
                    AdvancedCatalogFiltersPanel(
                        selectedSource = selectedSource,
                        onSourceChange = onSourceChange,
                        selectedLanguage = selectedLanguage,
                        onLanguageChange = onLanguageChange,
                        selectedFileType = selectedFileType,
                        onFileTypeChange = onFileTypeChange,
                        selectedYear = selectedYear,
                        onYearChange = onYearChange,
                        selectedSort = selectedSort,
                        onSortChange = onSortChange,
                        authorFilter = authorFilter,
                        onAuthorFilterChange = onAuthorFilterChange,
                        publisherFilter = publisherFilter,
                        onPublisherFilterChange = onPublisherFilterChange,
                        activeFilterCount = activeFilterCount,
                        onResetFilters = onResetSearchFilters
                    )
                }

                // Alternador Tendencias / Categorías estilo PelletContainer + refrescar cuando la búsqueda está vacía
                if (!isActiveSearch) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DiscoveryPelletToggle(
                            selectedIndex = discoveryModeIndex,
                            onSelectIndex = { discoveryModeIndex = it }
                        )
                        IconButton(
                            onClick = onRefreshDiscoveryCatalog,
                            enabled = !isTrendingLoading,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refrescar catálogo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (discoveryModeIndex == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            discoveryCategories.forEach { category ->
                                FilterChip(
                                    selected = selectedDiscoveryCategory == category,
                                    onClick = { onSelectDiscoveryCategory(category) },
                                    label = {
                                        Text(
                                            text = category,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                if (isSearching || (showTrendingCovers && isTrendingLoading && trendingItems.isEmpty())) {
                    val liveStatusText = when {
                        isActiveSearch -> "Buscando «${searchQuery.trim().ifBlank { authorFilter }}»…"
                        else -> "Cargando portadas destacadas de «$selectedDiscoveryCategory»…"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = liveStatusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                } else if (showTrendingCovers) {
                    Text(
                        text = "Tendencias ($selectedDiscoveryCategory) · Toca una portada para buscarla y descargarla (${trendingItems.size} títulos)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else if (!showCategoriesBrowse) {
                    val sourceTag = if (selectedSource != SearchProviderId.AUTO) " · ${selectedSource.displayName}" else ""
                    val paginationSubtitle = if (books.isNotEmpty()) {
                        "Resultados para «${searchQuery.trim().ifBlank { authorFilter }}»$sourceTag · Página $catalogPage (${books.size} ediciones)"
                    } else {
                        statusLabel
                    }
                    Text(
                        text = paginationSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        if (showCategoriesBrowse) {
            items(discoveryCategories, key = { "cat_$it" }) { category ->
                DiscoveryCategoryCard(
                    categoryTitle = category,
                    isSelected = selectedDiscoveryCategory == category,
                    onClick = {
                        onSelectDiscoveryCategory(category)
                        discoveryModeIndex = 0
                    }
                )
            }
        } else if (showTrendingCovers) {
            if (!isTrendingLoading && trendingItems.isEmpty()) {
                item(key = "trending_empty") {
                    HipatiaCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No se pudieron cargar las portadas de Tendencias ahora mismo. Usa el buscador superior o pulsa reintentar.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = onRefreshDiscoveryCatalog) {
                                Text("Reintentar")
                            }
                        }
                    }
                }
            } else {
                items(trendingRows, key = { row -> "tr_${row.first().id}" }) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { item ->
                            TrendingCoverGridCard(
                                item = item,
                                onClick = { onTrendingBookClick(item.title) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            if (!isSearching && books.isEmpty()) {
                item(key = "catalog_empty") {
                    HipatiaCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No se encontraron ediciones descargables para «${searchQuery.trim().ifBlank { authorFilter }}» en ${selectedSource.displayName}. Prueba a cambiar el selector de fuente superior (p. ej. Z-Library o Anna's Archive) o revisa los filtros.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(books, key = { it.id }) { book ->
                val bookRatingKey = remember(book.id, book.md5Hash, book.title, book.author) {
                    BookRatingKey.from(book.md5Hash, book.title, book.author)
                }
                val isInFutureReads = remember(bookRatingKey, futureReadsKeys) {
                    futureReadsKeys.contains(bookRatingKey)
                }
                val isSelectedForPoll = isPollPickerMode && (
                    pollPickerSelectedKeys.contains(book.id) ||
                        pollPickerSelectedKeys.contains(bookRatingKey)
                    )
                LibraryBookCard(
                    book = book,
                    badgeText = book.genre,
                    showRating = book.clubRating != null,
                    showSourceTag = true,
                    showDownloadActions = true,
                    progressDisplayMode = progressDisplayMode,
                    isDownloading = downloadingBookIds.contains(book.id),
                    isOpeningReader = openingReaderBookId == book.id,
                    isExporting = isExportingBook,
                    isInFutureReads = isInFutureReads,
                    isPollPickerMode = isPollPickerMode,
                    isPollSelected = isSelectedForPoll,
                    pollPickerActionLabel = pollPickerActionLabel,
                    onSelectForPoll = { onSelectBookForPoll(book) },
                    onToggleFutureReads = { onToggleFutureReads(book) },
                    onOpenBookListPicker = { onOpenBookListPicker(book) },
                    onBookClick = { onBookClick(book) },
                    onOpenReaderClick = { onOpenReaderClick(book) },
                    onOpenExternalReaderClick = { onOpenExternalReaderClick(book) },
                    onDeleteLocalBookClick = { onDeleteLocalBookClick(book) },
                    onDownloadOrExportClick = {
                        if (book.isDownloaded) {
                            onExportBookClick(book, book.availableFormats.firstOrNull() ?: "EPUB")
                        } else {
                            onDownloadBookClick(book)
                        }
                    }
                )
            }

            if (isActiveSearch && (hasMoreRemotePages || isLoadingNextPage) && !isSearching) {
                item(key = "catalog_load_next_page") {
                    OutlinedButton(
                        onClick = onLoadNextCatalogPage,
                        enabled = !isLoadingNextPage,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 12.dp)
                    ) {
                        if (isLoadingNextPage) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Cargando página ${catalogPage + 1}…",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Cargar página ${catalogPage + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun TrendingCoverGridCard(
    item: ShadowCatalogRepository.TrendingCoverItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BookCoverThumbnail(
            coverUrl = item.coverUrl,
            title = item.title,
            pages = 0,
            fileSizeLabel = "Buscar",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = item.author,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DiscoveryPelletToggle(
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                0 to ("Tendencias" to Icons.AutoMirrored.Outlined.TrendingUp),
                1 to ("Categorías" to Icons.Outlined.Category)
            ).forEach { (idx, labelAndIcon) ->
                val isSelected = selectedIndex == idx
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "pelletBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "pelletContent"
                )
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bgColor)
                        .clickable { onSelectIndex(idx) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = labelAndIcon.second,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = labelAndIcon.first,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoveryCategoryCard(
    categoryTitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val description = when (categoryTitle) {
        "Populares" -> "Selección rotatoria de obras más leídas y destacadas del catálogo."
        "Fantasía y Sci-Fi" -> "Mundos fantásticos, sagas épicas y ciencia ficción clásica y moderna."
        "Clásicos" -> "Obras maestras universales y literatura hispánica imprescindible."
        "Filosofía e Historia" -> "Ensayo filosófico, historia antigua y pensamiento crítico."
        "Misterio y Novela" -> "Intriga, novela negra, suspense y narrativa contemporánea."
        "Romance" -> "Narrativa romántica contemporánea, histórica y éxitos recientes."
        "Terror y Suspense" -> "Relatos de horror, ficción gótica y thriller psicológico."
        "Ciencia y Tecnología" -> "Divulgación científica, informática, física y ensayo técnico."
        else -> "Explora ediciones disponibles en EPUB y PDF de $categoryTitle."
    }

    HipatiaCard(
        selected = isSelected,
        onClick = onClick,
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = categoryTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(HipatiaTextSpacing.titleToDescription))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AdvancedCatalogFiltersPanel(
    selectedSource: SearchProviderId,
    onSourceChange: (SearchProviderId) -> Unit,
    selectedLanguage: String,
    onLanguageChange: (String) -> Unit,
    selectedFileType: String,
    onFileTypeChange: (String) -> Unit,
    selectedYear: String,
    onYearChange: (String) -> Unit,
    selectedSort: String,
    onSortChange: (String) -> Unit,
    authorFilter: String,
    onAuthorFilterChange: (String) -> Unit,
    publisherFilter: String,
    onPublisherFilterChange: (String) -> Unit,
    activeFilterCount: Int,
    onResetFilters: () -> Unit
) {
    HipatiaCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filtros avanzados",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (activeFilterCount > 0) {
                    TextButton(
                        onClick = onResetFilters,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Limpiar ($activeFilterCount)")
                    }
                }
            }

            // Selector de Fuente
            Text(
                text = "Fuente",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SearchProviderId.entries.forEach { provider ->
                    FilterChip(
                        selected = selectedSource == provider,
                        onClick = { onSourceChange(provider) },
                        label = {
                            Text(
                                text = provider.displayName,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterDropdownField(
                    label = "Idioma",
                    selectedValue = selectedLanguage,
                    options = LANGUAGE_FILTER_OPTIONS,
                    onValueSelected = onLanguageChange,
                    modifier = Modifier.weight(1f)
                )
                FilterDropdownField(
                    label = "Formato",
                    selectedValue = selectedFileType,
                    options = FILE_TYPE_FILTER_OPTIONS,
                    onValueSelected = onFileTypeChange,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterDropdownField(
                    label = "Año",
                    selectedValue = selectedYear,
                    options = YEAR_FILTER_OPTIONS,
                    onValueSelected = onYearChange,
                    modifier = Modifier.weight(1f)
                )
                FilterDropdownField(
                    label = "Orden",
                    selectedValue = selectedSort,
                    options = SORT_FILTER_OPTIONS,
                    onValueSelected = onSortChange,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = authorFilter,
                    onValueChange = onAuthorFilterChange,
                    label = { Text("Autor") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = publisherFilter,
                    onValueChange = onPublisherFilterChange,
                    label = { Text("Editorial") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDropdownField(
    label: String,
    selectedValue: String,
    options: List<String>,
    onValueSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        expanded = false
                        onValueSelected(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun LibraryBookCard(
    book: BookUiModel,
    badgeText: String,
    showRating: Boolean,
    showSourceTag: Boolean = true,
    showDownloadActions: Boolean,
    progressDisplayMode: ProgressDisplayMode,
    isDownloading: Boolean = false,
    isOpeningReader: Boolean = false,
    isExporting: Boolean = false,
    isInFutureReads: Boolean = false,
    isPollPickerMode: Boolean = false,
    isPollSelected: Boolean = false,
    pollPickerActionLabel: String = "Seleccionar",
    onSelectForPoll: () -> Unit = {},
    onToggleFutureReads: () -> Unit = {},
    onOpenBookListPicker: () -> Unit = {},
    onBookClick: () -> Unit,
    onOpenReaderClick: () -> Unit,
    onOpenExternalReaderClick: () -> Unit,
    onDeleteLocalBookClick: () -> Unit,
    onDownloadOrExportClick: () -> Unit
) {
    val isBusyForBook = isDownloading || isOpeningReader

    HipatiaCard(
        onClick = onBookClick,
        enabled = !isOpeningReader,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                BookCoverThumbnail(
                    coverUrl = book.coverUrl,
                    title = book.title,
                    pages = book.pages,
                    fileSizeLabel = book.fileSizeLabel,
                    modifier = Modifier.size(width = 74.dp, height = 108.dp)
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (showSourceTag && book.sourceLabel.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = book.sourceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (showRating && book.clubRating != null) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = book.clubRating.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.width(2.dp))
                            }
                            if (!isPollPickerMode) {
                                IconButton(
                                    onClick = onToggleFutureReads,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isInFutureReads) {
                                            Icons.Filled.BookmarkAdded
                                        } else {
                                            Icons.Outlined.BookmarkAdd
                                        },
                                        contentDescription = if (isInFutureReads) {
                                            "Quitar de Futuras lecturas"
                                        } else {
                                            "Guardar en Futuras lecturas"
                                        },
                                        tint = if (isInFutureReads) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenBookListPicker,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                        contentDescription = "Añadir a lista",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val pagesDetail = if (book.pages > 0) " · ${book.pages} págs." else ""
                    Text(
                        text = "${book.author} · ${book.languageLabel}$pagesDetail",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = com.uncamporojo.hipatia.domain.library.LibrarySanitizer.stripHtmlAndNormalize(
                            book.synopsis,
                            book.synopsis
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (isDownloading) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    } else if (book.personalProgressFraction > 0f) {
                        val badgeValue = formatReadingProgressBadge(
                            progressFraction = book.personalProgressFraction,
                            totalPages = book.pages,
                            mode = progressDisplayMode,
                            includeRemaining = false
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tu lectura",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = badgeValue,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        LinearProgressIndicator(
                            progress = { book.personalProgressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }

            if (showDownloadActions) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        book.availableFormats.take(2).forEach { format ->
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FilePresent,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = format,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isPollPickerMode) {
                            if (isPollSelected) {
                                FilledTonalButton(onClick = onSelectForPoll) {
                                    Text("Añadido ✓")
                                }
                            } else {
                                Button(onClick = onSelectForPoll) {
                                    Text(pollPickerActionLabel)
                                }
                            }
                        } else {
                            if (book.isDownloaded) {
                                IconButton(
                                    onClick = onDeleteLocalBookClick,
                                    enabled = !isBusyForBook,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Eliminar descarga",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenExternalReaderClick,
                                    enabled = !isBusyForBook,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = "Abrir en lector externo",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onDownloadOrExportClick,
                                enabled = !isBusyForBook && !(book.isDownloaded && isExporting),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                if (isDownloading && !isOpeningReader) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Descargando…",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (book.isDownloaded) {
                                            Icons.Outlined.IosShare
                                        } else {
                                            Icons.Outlined.CloudDownload
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (book.isDownloaded) "Exportar" else "Descargar",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Button(
                                onClick = onOpenReaderClick,
                                enabled = !isBusyForBook,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                if (isOpeningReader) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Abriendo…",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoStories,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Lector",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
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

@Preview(showBackground = true)
@Composable
private fun LibraryScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        LibraryScreen(
            hasActiveClub = true,
            readBooks = HipatiaMockData.readBooks,
            downloadedBooks = HipatiaMockData.downloadedBooks,
            catalogBooks = HipatiaMockData.catalogBooks,
            onBookClick = {}
        )
    }
}
