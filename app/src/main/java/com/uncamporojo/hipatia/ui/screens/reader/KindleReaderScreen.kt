package com.uncamporojo.hipatia.ui.screens.reader

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.fragment.compose.AndroidFragment
import androidx.fragment.compose.rememberFragmentState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.uncamporojo.hipatia.data.local.ExternalReaderHelper
import com.uncamporojo.hipatia.data.local.HipatiaPreferencesManager
import com.uncamporojo.hipatia.data.reader.BlueLightFilterActivationResult
import com.uncamporojo.hipatia.data.reader.OpenedReadiumBook
import com.uncamporojo.hipatia.data.reader.ReaderBlueLightFilterController
import com.uncamporojo.hipatia.data.reader.ReadiumBookOpener
import com.uncamporojo.hipatia.data.reader.ReadiumPreferencesMapper
import com.uncamporojo.hipatia.data.reader.ReadiumTtsBridge
import com.uncamporojo.hipatia.data.reader.TtsUiState
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.KindleBookmark
import com.uncamporojo.hipatia.ui.model.KindleHighlightQuote
import com.uncamporojo.hipatia.ui.model.ProgressDisplayMode
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import com.uncamporojo.hipatia.ui.model.formatReadingProgressBadge
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.adapter.pdfium.navigator.PdfiumSettings
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.Navigator
import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.pdf.PdfNavigatorFactory
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.publication.services.search.isSearchable
import org.readium.r2.shared.util.AbsoluteUrl
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private const val DECORATION_GROUP_HIGHLIGHTS = "highlights"
private const val MENU_ID_HIGHLIGHT = 9001
private const val MENU_ID_SHARE_CLUB = 9002

/**
 * Lector digital de Hipatia reconstruido sobre Readium Mobile 3.4.0 (`EpubNavigatorFragment`,
 * `PdfNavigatorFragment`, `DecorableNavigator` y `ReadiumTtsBridge`).
 */
