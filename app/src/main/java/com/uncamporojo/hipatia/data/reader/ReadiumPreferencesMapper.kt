package com.uncamporojo.hipatia.data.reader

import com.uncamporojo.hipatia.ui.model.ReaderBookState
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.r2.navigator.epub.EpubDefaults
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.BoxSizing
import org.readium.r2.navigator.epub.css.Length
import org.readium.r2.navigator.epub.css.RsProperties
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.Fit
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi
import kotlin.math.abs

/**
 * Temas de papel soportados por el lector digital de Hipatia.
 */
enum class ReaderPaperTheme(val key: String, val label: String) {
    AUTO("AUTO", "Automático"),
    DAY("DAY", "Día"),
    PAPYRUS("PAPYRUS", "Papiro"),
    NIGHT("NIGHT", "Noche"),
    AMOLED("AMOLED", "AMOLED");

    companion object {
        fun fromKey(key: String?): ReaderPaperTheme {
            if (key.isNullOrBlank()) return AUTO
            return entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) } ?: AUTO
        }
    }
}

/**
 * Familias tipográficas disponibles en el lector EPUB de Hipatia.
 */
enum class ReaderFontOption(
    val key: String,
    val label: String,
    val readiumFamily: FontFamily?
) {
    ORIGINAL("ORIGINAL", "Original", null),
    LITERATA("LITERATA", "Literata", FontFamily("Literata")),
    LORA("LORA", "Lora", FontFamily("Lora")),
    CRIMSON_PRO("CRIMSON_PRO", "Crimson Pro", FontFamily("Crimson Pro")),
    ATKINSON("ATKINSON", "Atkinson Hyperlegible", FontFamily("Atkinson Hyperlegible")),
    OPENDYSLEXIC("OPENDYSLEXIC", "OpenDyslexic", FontFamily("OpenDyslexic")),
    SANS("SANS", "Sans Serif", FontFamily.SANS_SERIF);

    companion object {
        fun fromKey(key: String?, useSerifFallback: Boolean = true): ReaderFontOption {
            if (!key.isNullOrBlank()) {
                val match = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
                if (match != null) return match
            }
            return if (useSerifFallback) ORIGINAL else SANS
        }
    }
}

/**
 * Colores de papel resueltos (fondo, texto y tema Readium) para un [ReaderBookState].
 */
data class ReaderPaperColors(
    val backgroundColorInt: Int,
    val textColorInt: Int,
    val readiumTheme: Theme
)

/**
 * Mapeador entre el estado persistido [ReaderBookState] y las preferencias/configuraciones
 * nativas de Readium 3.4.0 (`EpubPreferences`, `PdfiumPreferences`, `EpubNavigatorFragment.Configuration`).
 */
object ReadiumPreferencesMapper {

    private const val DAY_BG_INT = 0xFFFFFFFF.toInt()
    private const val DAY_TEXT_INT = 0xFF1B1B1B.toInt()
    private const val PAPYRUS_BG_INT = 0xFFF5ECD7.toInt()
    private const val PAPYRUS_TEXT_INT = 0xFF2E2318.toInt()
    private const val NIGHT_BG_INT = 0xFF1E1F22.toInt()
    private const val NIGHT_TEXT_INT = 0xFFDCDCDC.toInt()
    private const val AMOLED_BG_INT = 0xFF000000.toInt()
    private const val AMOLED_TEXT_INT = 0xFFCFCFCF.toInt()
    private const val DEFAULT_LINE_HEIGHT = 1.4f

    /**
     * Resuelve los colores de fondo/texto del papel y el [Theme] de Readium según el tema
     * seleccionado en [state] y si la app está en modo oscuro ([isAppDarkTheme]).
     */
    fun resolvePaperColors(
        state: ReaderBookState,
        isAppDarkTheme: Boolean
    ): ReaderPaperColors {
        val selectedTheme = ReaderPaperTheme.fromKey(state.readerPaperTheme)
        val resolvedTheme = if (selectedTheme == ReaderPaperTheme.AUTO) {
            if (isAppDarkTheme) ReaderPaperTheme.NIGHT else ReaderPaperTheme.DAY
        } else {
            selectedTheme
        }

        val (bgInt, textInt, readiumTheme) = when (resolvedTheme) {
            ReaderPaperTheme.DAY, ReaderPaperTheme.AUTO -> Triple(DAY_BG_INT, DAY_TEXT_INT, Theme.LIGHT)
            ReaderPaperTheme.PAPYRUS -> Triple(PAPYRUS_BG_INT, PAPYRUS_TEXT_INT, Theme.SEPIA)
            ReaderPaperTheme.NIGHT -> Triple(NIGHT_BG_INT, NIGHT_TEXT_INT, Theme.DARK)
            ReaderPaperTheme.AMOLED -> Triple(AMOLED_BG_INT, AMOLED_TEXT_INT, Theme.DARK)
        }

        return ReaderPaperColors(
            backgroundColorInt = bgInt,
            textColorInt = textInt,
            readiumTheme = readiumTheme
        )
    }

