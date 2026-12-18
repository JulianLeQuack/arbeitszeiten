package de.arbeitszeiten

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LaunchTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun awaitText(text: String) {
        ui.waitUntil(15000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun A52_A3_A5() {
        awaitText("Einrichtung · 1/4")
        ui.onNodeWithText("Weiter").performScrollTo().performClick()
        awaitText("Einrichtung · 2/4")
        ui.onNodeWithText("Anfangssaldo (± Min.)").performScrollTo().performTextReplacement("300")
        ui.onNodeWithText("Weiter").performScrollTo().performClick()
        awaitText("Einrichtung · 3/4")
        ui.onNodeWithText("Stempeln bestätigen").performScrollTo().performClick()
        ui.onNodeWithText("Weiter").performScrollTo().performClick()
        awaitText("Einrichtung · 4/4")
        ui.onNodeWithText("Los geht’s").performScrollTo().performClick()
        awaitText("Einstempeln")
        val repo = (ui.activity.application as App).repo
        assertEquals(300, repo.book.value!!.options.initial)
        ui.onNodeWithText("Einstempeln").performScrollTo().performClick()
        awaitText("Rückgängig")
        assertEquals(1, repo.book.value!!.days.values.single().pairs.size)
        ui.onNodeWithText("Rückgängig").performClick()
        awaitText("Einstempeln")
        assertNull(repo.book.value!!.active)
    }
}