@OptIn(ExperimentalReadiumApi::class)
@Composable
fun KindleReaderScreen(
    book: BookUiModel,
    initialReaderState: ReaderBookState,
    hasActiveClub: Boolean,
    isAppDarkTheme: Boolean = false,
    progressDisplayMode: ProgressDisplayMode = ProgressDisplayMode.PERCENTAGE,
    blueLightFilterEnabled: Boolean = true,
    onBlueLightFilterChange: (Boolean) -> Unit = {},
    onStateChanged: (ReaderBookState) -> Unit,
    onShareHighlightToClub: (KindleHighlightQuote) -> Unit,
    onCloseReader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isInPreview = LocalInspectionMode.current
    if (isInPreview) {
        ReaderPreviewPlaceholder(
            bookTitle = book.title,
            onCloseReader = onCloseReader,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val fragmentActivity = remember(context) { context.findFragmentActivity() }
    val preferencesManager = remember(context) { HipatiaPreferencesManager(context) }

    var blueLightFilterResult by remember {
        mutableStateOf<BlueLightFilterActivationResult?>(null)
    }
    DisposableEffect(blueLightFilterEnabled, lifecycleOwner) {
        val currentResultRef = arrayOfNulls<BlueLightFilterActivationResult>(1)

        fun applyFilterIfEnabled() {
            if (!blueLightFilterEnabled) {
                ReaderBlueLightFilterController.restoreSystemState(context, currentResultRef[0])
                currentResultRef[0] = null
                blueLightFilterResult = null
            } else if (currentResultRef[0] == null) {
                val result = ReaderBlueLightFilterController.activateForReader(context)
                currentResultRef[0] = result
                blueLightFilterResult = result
            }
        }

        fun restoreFilter() {
            ReaderBlueLightFilterController.restoreSystemState(context, currentResultRef[0])
            currentResultRef[0] = null
            blueLightFilterResult = null
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            applyFilterIfEnabled()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> applyFilterIfEnabled()
                Lifecycle.Event.ON_STOP -> restoreFilter()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            restoreFilter()
        }
    }
    val bookOpener = remember(context) { ReadiumBookOpener(context) }
    val ttsBridge = remember(context) {
        ReadiumTtsBridge(context.applicationContext as Application)
    }
    val ttsState by ttsBridge.uiState.collectAsState()

    var readerState by remember(book.id) {
        mutableStateOf(
            initialReaderState.copy(
                bookId = book.id,
                bookTitle = initialReaderState.bookTitle.ifBlank { book.title },
                bookAuthor = initialReaderState.bookAuthor.ifBlank { book.author },
                bookGenre = initialReaderState.bookGenre.ifBlank { book.genre },
                bookSynopsis = initialReaderState.bookSynopsis.ifBlank { book.synopsis },
                bookCoverUrl = initialReaderState.bookCoverUrl ?: book.coverUrl,
                bookSourceLabel = initialReaderState.bookSourceLabel.ifBlank { book.sourceLabel },
                bookMirrorUrls = initialReaderState.bookMirrorUrls.ifEmpty { book.mirrorUrls }
            )
        )
    }

    val hasLocalPdfFile = remember(book.id, book.localPdfPath) {
        !book.localPdfPath.isNullOrBlank() && File(book.localPdfPath).exists()
    }
    val hasLocalEpubFile = remember(book.id, book.localEpubPath) {
        !book.localEpubPath.isNullOrBlank() && File(book.localEpubPath).exists()
    }
    val canSwitchFormat = hasLocalEpubFile && hasLocalPdfFile

    var activeFormatOverride by rememberSaveable(book.id) {
        mutableStateOf(initialReaderState.preferredFormat)
    }

    var openedBook by remember(book.id, activeFormatOverride) {
        mutableStateOf<OpenedReadiumBook?>(null)
    }
    var resolvedInitialLocator by remember(book.id, activeFormatOverride) {
        mutableStateOf<Locator?>(null)
    }
    var totalPositions by remember(book.id, activeFormatOverride) {
        mutableIntStateOf(initialReaderState.totalPages.coerceAtLeast(1))
    }
    var openError by remember(book.id, activeFormatOverride) {
        mutableStateOf<String?>(null)
    }
    var isOpening by remember(book.id, activeFormatOverride) {
        mutableStateOf(true)
    }
    var openAttemptCounter by remember(book.id) { mutableIntStateOf(0) }

    var activeNavigator by remember(book.id, activeFormatOverride) {
        mutableStateOf<Navigator?>(null)
    }
    var currentLocator by remember(book.id, activeFormatOverride) {
        mutableStateOf<Locator?>(null)
    }

    var isHudVisible by remember(book.id) { mutableStateOf(true) }
    var viewportWidthPx by remember { mutableIntStateOf(1080) }
    var isTypographySheetOpen by remember { mutableStateOf(false) }
    var isNotebookSheetOpen by remember { mutableStateOf(false) }
    var isSearchSheetOpen by remember { mutableStateOf(false) }
    var isTtsBarVisible by remember(book.id) { mutableStateOf(false) }
    var isMoreMenuExpanded by remember { mutableStateOf(false) }
    var externalReaderError by remember(book.id) { mutableStateOf<String?>(null) }

    var pendingNewHighlightLocator by remember { mutableStateOf<Locator?>(null) }
    var editingHighlight by remember { mutableStateOf<KindleHighlightQuote?>(null) }
    var previewImageBytes by remember { mutableStateOf<ByteArray?>(null) }

    var showHelpOverlay by remember(book.id) {
        mutableStateOf(!preferencesManager.hasSeenReaderTutorial())
    }
    val dismissHelpOverlay: () -> Unit = {
        preferencesManager.setHasSeenReaderTutorial(true)
        showHelpOverlay = false
    }

    // Abrir la publicación con ReadiumBookOpener
    LaunchedEffect(book.id, activeFormatOverride, openAttemptCounter) {
        isOpening = true
        openError = null
        activeNavigator = null
        ttsBridge.stop()

        val result = bookOpener.openBook(book, preferredFormat = activeFormatOverride)
        result.fold(
            onSuccess = { opened ->
                val positions = runCatching { opened.publication.positions() }.getOrDefault(emptyList())
                val positionsCount = positions.size.coerceAtLeast(1)

                val savedLocator = readerState.readiumLocatorJson
                    ?.takeIf { it.isNotBlank() }
                    ?.let { json -> runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() }

                val initialLoc = savedLocator ?: when {
                    readerState.personalProgressFraction <= 0f -> null
                    positions.isNotEmpty() &&
                        positions.size == readerState.totalPages &&
                        readerState.lastPageIndex in positions.indices -> {
                        positions[readerState.lastPageIndex]
                    }
                    else -> {
                        runCatching {
                            opened.publication.locateProgression(
                                readerState.personalProgressFraction.toDouble().coerceIn(0.0, 1.0)
                            )
                        }.getOrNull()
                    }
                }

                totalPositions = positionsCount
                resolvedInitialLocator = initialLoc
                currentLocator = initialLoc
                openedBook = opened
                isOpening = false
            },
            onFailure = { error ->
                openError = error.message ?: "No se pudo abrir la publicación."
                isOpening = false
            }
        )
    }

    // Cerrar Publication y TTS al salir
    DisposableEffect(openedBook) {
        val bookToClose = openedBook
        onDispose {
            runCatching { bookToClose?.publication?.close() }
        }
    }

    DisposableEffect(ttsBridge) {
        onDispose {
            ttsBridge.close()
        }
    }

    // Persistir estado actualizado
    val currentOnStateChanged by rememberUpdatedState(onStateChanged)
    val currentReaderState by rememberUpdatedState(readerState)

    LaunchedEffect(readerState) {
        currentOnStateChanged(readerState)
    }

    DisposableEffect(book.id) {
        onDispose {
            currentOnStateChanged(currentReaderState)
        }
    }

    val updateReaderState: ((ReaderBookState) -> ReaderBookState) -> Unit = { transform ->
        val updated = transform(readerState)
        readerState = updated
        preferencesManager.setReaderPaperTheme(updated.readerPaperTheme)
        preferencesManager.setReaderFontFamily(updated.fontFamilyKey)
        preferencesManager.setReaderFontScale(updated.fontScale)
        preferencesManager.setReaderLineHeight(updated.lineHeight)
        preferencesManager.setReaderPageMargins(updated.pageMargins)
        preferencesManager.setReaderPublisherStyles(updated.publisherStyles)
        preferencesManager.setReaderScrollMode(updated.scrollMode)
        preferencesManager.setReaderTextAlign(updated.textAlign)
    }

    // Aplicar preferencias en caliente al Navigator activo
    LaunchedEffect(
        activeNavigator,
        readerState.readerPaperTheme,
        readerState.fontFamilyKey,
        readerState.fontScale,
        readerState.lineHeight,
        readerState.pageMargins,
        readerState.publisherStyles,
        readerState.scrollMode,
        readerState.textAlign,
        isAppDarkTheme
    ) {
        when (val nav = activeNavigator) {
            is EpubNavigatorFragment -> {
                nav.submitPreferences(
                    ReadiumPreferencesMapper.toEpubPreferences(readerState, isAppDarkTheme)
                )
            }
            is PdfNavigatorFragment<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                (nav as PdfNavigatorFragment<PdfiumSettings, PdfiumPreferences>).submitPreferences(
                    ReadiumPreferencesMapper.toPdfPreferences(readerState)
                )
            }
        }
    }

    // Inyectar CSS ligero de salvaguarda en el documento EPUB actual para imágenes/figuras
    // y para que el interlineado personalizado prevalezca sobre reglas de autor en p/span.
    LaunchedEffect(
        activeNavigator,
        currentLocator?.href,
        readerState.fontScale,
        readerState.lineHeight,
        readerState.pageMargins,
        readerState.publisherStyles,
        readerState.fontFamilyKey
    ) {
        val epubNav = activeNavigator as? EpubNavigatorFragment ?: return@LaunchedEffect
        val effectivePublisherStyles = ReadiumPreferencesMapper.resolveEffectivePublisherStyles(readerState)
        val mediaRules = "img, svg { max-width: 100% !important; max-height: 82vh !important; width: auto !important; height: auto !important; object-fit: contain !important; break-inside: avoid !important; } " +
            "figure { max-width: 100% !important; max-height: 90vh !important; break-inside: avoid !important; }"
        val lineHeightRule = if (!effectivePublisherStyles) {
            val formattedLineHeight = String.format(
                Locale.US,
                "%.2f",
                readerState.lineHeight.coerceIn(1.0f, 2.5f)
            )
            " body, p, div, li, blockquote, dd, dt, span { line-height: $formattedLineHeight !important; }"
        } else {
            ""
        }
        val cssLiteral = JSONObject.quote(mediaRules + lineHeightRule)
        val script = """
            (function() {
                var doc = document;
                if (!doc || !doc.head) return;
                var style = doc.getElementById('hipatia-epub-overrides');
                if (!style) {
                    style = doc.createElement('style');
                    style.id = 'hipatia-epub-overrides';
                    doc.head.appendChild(style);
                }
                style.textContent = $cssLiteral;
            })();
        """.trimIndent()
        runCatching { epubNav.evaluateJavascript(script) }
    }

    // Observar currentLocator del Navigator activo
    LaunchedEffect(activeNavigator, totalPositions) {
        val nav = activeNavigator ?: return@LaunchedEffect
        nav.currentLocator.collectLatest { locator ->
            currentLocator = locator
            val progression = (locator.locations.totalProgression ?: 0.0)
                .toFloat()
                .coerceIn(0f, 1f)
            val pageIdx = ((locator.locations.position ?: 1) - 1).coerceAtLeast(0)
            val json = runCatching { locator.toJSON().toString() }.getOrNull()
            readerState = readerState.copy(
                lastPageIndex = pageIdx,
                totalPages = totalPositions.coerceAtLeast(1),
                personalProgressFraction = progression,
                preferredFormat = if (openedBook?.isPdf == true) "PDF" else "EPUB",
                readiumLocatorJson = json ?: readerState.readiumLocatorJson,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    // Sincronizar subrayados con DecorableNavigator
    LaunchedEffect(activeNavigator, readerState.highlights) {
        val decorable = activeNavigator as? DecorableNavigator ?: return@LaunchedEffect
        val decorations = readerState.highlights.mapNotNull { quote ->
            val json = quote.locatorJson?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val locator = runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()
                ?: return@mapNotNull null
            val colorInt = runCatching {
                AndroidColor.parseColor(quote.highlightColorHex.ifBlank { "#F6D55C" })
            }.getOrDefault(AndroidColor.parseColor("#F6D55C"))
            Decoration(
                id = quote.id,
                locator = locator,
                style = Decoration.Style.Highlight(tint = colorInt)
            )
        }
        decorable.applyDecorations(decorations, DECORATION_GROUP_HIGHLIGHTS)
    }

    // Escuchar taps sobre decoraciones de subrayados
    DisposableEffect(activeNavigator) {
        val decorable = activeNavigator as? DecorableNavigator
        val listener = object : DecorableNavigator.Listener {
            override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
                val matched = currentReaderState.highlights.firstOrNull { it.id == event.decoration.id }
                    ?: return false
                editingHighlight = matched
                return true
            }
        }
        decorable?.addDecorationListener(DECORATION_GROUP_HIGHLIGHTS, listener)
        onDispose {
            decorable?.removeDecorationListener(listener)
        }
    }

    // Escuchar taps en el visor mediante InputListener de VisualNavigator
    DisposableEffect(activeNavigator) {
        val visualNav = activeNavigator as? VisualNavigator
        val inputListener = object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                val ratio = (event.point.x / viewportWidthPx.toFloat()).coerceIn(0f, 1f)
                return if (ratio in 0.25f..0.75f) {
                    isHudVisible = !isHudVisible
                    true
                } else {
                    false
                }
            }
        }
        visualNav?.addInputListener(inputListener)
        onDispose {
            visualNav?.removeInputListener(inputListener)
        }
    }

    val openBookInExternalApp: (String) -> Unit = { preferredFormat ->
        val pdfFile = book.localPdfPath?.let(::File)?.takeIf { it.exists() && it.isFile }
        val epubFile = book.localEpubPath?.let(::File)?.takeIf { it.exists() && it.isFile }
        val target = if (preferredFormat.equals("PDF", ignoreCase = true)) {
            pdfFile?.let { it to ExternalReaderHelper.MIME_PDF }
                ?: epubFile?.let { it to ExternalReaderHelper.MIME_EPUB }
        } else {
            epubFile?.let { it to ExternalReaderHelper.MIME_EPUB }
                ?: pdfFile?.let { it to ExternalReaderHelper.MIME_PDF }
        }
        if (target == null) {
            externalReaderError = "No hay archivo EPUB o PDF local disponible para abrir externamente."
        } else {
            val (file, mimeType) = target
            val savedPref = preferencesManager.getReaderPreferenceForFormat(mimeType)
            val targetPkg = if (savedPref == ExternalReaderHelper.READER_INTERNAL) {
                ExternalReaderHelper.READER_ASK
            } else {
                savedPref
            }
            val res = ExternalReaderHelper.openBookExternally(context, file, mimeType, targetPkg)
            externalReaderError = res.exceptionOrNull()?.message
        }
    }

    val closeReaderSafely: () -> Unit = {
        ttsBridge.stop()
        currentOnStateChanged(currentReaderState)
        onCloseReader()
    }

    BackHandler(enabled = !showHelpOverlay, onBack = closeReaderSafely)
    BackHandler(enabled = showHelpOverlay, onBack = dismissHelpOverlay)

    val isBookmarkedHere = remember(readerState.bookmarks, currentLocator) {
        val loc = currentLocator ?: return@remember false
        readerState.bookmarks.any { bm ->
            val bmLoc = bm.locatorJson?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }
            if (bmLoc != null) {
                bmLoc.href == loc.href &&
                    kotlin.math.abs((bmLoc.locations.totalProgression ?: 0.0) - (loc.locations.totalProgression ?: 0.0)) < 0.008
            } else {
                bm.pageIndex == readerState.lastPageIndex
            }
        }
    }

    val toggleBookmarkAtCurrent: () -> Unit = {
        val loc = currentLocator
        if (loc != null) {
            val existing = readerState.bookmarks.firstOrNull { bm ->
                val bmLoc = bm.locatorJson?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }
                if (bmLoc != null) {
                    bmLoc.href == loc.href &&
                        kotlin.math.abs((bmLoc.locations.totalProgression ?: 0.0) - (loc.locations.totalProgression ?: 0.0)) < 0.008
                } else {
                    bm.pageIndex == readerState.lastPageIndex
                }
            }
            readerState = if (existing != null) {
                readerState.copy(bookmarks = readerState.bookmarks.filterNot { it.id == existing.id })
            } else {
                val pageNum = loc.locations.position ?: (readerState.lastPageIndex + 1)
                val pct = ((loc.locations.totalProgression ?: 0.0) * 100.0).roundToInt()
                val newBm = KindleBookmark(
                    id = "bm_${UUID.randomUUID().toString().take(8)}",
                    pageIndex = (pageNum - 1).coerceAtLeast(0),
                    chapterTitle = loc.title?.takeIf { it.isNotBlank() } ?: book.title,
                    locNumber = (pageNum * 18).coerceAtLeast(1),
                    createdAtLabel = "Pág. $pageNum · $pct%",
                    locatorJson = runCatching { loc.toJSON().toString() }.getOrNull()
                )
                readerState.copy(bookmarks = listOf(newBm) + readerState.bookmarks)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportWidthPx = it.width.coerceAtLeast(1) }
    ) {
        when {
            isOpening -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Abriendo «${book.title}»…",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            openError != null || openedBook == null || fragmentActivity == null -> {
                ReaderErrorState(
                    bookTitle = book.title,
                    errorMessage = openError ?: "No se pudo inicializar el visor.",
                    canOpenExternal = hasLocalEpubFile || hasLocalPdfFile,
                    onRetry = { openAttemptCounter++ },
                    onOpenExternal = { openBookInExternalApp(activeFormatOverride) },
                    onBack = closeReaderSafely
                )
            }

            else -> {
                val bookOpened = openedBook!!
                val handleExternalOrImageLink: (AbsoluteUrl) -> Unit = { url ->
                    val raw = url.toString()
                    val lower = raw.lowercase()
                    if (lower.endsWith(".png") || lower.endsWith(".jpg") ||
                        lower.endsWith(".jpeg") || lower.endsWith(".webp") ||
                        lower.endsWith(".gif") || lower.endsWith(".svg")
                    ) {
                        scope.launch {
                            val bytes = bookOpener.readResourceBytes(bookOpened.publication, raw)
                            if (bytes != null) {
                                previewImageBytes = bytes
                            }
                        }
                    }
                }

                val epubListener = remember(bookOpened.publication) {
                    object : EpubNavigatorFragment.Listener {
                        override fun onExternalLinkActivated(url: AbsoluteUrl) {
                            handleExternalOrImageLink(url)
                        }
                    }
                }

                val pdfListener = remember(bookOpened.publication) {
                    object : PdfNavigatorFragment.Listener {}
                }

                val selectionActionModeCallback = remember(bookOpened.publication, hasActiveClub) {
                    object : ActionMode.Callback {
                        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                            menu.add(Menu.NONE, MENU_ID_HIGHLIGHT, 0, "Subrayar")
                            if (hasActiveClub) {
                                menu.add(Menu.NONE, MENU_ID_SHARE_CLUB, 1, "Citar en Club")
                            }
                            return true
                        }

                        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

                        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                            if (item.itemId == MENU_ID_HIGHLIGHT || item.itemId == MENU_ID_SHARE_CLUB) {
                                val epubNav = activeNavigator as? EpubNavigatorFragment ?: return false
                                scope.launch {
                                    val selection = epubNav.currentSelection()
                                    epubNav.clearSelection()
                                    if (selection != null) {
                                        pendingNewHighlightLocator = selection.locator
                                    }
                                    mode.finish()
                                }
                                return true
                            }
                            return false
                        }

                        override fun onDestroyActionMode(mode: ActionMode) = Unit
                    }
                }

                val fragmentFactory = remember(bookOpened.publication, resolvedInitialLocator) {
                    if (bookOpened.isPdf) {
                        PdfNavigatorFactory(
                            publication = bookOpened.publication,
                            pdfEngineProvider = PdfiumEngineProvider()
                        ).createFragmentFactory(
                            initialLocator = resolvedInitialLocator,
                            listener = pdfListener,
                            initialPreferences = ReadiumPreferencesMapper.toPdfPreferences(readerState)
                        )
                    } else {
                        EpubNavigatorFactory(
                            publication = bookOpened.publication,
                            configuration = ReadiumPreferencesMapper.buildEpubFactoryConfiguration()
                        ).createFragmentFactory(
                            initialLocator = resolvedInitialLocator,
                            listener = epubListener,
                            initialPreferences = ReadiumPreferencesMapper.toEpubPreferences(
                                readerState,
                                isAppDarkTheme
                            ),
                            configuration = ReadiumPreferencesMapper.buildEpubNavigatorConfiguration().apply {
                                this.selectionActionModeCallback = selectionActionModeCallback
                            }
                        )
                    }
                }

                val paperColors = remember(readerState.readerPaperTheme, isAppDarkTheme) {
                    ReadiumPreferencesMapper.resolvePaperColors(readerState, isAppDarkTheme)
                }
                val viewerBackgroundColor = if (bookOpened.isPdf) {
                    MaterialTheme.colorScheme.background
                } else {
                    Color(paperColors.backgroundColorInt)
                }
                val verticalReadingPadding = if (bookOpened.isPdf) {
                    0.dp
                } else {
                    val normalizedMargins = (readerState.pageMargins.coerceIn(0.5f, 2.0f) - 0.5f) / 1.5f
                    (28f + normalizedMargins * 24f).dp
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(viewerBackgroundColor)
                ) {
                    key(bookOpened.publication, bookOpened.isPdf) {
                        fragmentActivity.supportFragmentManager.fragmentFactory = fragmentFactory
                        val fragmentState = rememberFragmentState()
                        val navigatorModifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(vertical = verticalReadingPadding)

                        if (bookOpened.isPdf) {
                            @Suppress("UNCHECKED_CAST")
                            val pdfFragmentClass = PdfNavigatorFragment::class.java as Class<PdfNavigatorFragment<PdfiumSettings, PdfiumPreferences>>
                            AndroidFragment<PdfNavigatorFragment<PdfiumSettings, PdfiumPreferences>>(
                                clazz = pdfFragmentClass,
                                fragmentState = fragmentState,
                                modifier = navigatorModifier,
                                onUpdate = { fragment ->
                                    activeNavigator = fragment
                                    ttsBridge.attachNavigator(fragment)
                                }
                            )
                        } else {
                            AndroidFragment<EpubNavigatorFragment>(
                                clazz = EpubNavigatorFragment::class.java,
                                fragmentState = fragmentState,
                                modifier = navigatorModifier,
                                onUpdate = { fragment ->
                                    activeNavigator = fragment
                                    ttsBridge.attachNavigator(fragment)
                                }
                            )
                        }
                    }
                }

                // HUD Superior
                AnimatedVisibility(
                    visible = isHudVisible,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    ReaderHudTopBar(
                        chapterTitle = currentLocator?.title?.takeIf { it.isNotBlank() } ?: book.title,
                        bookTitle = book.title,
                        isPdf = bookOpened.isPdf,
                        isSearchable = bookOpened.publication.isSearchable,
                        isBookmarked = isBookmarkedHere,
                        isTtsActive = ttsState.isPlaying || ttsState.isPaused || isTtsBarVisible,
                        canSwitchFormat = canSwitchFormat,
                        canOpenExternally = hasLocalEpubFile || hasLocalPdfFile,
                        isMoreMenuExpanded = isMoreMenuExpanded,
                        onSetMoreMenuExpanded = { isMoreMenuExpanded = it },
                        onBack = closeReaderSafely,
                        onOpenSearch = { isSearchSheetOpen = true },
                        onToggleTts = {
                            if (isTtsBarVisible) {
                                isTtsBarVisible = false
                                ttsBridge.stop()
                            } else {
                                isTtsBarVisible = true
                                scope.launch {
                                    ttsBridge.start(
                                        publication = bookOpened.publication,
                                        startLocator = currentLocator ?: resolvedInitialLocator,
                                        navigator = activeNavigator
                                    )
                                }
                            }
                        },
                        onToggleBookmark = toggleBookmarkAtCurrent,
                        onOpenNotebook = { isNotebookSheetOpen = true },
                        onOpenTypography = { isTypographySheetOpen = true },
                        onSwitchFormat = {
                            activeFormatOverride = if (bookOpened.isPdf) "EPUB" else "PDF"
                        },
                        onOpenExternalReader = {
                            currentOnStateChanged(currentReaderState)
                            openBookInExternalApp(if (bookOpened.isPdf) "PDF" else "EPUB")
                        },
                        onOpenTutorial = { showHelpOverlay = true }
                    )
                }

                // Barra flotante TTS + HUD Inferior
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    if (!externalReaderError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = externalReaderError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { externalReaderError = null }) {
                                    Text("OK")
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isTtsBarVisible && !bookOpened.isPdf) {
                        ReaderTtsFloatingBar(
                            ttsState = ttsState,
                            onPlayPause = {
                                if (ttsState.isPlaying) ttsBridge.pause()
                                else if (ttsState.isPaused) ttsBridge.resume()
                                else scope.launch {
                                    ttsBridge.start(
                                        publication = bookOpened.publication,
                                        startLocator = currentLocator,
                                        navigator = activeNavigator
                                    )
                                }
                            },
                            onStop = {
                                ttsBridge.stop()
                                isTtsBarVisible = false
                            },
                            onPrevious = { ttsBridge.previousSentence() },
                            onNext = { ttsBridge.nextSentence() },
                            onSelectSpeed = { ttsBridge.setSpeed(it) }
                        )
                    }

                    AnimatedVisibility(
                        visible = isHudVisible,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it }
                    ) {
                        val progressFraction = (currentLocator?.locations?.totalProgression
                            ?: readerState.personalProgressFraction.toDouble())
                            .toFloat()
                            .coerceIn(0f, 1f)
                        ReaderHudBottomBar(
                            progressFraction = progressFraction,
                            totalPositions = totalPositions,
                            progressDisplayMode = progressDisplayMode,
                            onSeekToFraction = { fraction ->
                                scope.launch {
                                    val target = bookOpened.publication.locateProgression(
                                        fraction.toDouble().coerceIn(0.0, 1.0)
                                    )
                                    if (target != null) {
                                        activeNavigator?.go(target, animated = false)
                                    }
                                }
                            }
                        )
                    }
                }

                // Sheets y Diálogos
                if (isTypographySheetOpen) {
                    ReaderTypographySheet(
                        readerState = readerState,
                        isPdf = bookOpened.isPdf,
                        blueLightFilterEnabled = blueLightFilterEnabled,
                        onBlueLightFilterChange = onBlueLightFilterChange,
                        onUpdateState = updateReaderState,
                        onDismiss = { isTypographySheetOpen = false }
                    )
                }

                if (isNotebookSheetOpen) {
                    ReaderNotebookSheet(
                        tableOfContents = bookOpened.tableOfContents,
                        activeChapterHref = currentLocator?.href?.toString(),
                        bookmarks = readerState.bookmarks,
                        highlights = readerState.highlights,
                        hasActiveClub = hasActiveClub,
                        onJumpToLink = { link ->
                            activeNavigator?.go(link, animated = true)
                            isNotebookSheetOpen = false
                        },
                        onJumpToBookmark = { bm ->
                            val target = bm.locatorJson?.let { json ->
                                runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()
                            }
                            if (target != null) {
                                activeNavigator?.go(target, animated = true)
                            }
                            isNotebookSheetOpen = false
                        },
                        onDeleteBookmark = { bm ->
                            readerState = readerState.copy(
                                bookmarks = readerState.bookmarks.filterNot { it.id == bm.id }
                            )
                        },
                        onJumpToHighlight = { hl ->
                            val target = hl.locatorJson?.let { json ->
                                runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()
                            }
                            if (target != null) {
                                activeNavigator?.go(target, animated = true)
                            }
                            isNotebookSheetOpen = false
                        },
                        onEditHighlight = { hl ->
                            isNotebookSheetOpen = false
                            editingHighlight = hl
                        },
                        onShareHighlightToClub = { hl ->
                            onShareHighlightToClub(hl)
                            readerState = readerState.copy(
                                highlights = readerState.highlights.map {
                                    if (it.id == hl.id) it.copy(isSharedToClub = true) else it
                                }
                            )
                        },
                        onDismiss = { isNotebookSheetOpen = false }
                    )
                }

                if (isSearchSheetOpen) {
                    ReaderSearchSheet(
                        publication = bookOpened.publication,
                        bookOpener = bookOpener,
                        onSelectLocator = { locator ->
                            activeNavigator?.go(locator, animated = true)
                        },
                        onDismiss = { isSearchSheetOpen = false }
                    )
                }

                pendingNewHighlightLocator?.let { selLocator ->
                    val quoteText = selLocator.text.highlight.orEmpty().trim()
                    val chapter = selLocator.title?.takeIf { it.isNotBlank() }
                        ?: currentLocator?.title
                        ?: book.title
                    ReaderHighlightCreateDialog(
                        initialQuoteText = quoteText,
                        chapterTitle = chapter,
                        hasActiveClub = hasActiveClub,
                        onDismiss = { pendingNewHighlightLocator = null },
                        onSave = { finalQuote, note, colorHex, shareToClub ->
                            val pageNum = selLocator.locations.position ?: (readerState.lastPageIndex + 1)
                            val newHighlight = KindleHighlightQuote(
                                id = "hl_${UUID.randomUUID().toString().take(8)}",
                                chapterTitle = chapter,
                                pageIndex = (pageNum - 1).coerceAtLeast(0),
                                locNumber = (pageNum * 18).coerceAtLeast(1),
                                quoteText = finalQuote.trim().ifBlank { "Cita en «${book.title}»" },
                                personalNote = note.trim(),
                                isSharedToClub = shareToClub && hasActiveClub,
                                locatorJson = runCatching { selLocator.toJSON().toString() }.getOrNull(),
                                highlightColorHex = colorHex
                            )
                            readerState = readerState.copy(
                                highlights = listOf(newHighlight) + readerState.highlights
                            )
                            if (shareToClub && hasActiveClub) {
                                onShareHighlightToClub(newHighlight)
                            }
                            pendingNewHighlightLocator = null
                        }
                    )
                }

                editingHighlight?.let { targetHl ->
                    ReaderHighlightDetailDialog(
                        highlight = targetHl,
                        hasActiveClub = hasActiveClub,
                        onDismiss = { editingHighlight = null },
                        onUpdate = { updatedNote, updatedColorHex ->
                            readerState = readerState.copy(
                                highlights = readerState.highlights.map {
                                    if (it.id == targetHl.id) {
                                        it.copy(
                                            personalNote = updatedNote.trim(),
                                            highlightColorHex = updatedColorHex
                                        )
                                    } else {
                                        it
                                    }
                                }
                            )
                            editingHighlight = null
                        },
                        onShareToClub = {
                            onShareHighlightToClub(targetHl)
                            readerState = readerState.copy(
                                highlights = readerState.highlights.map {
                                    if (it.id == targetHl.id) it.copy(isSharedToClub = true) else it
                                }
                            )
                            editingHighlight = null
                        },
                        onDelete = {
                            readerState = readerState.copy(
                                highlights = readerState.highlights.filterNot { it.id == targetHl.id }
                            )
                            editingHighlight = null
                        }
                    )
                }

                previewImageBytes?.let { bytes ->
                    ReaderImagePreviewDialog(
                        imageBytes = bytes,
                        onDismiss = { previewImageBytes = null }
                    )
                }
            }
        }

        if (showHelpOverlay) {
            ReaderTutorialOverlay(
                isPdfMode = openedBook?.isPdf == true,
                onDismiss = dismissHelpOverlay
            )
        }

        if (blueLightFilterEnabled && blueLightFilterResult is BlueLightFilterActivationResult.InAppOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFA726).copy(alpha = 0.14f))
            )
        }
    }
}