    /**
     * Determina si deben respetarse los estilos del editor (`publisherStyles`), desactivándolos
     * automáticamente cuando el usuario personaliza el interlineado o la familia tipográfica.
     */
    fun resolveEffectivePublisherStyles(state: ReaderBookState): Boolean {
        val fontOption = ReaderFontOption.fromKey(state.fontFamilyKey, state.useSerifFont)
        val hasCustomLineHeight = abs(state.lineHeight - DEFAULT_LINE_HEIGHT) > 0.01f
        val hasCustomFont = fontOption != ReaderFontOption.ORIGINAL
        return if (state.publisherStyles && (hasCustomLineHeight || hasCustomFont)) {
            false
        } else {
            state.publisherStyles
        }
    }

    /**
     * Convierte [ReaderBookState] + [isAppDarkTheme] en [EpubPreferences] de Readium.
     */
    fun toEpubPreferences(
        state: ReaderBookState,
        isAppDarkTheme: Boolean
    ): EpubPreferences {
        val paperColors = resolvePaperColors(state, isAppDarkTheme)
        val fontOption = ReaderFontOption.fromKey(state.fontFamilyKey, state.useSerifFont)
        val textAlign = mapTextAlign(state.textAlign)
        val effectivePublisherStyles = resolveEffectivePublisherStyles(state)

        return EpubPreferences(
            backgroundColor = Color(paperColors.backgroundColorInt),
            textColor = Color(paperColors.textColorInt),
            theme = paperColors.readiumTheme,
            fontSize = state.fontScale.toDouble().coerceIn(0.5, 3.0),
            fontFamily = fontOption.readiumFamily,
            lineHeight = state.lineHeight.toDouble().coerceIn(1.0, 2.5),
            pageMargins = state.pageMargins.toDouble().coerceIn(0.2, 3.0),
            publisherStyles = effectivePublisherStyles,
            scroll = state.scrollMode,
            textAlign = textAlign
        )
    }

    /**
     * Convierte [ReaderBookState] en [PdfiumPreferences] de Readium.
     */
    fun toPdfPreferences(state: ReaderBookState): PdfiumPreferences {
        return PdfiumPreferences(
            fit = if (state.scrollMode) Fit.WIDTH else Fit.CONTAIN,
            scroll = state.scrollMode
        )
    }

    /**
     * Configuración base para `EpubNavigatorFactory`.
     */
    fun buildEpubFactoryConfiguration(
        defaults: EpubDefaults = EpubDefaults()
    ): EpubNavigatorFactory.Configuration {
        return EpubNavigatorFactory.Configuration(defaults = defaults)
    }

    /**
     * Propiedades ReadiumCSS de sistema de lectura para evitar recortes de imágenes y SVGs
     * al cambiar el tamaño de texto o los márgenes en paginación multi-columna.
     */
    @OptIn(ExperimentalReadiumApi::class)
    fun buildDefaultReadiumCssRsProperties(): RsProperties {
        return RsProperties(
            maxMediaWidth = Length.Percent(1.0),
            maxMediaHeight = Length.Vh(82.0),
            boxSizingMedia = BoxSizing.BORDER_BOX
        )
    }

    /**
     * Construye [EpubNavigatorFragment.Configuration] registrando `fonts/.*` en `servedAssets`,
     * declarando las 5 fuentes locales empaquetadas en `app/src/main/assets/fonts/` y
     * configurando salvaguardas ReadiumCSS para que imágenes y SVGs no se recorten al cambiar
     * tamaño de letra o márgenes.
     */
    @OptIn(ExperimentalReadiumApi::class)
    fun buildEpubNavigatorConfiguration(): EpubNavigatorFragment.Configuration {
        return EpubNavigatorFragment.Configuration(
            readiumCssRsProperties = buildDefaultReadiumCssRsProperties(),
            shouldApplyInsetsPadding = false
        ).apply {
            servedAssets = servedAssets + "fonts/.*"

            addFontFamilyDeclaration(FontFamily("Literata")) {
                addFontFace {
                    addSource("fonts/Literata-Regular.ttf")
                }
            }
            addFontFamilyDeclaration(FontFamily("Lora")) {
                addFontFace {
                    addSource("fonts/Lora-Regular.ttf")
                }
            }
            addFontFamilyDeclaration(FontFamily("Crimson Pro")) {
                addFontFace {
                    addSource("fonts/CrimsonPro-Regular.ttf")
                }
            }
            addFontFamilyDeclaration(FontFamily("Atkinson Hyperlegible")) {
                addFontFace {
                    addSource("fonts/AtkinsonHyperlegible-Regular.ttf")
                }
            }
            addFontFamilyDeclaration(FontFamily("OpenDyslexic")) {
                addFontFace {
                    addSource("fonts/OpenDyslexic-Regular.otf")
                }
            }
        }
    }

    private fun mapTextAlign(raw: String?): TextAlign {
        return when (raw?.trim()?.uppercase()) {
            "START", "LEFT" -> TextAlign.START
            "END", "RIGHT" -> TextAlign.END
            "CENTER" -> TextAlign.CENTER
            "JUSTIFY" -> TextAlign.JUSTIFY
            else -> TextAlign.JUSTIFY
        }
    }
}
