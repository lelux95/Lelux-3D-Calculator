package com.lelux.calc3d
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lelux.calc3d.calc.*
import com.lelux.calc3d.data.*
import com.lelux.calc3d.ui.MainActivity
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ProvaTest {
    @get:Rule val r = createEmptyComposeRule()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val old = """{"settings":{"onboardingDone":true},"printers":[{"id":"p","name":"Bambu Lab A1"}],
      "filaments":[{"id":"n","brand":"Bambu Lab","type":"PLA","colorName":"Nero","colorHex":"#1A1A1A","pricePerKg":20.0},
      {"id":"b","brand":"Sunlu","type":"PLA","colorName":"Bianco","colorHex":"#FFFFFF","pricePerKg":18.0},
      {"id":"s","brand":"Bambu Lab","type":"PLA Silk","colorName":"Oro","colorHex":"#C9A227","pricePerKg":25.0}],
      "quotes":[{"id":"q","number":"LX-2026-001","title":"Portachiavi","savedPrice":5.0,"parts":[{"id":"x","name":"Portachiavi","filaments":[{"filamentId":"n","type":"PLA","grams":100.0}],"printSeconds":3600}]}]}"""
    private fun d(y: Int, m: Int, g: Int) = LocalDate.of(y, m, g).toEpochDay()
    private fun shot(n: String) {
        r.waitForIdle(); Thread.sleep(900)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(ins.uiAutomation.executeShellCommand("screencap -p /sdcard/Download/$n.png")).readBytes()
    }
    @Test fun schermate() {
        val ctx = ins.targetContext
        File(ctx.filesDir, "data.json").writeText(old)
        val repo = Repository(ctx)
        listOf(Triple("n", d(2025, 5, 10), 24.99), Triple("n", d(2025, 11, 28), 17.5), Triple("n", d(2026, 6, 2), 21.0), Triple("n", d(2026, 11, 27), 15.99),
            Triple("b", d(2026, 2, 3), 16.0), Triple("b", d(2026, 11, 27), 13.49), Triple("s", d(2026, 9, 9), 27.9)).forEach { (f, g, t) ->
            repo.upsertPurchase(f, Purchase(day = g, spools = 2, totalPaid = t * 2, shop = if (f == "b") "Amazon" else "Bambu Store")) }
        ActivityScenario.launch(MainActivity::class.java)
        r.onAllNodesWithText("Filamenti").onLast().performClick(); shot("1-catalogo")
        r.onNodeWithText("PLA · Nero").performClick(); shot("2-scheda")
        r.onNodeWithText("Aggiungi acquisto").performClick()
        r.onNodeWithText("Totale pagato (€)").performTextInput("33,98"); shot("3-acquisto")
        r.onNodeWithText("Comprato il", substring = true).performClick(); shot("4-data")
        r.onNodeWithText("OK").performClick()
        r.onNodeWithText("Salva").performClick(); shot("5-dopo")
        val today = LocalDate.now().toEpochDay()
        Repository(ctx).data.value.filaments.first { it.id == "n" }.let {
            assertEquals(5, it.purchases.size); assertEquals(33.98, it.pricePerKg, 1e-9)
        }
        r.onNodeWithContentDescription("Indietro").performClick()
        r.onNodeWithText("Acquisti 8").performClick(); shot("6-acquisti")
        r.onNodeWithText("2026").performClick(); shot("7-anno")
        r.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(6); shot("8-elenco")
        r.onNodeWithText("Acquisto").performClick(); shot("9-nuovo")
        r.onNodeWithText("+ Nuovo filamento").performClick(); shot("10-filamento")
        r.onAllNodesWithText("Salva").onLast().performClick()
        r.onNodeWithText("Totale pagato (€)").performTextInput("50")
        r.onNodeWithText("Bobine").performTextReplacement("3")
        r.onNodeWithText("Salva e inseriscine un altro").performClick()
        r.waitForIdle()
        val after = Repository(ctx).data.value
        assertEquals(4, after.filaments.size); assertEquals(9, after.filaments.sumOf { it.purchases.size })
        assertEquals(50.0 / 3, after.filaments.last().pricePerKg, 1e-9)
        r.onNodeWithText("Chiudi").performClick()
        // modifica ed eliminazione
        r.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(0)
        r.onNodeWithText("Catalogo 4").performClick()
        r.onNodeWithText("PLA · Nero").performClick()
        r.onAllNodesWithText("33,98 €").onLast().performScrollTo().performClick(); shot("11-modifica")
        r.onNodeWithText("Elimina acquisto").performClick(); r.onNodeWithText("Elimina").performClick(); r.waitForIdle()
        assertEquals(15.99, Repository(ctx).data.value.filaments.first { it.id == "n" }.pricePerKg, 1e-9)
        shot("12-eliminato")
    }
}
