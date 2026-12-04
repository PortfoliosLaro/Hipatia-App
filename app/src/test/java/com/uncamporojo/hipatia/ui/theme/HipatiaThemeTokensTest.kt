package com.uncamporojo.hipatia.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HipatiaThemeTokensTest {

    @Test
    fun hipatiaShapes_matchOfficialEditorialScale() {
        assertEquals(RoundedCornerShape(6.dp), HipatiaShapes.extraSmall)
        assertEquals(RoundedCornerShape(10.dp), HipatiaShapes.small)
        assertEquals(RoundedCornerShape(16.dp), HipatiaShapes.medium)
        assertEquals(RoundedCornerShape(22.dp), HipatiaShapes.large)
        assertEquals(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp), HipatiaShapes.extraLarge)
    }

    @Test
    fun darkErrorTokens_areDistinctFromLightErrorTokens() {
        assertNotEquals(WaxSealError, WaxSealErrorDark)
        assertNotEquals(WaxSealErrorContainer, WaxSealErrorContainerDark)
        assertNotEquals(OnWaxSealErrorContainer, OnWaxSealErrorContainerDark)
    }

    @Test
    fun typography_usesDisplayFontForHeadlinesAndSansSerifForBody() {
        assertEquals(HipatiaDisplayFontFamily, Typography.headlineLarge.fontFamily)
        assertEquals(HipatiaDisplayFontFamily, Typography.headlineMedium.fontFamily)
        assertEquals(HipatiaDisplayFontFamily, Typography.headlineSmall.fontFamily)
        assertEquals(HipatiaDisplayFontFamily, Typography.titleLarge.fontFamily)
        assertEquals(HipatiaDisplayFontFamily, Typography.titleMedium.fontFamily)
        assertEquals(FontFamily.SansSerif, Typography.titleSmall.fontFamily)
        assertEquals(FontFamily.SansSerif, Typography.bodyLarge.fontFamily)
        assertEquals(FontFamily.SansSerif, Typography.bodyMedium.fontFamily)
        assertEquals(FontFamily.SansSerif, Typography.labelMedium.fontFamily)
    }
}
