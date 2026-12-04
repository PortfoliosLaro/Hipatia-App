package com.uncamporojo.hipatia

import com.uncamporojo.hipatia.data.reader.ReaderFontOption
import com.uncamporojo.hipatia.data.reader.ReaderPaperTheme
import com.uncamporojo.hipatia.data.reader.ReadiumPreferencesMapper
import com.uncamporojo.hipatia.ui.model.ReaderBookState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.navigator.epub.css.BoxSizing
import org.readium.r2.navigator.epub.css.Length
import org.readium.r2.navigator.preferences.Fit
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi

class ReadiumPreferencesMapperTest {

    @Test
    fun toEpubPreferences_mapsAllReaderPaperThemesIncludingAutoLightAndDark() {
        val autoLight = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "AUTO"),
            isAppDarkTheme = false
        )
        assertEquals(Theme.LIGHT, autoLight.theme)
        assertNotNull(autoLight.backgroundColor)
        assertNotNull(autoLight.textColor)

        val autoDark = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "AUTO"),
            isAppDarkTheme = true
        )
        assertEquals(Theme.DARK, autoDark.theme)

        val day = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "DAY"),
            isAppDarkTheme = true
        )
        assertEquals(Theme.LIGHT, day.theme)

        val papyrus = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "PAPYRUS"),
            isAppDarkTheme = false
        )
        assertEquals(Theme.SEPIA, papyrus.theme)

        val night = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "NIGHT"),
            isAppDarkTheme = false
        )
        assertEquals(Theme.DARK, night.theme)

        val amoled = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "AMOLED"),
            isAppDarkTheme = false
        )
        assertEquals(Theme.DARK, amoled.theme)

        // Unknown / blank theme keys fall back to AUTO
        assertEquals(ReaderPaperTheme.AUTO, ReaderPaperTheme.fromKey(null))
        assertEquals(ReaderPaperTheme.AUTO, ReaderPaperTheme.fromKey("  "))
        assertEquals(ReaderPaperTheme.AUTO, ReaderPaperTheme.fromKey("UNKNOWN"))
        assertEquals(ReaderPaperTheme.PAPYRUS, ReaderPaperTheme.fromKey(" papyrus "))
    }

    @Test
    fun toEpubPreferences_mapsAllSevenFontOptionsAndLegacyFallback() {
        val expectedFamilies = mapOf(
            "ORIGINAL" to null,
            "LITERATA" to FontFamily("Literata"),
            "LORA" to FontFamily("Lora"),
            "CRIMSON_PRO" to FontFamily("Crimson Pro"),
            "ATKINSON" to FontFamily("Atkinson Hyperlegible"),
            "OPENDYSLEXIC" to FontFamily("OpenDyslexic"),
            "SANS" to FontFamily.SANS_SERIF
        )

        assertEquals(expectedFamilies.size, ReaderFontOption.entries.size)

        expectedFamilies.forEach { (key, expectedFamily) ->
            val prefs = ReadiumPreferencesMapper.toEpubPreferences(
                state = ReaderBookState(bookId = "b1", fontFamilyKey = key),
                isAppDarkTheme = false
            )
            if (expectedFamily == null) {
                assertNull("Expected null FontFamily for $key", prefs.fontFamily)
            } else {
                assertEquals("Unexpected FontFamily for $key", expectedFamily, prefs.fontFamily)
            }
        }

        // Legacy fallback when fontFamilyKey is unknown/blank
        assertEquals(ReaderFontOption.ORIGINAL, ReaderFontOption.fromKey("", useSerifFallback = true))
        assertEquals(ReaderFontOption.SANS, ReaderFontOption.fromKey("", useSerifFallback = false))
    }

    @Test
    fun toEpubPreferences_clampsAndMapsTypographyAndLayoutControls() {
        val normal = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(
                bookId = "b1",
                fontScale = 1.6f,
                lineHeight = 1.8f,
                pageMargins = 1.5f,
                publisherStyles = false,
                scrollMode = true
            ),
            isAppDarkTheme = false
        )
        assertEquals(1.6, normal.fontSize!!, 0.01)
        assertEquals(1.8, normal.lineHeight!!, 0.01)
        assertEquals(1.5, normal.pageMargins!!, 0.01)
        assertFalse(normal.publisherStyles!!)
        assertTrue(normal.scroll!!)

        // Clamping boundaries (with default lineHeight = 1.4f so publisherStyles stays true)
        val clampedLow = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(
                bookId = "b1",
                fontScale = 0.1f,
                lineHeight = 1.4f,
                pageMargins = 0.05f,
                publisherStyles = true,
                scrollMode = false
            ),
            isAppDarkTheme = false
        )
        assertEquals(0.5, clampedLow.fontSize!!, 0.001)
        assertEquals(1.4, clampedLow.lineHeight!!, 0.001)
        assertEquals(0.2, clampedLow.pageMargins!!, 0.001)
        assertTrue(clampedLow.publisherStyles!!)
        assertFalse(clampedLow.scroll!!)

        val clampedHigh = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(
                bookId = "b1",
                fontScale = 5.0f,
                lineHeight = 4.0f,
                pageMargins = 6.0f
            ),
            isAppDarkTheme = false
        )
        assertEquals(3.0, clampedHigh.fontSize!!, 0.001)
        assertEquals(2.5, clampedHigh.lineHeight!!, 0.001)
        assertEquals(3.0, clampedHigh.pageMargins!!, 0.001)
        assertFalse(clampedHigh.publisherStyles!!)
    }

    @Test
    fun toEpubPreferences_disablesPublisherStylesWhenCustomLineHeightOrFontIsActive() {
        val customLineHeight = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(
                bookId = "b1",
                lineHeight = 1.7f,
                fontFamilyKey = "ORIGINAL",
                publisherStyles = true
            ),
            isAppDarkTheme = false
        )
        assertFalse(customLineHeight.publisherStyles!!)

        val customFont = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(
                bookId = "b1",
                lineHeight = 1.4f,
                fontFamilyKey = "LITERATA",
                publisherStyles = true
            ),
            isAppDarkTheme = false
        )
        assertFalse(customFont.publisherStyles!!)

        val defaultsPreservePublisherStyles = ReadiumPreferencesMapper.toEpubPreferences(
            state = ReaderBookState(
                bookId = "b1",
                lineHeight = 1.4f,
                fontFamilyKey = "ORIGINAL",
                publisherStyles = true
            ),
            isAppDarkTheme = false
        )
        assertTrue(defaultsPreservePublisherStyles.publisherStyles!!)
    }

    @Test
    fun resolvePaperColors_mapsAllThemesAndAutoVariants() {
        val autoLight = ReadiumPreferencesMapper.resolvePaperColors(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "AUTO"),
            isAppDarkTheme = false
        )
        assertEquals(Theme.LIGHT, autoLight.readiumTheme)
        assertEquals(0xFFFFFFFF.toInt(), autoLight.backgroundColorInt)

        val autoDark = ReadiumPreferencesMapper.resolvePaperColors(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "AUTO"),
            isAppDarkTheme = true
        )
        assertEquals(Theme.DARK, autoDark.readiumTheme)
        assertEquals(0xFF1E1F22.toInt(), autoDark.backgroundColorInt)

        val amoled = ReadiumPreferencesMapper.resolvePaperColors(
            state = ReaderBookState(bookId = "b1", readerPaperTheme = "AMOLED"),
            isAppDarkTheme = false
        )
        assertEquals(Theme.DARK, amoled.readiumTheme)
        assertEquals(0xFF000000.toInt(), amoled.backgroundColorInt)
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun buildDefaultReadiumCssRsProperties_setsMediaSafeguards() {
        val rsProps = ReadiumPreferencesMapper.buildDefaultReadiumCssRsProperties()
        assertEquals(Length.Percent(1.0), rsProps.maxMediaWidth)
        assertEquals(Length.Vh(82.0), rsProps.maxMediaHeight)
        assertEquals(BoxSizing.BORDER_BOX, rsProps.boxSizingMedia)
    }

    @Test
    fun toEpubPreferences_mapsTextAlignVariants() {
        val cases = mapOf(
            "START" to TextAlign.START,
            "left" to TextAlign.START,
            "END" to TextAlign.END,
            "right" to TextAlign.END,
            "CENTER" to TextAlign.CENTER,
            "JUSTIFY" to TextAlign.JUSTIFY,
            "unexpected" to TextAlign.JUSTIFY
        )

        cases.forEach { (rawAlign, expected) ->
            val prefs = ReadiumPreferencesMapper.toEpubPreferences(
                state = ReaderBookState(bookId = "b1", textAlign = rawAlign),
                isAppDarkTheme = false
            )
            assertEquals("Failed for textAlign='$rawAlign'", expected, prefs.textAlign)
        }
    }

    @Test
    fun toPdfPreferences_mapsScrollModeAndFit() {
        val paginated = ReadiumPreferencesMapper.toPdfPreferences(
            ReaderBookState(bookId = "b1", scrollMode = false)
        )
        assertEquals(Fit.CONTAIN, paginated.fit)
        assertFalse(paginated.scroll!!)

        val scrolled = ReadiumPreferencesMapper.toPdfPreferences(
            ReaderBookState(bookId = "b1", scrollMode = true)
        )
        assertEquals(Fit.WIDTH, scrolled.fit)
        assertTrue(scrolled.scroll!!)
    }
}
