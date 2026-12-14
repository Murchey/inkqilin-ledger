package com.inkqilin.ledger.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePrimaryColorTest {
    @Test fun liquidBrandMatchesCustomizedMaterialPrimaryInBothSchemes() {
        val primary = Color(0xFF008577)
        val foreground = Color.White
        assertEquals(primary, LiquidColors.paletteForTheme(false, primary, foreground).brand)
        assertEquals(foreground, LiquidColors.paletteForTheme(true, primary, foreground).onBrand)
    }
}
