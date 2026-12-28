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
    private fun tap(t: String, sub: Boolean = false) {
        try { r.waitUntil(8000) { r.onAllNodesWithText(t, substring = sub).fetchSemanticsNodes().isNotEmpty() } }
        catch (e: Throwable) {
            shot("errore")
            val roots = r.onAllNodes(isRoot()).fetchSemanticsNodes().size
            throw AssertionError("Manca '$t'. " + (0 until roots).joinToString("\n") { r.onAllNodes(isRoot())[it].printToString() }, e)
        }
        r.onAllNodesWithText(t, substring = sub).onLast().performClick()
    }
    private fun type(label: String, v: String, i: Int = 0) { r.onAllNodesWithText(label)[i].let { n -> runCatching { n.performScrollTo() }; n.performTextReplacement(v) } }
    private fun calm() = listOf("Ordine registrato", "Aggiunto:", "salvato nello").forEach { t ->
        r.waitUntil(30000) { r.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isEmpty() } }
    private fun tapIn(t: String) = r.onNodeWithText(t).performScrollTo().performClick()

    @Test fun calcoli() {
        val base = AppData(settings = Settings(vatPercent = 22.0, rounding = Rounding.EURO, packagingPerOrder = 1.0),
            printers = listOf(Printer(id = "p")), filaments = listOf(Filament(id = "n")),
            channels = listOf(SalesChannel(id = "c", percentFee = 10.0, fixedFee = 0.35)))
        fun part(id: String, g: Double, q: Int = 1, u: Double? = null) = Part(id = id, quantity = q, unitPrice = u, printSeconds = 7200, filaments = listOf(FilamentUsage("n", grams = g)))
        fun chk(q: Quote): QuoteResult { val x = CostEngine.compute(q, base)
            assertEquals(x.price, x.lineTotals.sum(), 1e-6)
            assertEquals(x.price, x.productionCost + x.profit + x.channelFees + x.vat, 1e-6); return x }
        val free = Quote(channelId = "c", parts = listOf(part("a", 50.0, 3), part("b", 120.0)))
        val f = chk(free); assertEquals(f.price, kotlin.math.round(f.price), 1e-9)
        assertEquals(33.33, chk(free.copy(manualPrice = 33.33)).price, 1e-9)
        assertTrue(chk(free.copy(manualPrice = 2.0)).profit < 0)
        val allFixed = chk(free.copy(parts = listOf(part("a", 50.0, 3, 5.0), part("b", 120.0, 1, 7.9))))
        assertEquals(22.9, allFixed.price, 1e-9); assertEquals(listOf(15.0, 7.9), allFixed.lineTotals)
        val mix = free.copy(parts = listOf(part("a", 50.0, 3, 5.0), part("b", 120.0)))
        val mx = chk(mix); assertEquals(5.0, mx.unitPrices[0], 1e-9); assertTrue(mx.lineTotals[1] > 0)
        assertEquals(5.0, chk(mix.copy(manualPrice = 30.0)).unitPrices[0], 1e-9)
        chk(mix.copy(manualPrice = 10.0))
        val tp = CostEngine.compute(mix.copy(targetProfit = 20.0), base.copy(settings = base.settings.copy(rounding = Rounding.NONE)))
        assertEquals(20.0, tp.profit, 0.01); assertEquals(5.0, tp.unitPrices[0], 1e-9)
        assertEquals(f.price, CostEngine.suggested(mix.copy(manualPrice = 99.0), base).price, 1e-9)
        assertEquals(listOf(33.34, 33.33, 33.33), CostEngine.splitCents(100.0, listOf(1.0, 1.0, 1.0)))
        assertEquals(listOf(20.0, 40.0), PurchaseStats.splitOrder(60.0, listOf(1.0, 1.0), listOf(10.0, 20.0)))
        assertEquals(listOf(30.0, 30.0), PurchaseStats.splitOrder(60.0, listOf(1.0, 1.0), listOf(10.0, 0.0)))
    }

    @Test fun schermate() {
        val ctx = ins.targetContext
        File(ctx.filesDir, "data.json").writeText(old)
        val repo = Repository(ctx)
        repo.upsertPurchase("n", Purchase(day = d(2026, 11, 27), spools = 2, totalPaid = 31.98, shop = "Bambu Store"))
        repo.addToCatalog(repo.data.value.quotes[0].parts[0])
        ActivityScenario.launch(MainActivity::class.java)
        tap("Filamenti"); tap("Acquisti 1")
        r.onNodeWithContentDescription("Aggiungi").performClick()
        type("Totale pagato (€)", "60")
        tapIn("Quale"); tap("PLA · Bambu Lab · Nero")
        tapIn("+ Altro filamento nello stesso ordine")
        r.onAllNodesWithText("Quale").onLast().performScrollTo().performClick(); tap("PLA Silk · Bambu Lab · Oro")
        type("Bobine", "2"); shot("1-ordine-kg")
        type("€ l'una", "15", 0); type("€ l'una", "30", 1); shot("2-ordine-listino")
        r.onNodeWithText("40,00 €", substring = true).assertDoesNotExist()
        r.onNodeWithText("Salva").performClick(); shot("3-acquisti")
        Repository(ctx).data.value.filaments.let { l ->
            assertEquals(30.0, l.first { it.id == "n" }.lastPurchase!!.totalPaid, 1e-9)
            assertEquals(15.0, l.first { it.id == "n" }.pricePerKg, 1e-9)
            assertEquals(30.0, l.first { it.id == "s" }.pricePerKg, 1e-9)
            assertEquals(l.first { it.id == "n" }.lastPurchase!!.orderId, l.first { it.id == "s" }.lastPurchase!!.orderId)
        }
        val e = PurchaseStats.all(Repository(ctx).data.value.filaments)
        assertEquals(4, PurchaseStats.csv(e).trim().lines().size)
        r.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(6)
        r.onAllNodes(hasText("PLA Silk · Oro") and hasClickAction()).onFirst().performClick(); shot("4-riga-ordine"); tap("Annulla")
        tap("Pezzi 1"); r.onNodeWithContentDescription("Prezzo fisso").performClick()
        type("Prezzo per il cliente (€)", "5"); shot("5-prezzo-pezzo"); tap("Salva"); shot("6-pezzi")
        tap("Portachiavi"); Thread.sleep(500); calm(); calm()
        r.onNodeWithText("Prezzo fisso 5,00 € a pezzo", substring = true).performScrollTo(); shot("7-calcolo")
        tapIn("Prezzo"); type("Prezzo totale per il cliente", "1"); r.onNodeWithText("Composizione del prezzo").performScrollTo(); shot("8-sotto-costo")
        r.onNodeWithText("Sotto costo: con questo", substring = true).assertExists()
        type("Prezzo totale per il cliente", ""); r.waitForIdle()
        type("Prezzo totale per il cliente", "12,5"); r.onNodeWithText("Composizione del prezzo").performScrollTo(); shot("9-prezzo")
        r.onAllNodesWithText("Salva").onLast().performScrollTo().performClick(); r.waitForIdle()
        Repository(ctx).data.value.quotes.last().let { assertEquals(12.5, it.savedPrice, 1e-9); assertEquals(12.5, it.manualPrice!!, 1e-9) }
        Thread.sleep(500); calm()
        r.onAllNodesWithText("Prezzo fisso", substring = true).onFirst().performScrollTo().performClick(); shot("10-dialogo"); tap("Togli prezzo fisso")
        tapIn("Ricarico %"); r.onNodeWithText("Composizione del prezzo").performScrollTo(); shot("11-ricarico")
        r.onAllNodesWithContentDescription("Modifica").onFirst().performScrollTo().performClick()
        r.onNodeWithText("Prezzo fisso a pezzo (€)").performScrollTo().performTextReplacement("0,5"); shot("12-editor")
    }
}
