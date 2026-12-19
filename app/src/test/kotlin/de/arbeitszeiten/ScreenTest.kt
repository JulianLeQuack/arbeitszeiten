package de.arbeitszeiten

import android.Manifest
import android.app.*
import android.content.pm.PackageManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import java.time.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScreenTest {
    @get:Rule val ui = createComposeRule()
    val d = "2026-12-14".date()
    val clock = Clock.fixed(Instant.parse("2026-12-14T07:00:00Z"), ZoneOffset.UTC)
    val book = Book(Options(d.toString()))
    val now = "2026-12-14T19:00Z"

    @Test
    fun A10_A21_A54() {
        val ctx = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(ctx.getSystemService(NotificationManager::class.java)!!)
            .setNotificationsEnabled(false)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        ui.setContent {
            MaterialTheme { Today(book.stamp(clock, "Ohne"), clock.minute(), false, {}, {}, {}) }
        }
        for (text in
            listOf(
                "Soll erreicht um 14:45",
                "Spätestens gehen um 17:45",
                "Warnungen können sich verspäten",
                "Benachrichtigungen einstellen",
            )) ui.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun A12_A26_A28_A34() {
        var result: Book? = null
        ui.setContent { MaterialTheme { Editor(book, d, now, {}, { result = it }) } }
        fun field(label: String, text: String) =
            ui.onNodeWithText(label).performScrollTo().performTextReplacement(text)
        field("Arbeitszeiten · 07:00-16:00", "16:30-08:00")
        ui.onNodeWithText("Speichern").performScrollTo().performClick()
        ui.onNodeWithText("Ende muss nach Beginn liegen").assertExists()
        assertNull(result)
        field("Arbeitszeiten · 07:00-16:00", "08:00-16:30")
        field("Pause überschreiben (Min.)", "30")
        field("Saldokorrektur (± Min.)", "-120")
        field("Begründung", "Abgleich")
        ui.onNodeWithText("Speichern").performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(480, result!!.result(d, now).net)
            assertEquals(-60, result!!.balance(d, now))
        }
    }

    @Test
    fun A14_A15() {
        var result: Book? = null
        ui.setContent { MaterialTheme { Editor(book, d, now, {}, { result = it }) } }
        ui.onNodeWithText("Homeoffice").performClick()
        ui.onNodeWithText("Arbeitszeiten · 07:00-16:00").performTextReplacement("08:00-15:00")
        ui.onNodeWithText("Speichern").performScrollTo().performClick()
        ui.runOnIdle { assertTrue(result!!.result(d, now).warnings.single().startsWith("30 Min.")) }
        ui.onNodeWithText("Arbeitszeiten · 07:00-16:00")
            .performScrollTo()
            .performTextReplacement("08:00-17:00")
        ui.onNodeWithText("Pausen · 12:00-12:45")
            .performScrollTo()
            .performTextReplacement("12:00-12:45")
        ui.onNodeWithText("Speichern").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(495, result!!.result(d, now).net) }
    }

    @Test
    fun A37_A38() {
        var saved: Book? = null
        ui.setContent {
            MaterialTheme {
                CalendarPage(
                    book.copy(options = book.options.copy(remaining = 2.0)),
                    d,
                    now,
                    {},
                    { saved = it },
                )
            }
        }
        ui.onNodeWithText("Bis · TT.MM.JJJJ").performScrollTo().performTextReplacement("18.12.2026")
        ui.onNodeWithText("Zeitraum speichern").performScrollTo().performClick()
        ui.onNodeWithText("Resturlaub reicht nicht").assertExists()
        assertNull(saved)
        ui.onNodeWithText("Bestätigen").performClick()
        ui.runOnIdle { assertEquals(-3.0, saved!!.vacation(d).left, 0.0) }
    }

    @Test
    fun B6_Bestaetigungsart_bleibt_beim_Ergaenzen_der_Gehzeit() {
        val early = Clock.fixed(Instant.parse("2026-12-14T05:00:00Z"), ZoneOffset.UTC)
        val open = book.stamp(early, "PIN")
        var result: Book? = null
        ui.setContent { MaterialTheme { Editor(open, d, now, {}, { result = it }) } }
        ui.onNodeWithText("Arbeitszeiten · 07:00-16:00")
            .performScrollTo()
            .performTextReplacement("05:00-12:45")
        ui.onNodeWithText("Speichern").performScrollTo().performClick()
        ui.runOnIdle {
            val span = result!!.day(d).pairs.single()
            assertEquals("PIN", span.via)
            assertEquals("Manuell", span.exitVia)
            assertNull(result!!.active)
        }
    }

    @Test
    fun A57() {
        val ctx = RuntimeEnvironment.getApplication()
        val permissions =
            ctx.packageManager
                .getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                .orEmpty()
        assertFalse(Manifest.permission.INTERNET in permissions)
        assertTrue(Manifest.permission.NFC in permissions)
    }
}