@Composable
private fun ReaderHudTopBar(
    chapterTitle: String,
    bookTitle: String,
    isPdf: Boolean,
    isSearchable: Boolean,
    isBookmarked: Boolean,
    isTtsActive: Boolean,
    canSwitchFormat: Boolean,
    canOpenExternally: Boolean,
    isMoreMenuExpanded: Boolean,
    onSetMoreMenuExpanded: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleTts: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenNotebook: () -> Unit,
    onOpenTypography: () -> Unit,
    onSwitchFormat: () -> Unit,
    onOpenExternalReader: () -> Unit,
    onOpenTutorial: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Volver"
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = chapterTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (chapterTitle != bookTitle) {
                    Text(
                        text = bookTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!isPdf && isSearchable) {
                IconButton(onClick = onOpenSearch) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Buscar"
                    )
                }
            }

            if (!isPdf) {
                IconButton(onClick = onToggleTts) {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = "Lectura en voz alta",
                        tint = if (isTtsActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }

            IconButton(onClick = onToggleBookmark) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = "Marcador",
                    tint = if (isBookmarked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            IconButton(onClick = onOpenNotebook) {
                Icon(
                    imageVector = Icons.Outlined.CollectionsBookmark,
                    contentDescription = "Cuaderno e índice"
                )
            }

            IconButton(onClick = onOpenTypography) {
                Icon(
                    imageVector = Icons.Outlined.TextFields,
                    contentDescription = "Ajustes Aa"
                )
            }

            Box {
                IconButton(onClick = { onSetMoreMenuExpanded(true) }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "Más opciones"
                    )
                }
                DropdownMenu(
                    expanded = isMoreMenuExpanded,
                    onDismissRequest = { onSetMoreMenuExpanded(false) }
                ) {
                    if (canSwitchFormat) {
                        DropdownMenuItem(
                            text = { Text(if (isPdf) "Cambiar a edición EPUB" else "Cambiar a edición PDF") },
                            onClick = {
                                onSetMoreMenuExpanded(false)
                                onSwitchFormat()
                            }
                        )
                    }
                    if (canOpenExternally) {
                        DropdownMenuItem(
                            text = { Text("Abrir en lector externo") },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                            },
                            onClick = {
                                onSetMoreMenuExpanded(false)
                                onOpenExternalReader()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Guía del lector") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null)
                        },
                        onClick = {
                            onSetMoreMenuExpanded(false)
                            onOpenTutorial()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderHudBottomBar(
    progressFraction: Float,
    totalPositions: Int,
    progressDisplayMode: ProgressDisplayMode,
    onSeekToFraction: (Float) -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progressFraction) }
    LaunchedEffect(progressFraction) {
        if (!isDragging) {
            dragFraction = progressFraction
        }
    }

    val displayedFraction = if (isDragging) dragFraction else progressFraction
    val badgeText = formatReadingProgressBadge(
        progressFraction = displayedFraction,
        totalPages = totalPositions,
        mode = progressDisplayMode,
        includeRemaining = true
    )

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Slider(
                value = displayedFraction.coerceIn(0f, 1f),
                onValueChange = {
                    isDragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    isDragging = false
                    onSeekToFraction(dragFraction)
                },
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ReaderTtsFloatingBar(
    ttsState: TtsUiState,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectSpeed: (Float) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!ttsState.errorMessage.isNullOrBlank()) {
                Text(
                    text = ttsState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevious) {
                        Icon(
                            imageVector = Icons.Outlined.SkipPrevious,
                            contentDescription = "Frase anterior"
                        )
                    }
                    IconButton(onClick = onPlayPause) {
                        Icon(
                            imageVector = if (ttsState.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (ttsState.isPlaying) "Pausar" else "Reproducir"
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.Outlined.SkipNext,
                            contentDescription = "Siguiente frase"
                        )
                    }
                    IconButton(onClick = onStop) {
                        Icon(
                            imageVector = Icons.Outlined.Stop,
                            contentDescription = "Detener TTS"
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.75f to "0.75x", 1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x").forEach { (speed, label) ->
                        val selected = kotlin.math.abs(ttsState.speed - speed) < 0.05f
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSpeed(speed) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderErrorState(
    bookTitle: String,
    errorMessage: String,
    canOpenExternal: Boolean,
    onRetry: () -> Unit,
    onOpenExternal: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = bookTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack) {
                Text("Volver")
            }
            Button(onClick = onRetry) {
                Text("Reintentar")
            }
        }
        if (canOpenExternal) {
            Spacer(modifier = Modifier.height(10.dp))
            TextButton(onClick = onOpenExternal) {
                Text("Abrir en lector externo")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderTutorialOverlay(
    isPdfMode: Boolean,
    onDismiss: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE614100C))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Cerrar guía",
                tint = Color.White
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(46.dp)
            )
            Text(
                text = "Guía rápida del lector",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                maxItemsInEachRow = 2,
                modifier = Modifier.fillMaxWidth()
            ) {
                TutorialItem(
                    icon = Icons.Outlined.TouchApp,
                    title = "Gestos y menú",
                    subtitle = "Toca el centro para ocultar o mostrar controles. Desliza para pasar página."
                )
                TutorialItem(
                    icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                    title = "Cuaderno e índice",
                    subtitle = "Accede a capítulos, citas subrayadas y marcadores desde el icono superior."
                )
                TutorialItem(
                    icon = Icons.Outlined.TextFields,
                    title = "Tipografía y papel",
                    subtitle = "Personaliza papel, fuente, tamaño, interlineado, márgenes y modo scroll en Aa."
                )
                if (!isPdfMode) {
                    TutorialItem(
                        icon = Icons.Outlined.RecordVoiceOver,
                        title = "Voz y búsqueda",
                        subtitle = "Escucha el libro con resaltado en vivo o busca palabras exactas en el texto."
                    )
                } else {
                    TutorialItem(
                        icon = Icons.Outlined.ZoomIn,
                        title = "Zoom PDF",
                        subtitle = "Pellizca para ampliar páginas PDF o activa el modo scroll continuo."
                    )
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.8f)),
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Entendido",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TutorialItem(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(150.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ReaderPreviewPlaceholder(
    bookTitle: String,
    onCloseReader: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = bookTitle, style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onCloseReader) {
            Text("Cerrar vista previa")
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
