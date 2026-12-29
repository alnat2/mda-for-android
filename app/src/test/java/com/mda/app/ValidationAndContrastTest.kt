package com.mda.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mda.app.ui.screens.settings.isValidDailyRefreshTime
import com.mda.app.ui.theme.DarkBackground
import com.mda.app.ui.theme.DarkCard
import com.mda.app.ui.theme.DarkCardForeground
import com.mda.app.ui.theme.DarkForeground
import com.mda.app.ui.theme.DarkMutedForeground
import com.mda.app.ui.theme.LightBackground
import com.mda.app.ui.theme.LightCard
import com.mda.app.ui.theme.LightCardForeground
import com.mda.app.ui.theme.LightForeground
import com.mda.app.ui.theme.LightMutedForeground
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationAndContrastTest {

    @Test
    fun dailyRefreshTimeValidationRejectsOutOfRangeHoursAndMinutes() {
        assertTrue(isValidDailyRefreshTime("00:00"))
        assertTrue(isValidDailyRefreshTime("03:00"))
        assertTrue(isValidDailyRefreshTime("19:45"))
        assertTrue(isValidDailyRefreshTime("23:59"))

        assertFalse(isValidDailyRefreshTime("24:00"))
        assertFalse(isValidDailyRefreshTime("25:99"))
        assertFalse(isValidDailyRefreshTime("12:60"))
        assertFalse(isValidDailyRefreshTime("3:00"))
        assertFalse(isValidDailyRefreshTime("ab:cd"))
        assertFalse(isValidDailyRefreshTime(""))
    }

    @Test
    fun coreTextAndSurfaceContrastMeetsWcagAA() {
        assertContrastAtLeast(LightForeground, LightBackground, 4.5f)
        assertContrastAtLeast(LightCardForeground, LightCard, 4.5f)
        assertContrastAtLeast(LightMutedForeground, LightBackground, 4.5f)

        assertContrastAtLeast(DarkForeground, DarkBackground, 4.5f)
        assertContrastAtLeast(DarkCardForeground, DarkCard, 4.5f)
        assertContrastAtLeast(DarkMutedForeground, DarkBackground, 4.5f)
        assertContrastAtLeast(DarkMutedForeground, DarkCard, 4.5f)
    }

    private fun assertContrastAtLeast(fg: Color, bg: Color, minRatio: Float) {
        val lighter = maxOf(fg.luminance(), bg.luminance())
        val darker = minOf(fg.luminance(), bg.luminance())
        val ratio = (lighter + 0.05f) / (darker + 0.05f)
        assertTrue("Expected contrast >= $minRatio, got $ratio", ratio >= minRatio)
    }
}
