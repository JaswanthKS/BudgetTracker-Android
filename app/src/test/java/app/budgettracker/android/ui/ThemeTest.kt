package app.budgettracker.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeTest {
    @Test fun oldChoicesBecomeOneOfTheTwoThemes() {
        assertEquals(ThemeMode.LIGHT, themeFromOldSettings("LIGHT", ""))
        assertEquals(ThemeMode.BLACK, themeFromOldSettings("DARK", null))
        assertEquals(ThemeMode.BLACK, themeFromOldSettings("BLACK", ""))
    }

    @Test fun skiesAndSystemFollowThePhone() {
        assertNull(themeFromOldSettings("LIGHT", "ORION"))
        assertNull(themeFromOldSettings("SYSTEM", ""))
        assertNull(themeFromOldSettings(null, null))
    }
}
