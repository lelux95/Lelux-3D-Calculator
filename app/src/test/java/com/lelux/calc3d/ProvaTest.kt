package com.lelux.calc3d
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.*
import com.lelux.calc3d.calc.*
import com.lelux.calc3d.data.*
import com.lelux.calc3d.ui.MainActivity
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-rIT-w411dp-h891dp-xhdpi")
class ProvaTest {
    @get:Rule val r = createEmptyComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    // Dati nel formato della 0.2.0: niente acquisti, niente prezzi nei preventivi
    private val old = """{"settings":{"onboardingDone":true},"printers":[{"id":"p","name":"Bambu Lab A1"}],
      "filaments":[{"id":"n","brand":"Bambu Lab","type":"PLA","colorName":"Nero","colorHex":"#1A1A1A","pricePerKg":20.0},
      {"id":"b","brand":"Sunlu","type":"PLA","colorName":"Bianco","colorHex":"#FFFFFF","pricePerKg":18.0},
      {"id":"s","brand":"Bambu Lab","type":"PLA Silk","colorName":"Oro","colorHex":"#C9A227","pricePerKg":25.0}],
      "quotes":[{"id":"q","number":"LX-2026-001","title":"Portachiavi","savedPrice":5.0,"parts":[{"id":"x","name":"Portachiavi","filaments":[{"filamentId":"n","type":"PLA","grams":100.0}],"printSeconds":3600}]}]}"""
    private fun d(y: Int, m: Int, g: Int) = LocalDate.of(y, m, g).toEpochDay()
    private fun go() { r.mainClock.advanceTimeBy(1500) }
    private fun shot(n: String) { go(); captureScreenRoboImage("build/shots/$n.png") }

    @Before fun setup() { File(ctx.filesDir, "data.json").writeText(old) }

    @Test fun logica() {
        val repo = Repository(ctx)
        assertEquals(20.0, repo.data.value.filaments.first { it.id == "n" }.pricePerKg, 1e-9)
        val q = repo.data.value.quotes.first()
        assertEquals(mapOf("n" to 20.0), q.filamentPrices)
        val before = CostEngine.compute(q, repo.data.value.asOf(q)).price
        repo.upsertPurchase("n", Purchase(id = "1", day = d(2026, 12, 1), spools = 2, totalPaid = 31.98))
        assertEquals(15.99, repo.data.value.filaments.first { it.id == "n" }.pricePerKg, 1e-9)
        // un acquisto passato non cambia il prezzo dei preventivi
        repo.upsertPurchase("n", Purchase(id = "0", day = d(2025, 3, 1), spools = 1, totalPaid = 30.0))
        assertEquals(15.99, repo.data.value.filaments.first { it.id == "n" }.pricePerKg, 1e-9)
        repo.upsertPurchase("n", Purchase(id = "2", day = d(2026, 12, 1), spools = 1, spoolKg = 0.5, totalPaid = 12.0))
        assertEquals(24.0, repo.data.value.filaments.first { it.id == "n" }.pricePerKg, 1e-9)
        assertEquals(before, CostEngine.compute(q, repo.data.value.asOf(q)).price, 1e-9)
        assertNotEquals(before, CostEngine.compute(q, repo.data.value).price, 1e-9)
        repo.deletePurchase("n", "2")
        assertEquals(15.99, repo.data.value.filaments.first { it.id == "n" }.pricePerKg, 1e-9)
        val e = PurchaseStats.all(repo.data.value.filaments)
        assertEquals(61.98, PurchaseStats.spent(e), 1e-9); assertEquals(3.0, PurchaseStats.kg(e), 1e-9)
        assertEquals(31.98, PurchaseStats.byMonth(e, 2026)[11], 1e-9)
        assertEquals(listOf(2025, 2026), PurchaseStats.byYear(e).map { it.first })
        val again = Repository(ctx).data.value
        assertEquals(repo.data.value, again)
        assertTrue(repo.importJson(repo.exportJson())); assertEquals(again, repo.data.value)
        assertTrue(repo.importJson(old))
    }

    // Controllo: finestra gia' presente nella 0.2.0
    @Test fun controllo() {
        ActivityScenario.launch(MainActivity::class.java)
        r.onAllNodesWithText("Filamenti").onLast().performClick()
        r.onNodeWithText("Stampanti 1").performClick()
        r.onNodeWithText("Bambu Lab A1").performClick()
        r.onNodeWithText("Vita utile").assertExists()
    }

    @Test fun schermate() {
        val repo = Repository(ctx)
        listOf(Triple("n", d(2025, 5, 10), 24.99), Triple("n", d(2025, 11, 28), 17.5), Triple("n", d(2026, 6, 2), 21.0), Triple("n", d(2026, 11, 27), 15.99),
            Triple("b", d(2026, 2, 3), 16.0), Triple("b", d(2026, 11, 27), 13.49), Triple("s", d(2026, 9, 9), 27.9)).forEach { (f, g, t) ->
            repo.upsertPurchase(f, Purchase(day = g, spools = 2, totalPaid = t * 2, shop = if (f == "b") "Amazon" else "Bambu Store")) }
        ActivityScenario.launch(MainActivity::class.java)
        r.waitForIdle(); r.mainClock.autoAdvance = false
        r.onAllNodesWithText("Filamenti").onLast().performClick(); shot("1-catalogo")
        r.onNodeWithText("PLA · Nero").performClick(); shot("2-scheda")
        r.onNodeWithText("Aggiungi acquisto").performClick(); go()
        r.onNodeWithText("Totale pagato (€)").performTextInput("33,98"); shot("3-acquisto")
        r.onNodeWithText("Comprato il", substring = true).performClick(); shot("4-data")
        r.onNodeWithText("OK").performClick(); go()
        r.onNodeWithText("Salva").performClick(); shot("5-dopo")
        assertTrue(r.onAllNodesWithText("33,98 €/kg").fetchSemanticsNodes().isNotEmpty())
        r.onNodeWithContentDescription("Indietro").performClick(); go()
        r.onNodeWithText("Acquisti 8").performClick(); shot("6-acquisti")
        r.onNodeWithText("2026").performClick(); shot("7-anno")
        r.onNode(hasScrollToIndexAction()).performScrollToIndex(6); shot("8-elenco")
        r.onNodeWithText("Acquisto").performClick(); shot("9-nuovo")
        r.onNodeWithText("+ Nuovo filamento").performClick(); shot("10-filamento")
    }
}
