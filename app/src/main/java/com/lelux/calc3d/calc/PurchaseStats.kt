package com.lelux.calc3d.calc

import com.lelux.calc3d.data.Filament
import com.lelux.calc3d.data.Purchase
import java.time.LocalDate

/** Un acquisto insieme al filamento a cui appartiene. */
data class PurchaseEntry(val filament: Filament, val purchase: Purchase) {
    val date: LocalDate get() = LocalDate.ofEpochDay(purchase.day)
}

/** Riepiloghi sullo storico acquisti: solo calcoli, nessuna interfaccia. */
object PurchaseStats {

    /**
     * Divide il totale di un ordine tra le sue righe. In proporzione ai kg; se ogni riga ha il prezzo
     * di listino, in proporzione al listino, cosi' spedizione e sconti pesano su tutte allo stesso modo.
     */
    fun splitOrder(total: Double, kg: List<Double>, listPrices: List<Double>): List<Double> =
        CostEngine.splitCents(total, if (listPrices.isNotEmpty() && listPrices.all { it > 0 }) listPrices else kg)

    /** Elenco per Excel, dal piu' recente. */
    fun csv(entries: List<PurchaseEntry>): String {
        fun n(v: Double) = String.format(java.util.Locale.ITALY, "%.2f", v)
        fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("\uFEFFData;Tipo;Marca;Colore;Negozio;Bobine;Kg a bobina;Kg totali;Totale pagato;Prezzo al kg\n")
        entries.forEach { e ->
            val p = e.purchase
            sb.append(listOf(Fmt.day(p.day), esc(e.filament.type), esc(e.filament.brand), esc(e.filament.colorName), esc(p.shop),
                "${p.spools}", n(p.spoolKg), n(p.totalKg), n(p.totalPaid), n(p.pricePerKg)).joinToString(";")).append('\n')
        }
        return sb.toString()
    }

    /** Tutti gli acquisti, dal piu' recente. */
    fun all(filaments: List<Filament>): List<PurchaseEntry> =
        filaments.flatMap { f -> f.purchases.map { PurchaseEntry(f, it) } }.sortedByDescending { it.purchase.day }

    fun years(entries: List<PurchaseEntry>): List<Int> = entries.map { it.date.year }.distinct().sortedDescending()

    fun spent(entries: List<PurchaseEntry>): Double = entries.sumOf { it.purchase.totalPaid }
    fun kg(entries: List<PurchaseEntry>): Double = entries.sumOf { it.purchase.totalKg }
    fun spools(entries: List<PurchaseEntry>): Int = entries.sumOf { it.purchase.spools }
    fun averagePerKg(entries: List<PurchaseEntry>): Double = kg(entries).let { if (it > 0) spent(entries) / it else 0.0 }

    /** Spesa dei dodici mesi di un anno. */
    fun byMonth(entries: List<PurchaseEntry>, year: Int): List<Double> =
        (1..12).map { m -> entries.filter { it.date.year == year && it.date.monthValue == m }.sumOf { it.purchase.totalPaid } }

    /** Spesa per anno, dal primo all'ultimo senza saltare quelli vuoti. */
    fun byYear(entries: List<PurchaseEntry>): List<Pair<Int, Double>> {
        val ys = years(entries)
        if (ys.isEmpty()) return emptyList()
        return (ys.last()..ys.first()).map { y -> y to entries.filter { it.date.year == y }.sumOf { it.purchase.totalPaid } }
    }

    /** Punti del grafico prezzi: un valore per giorno (media pesata se ci sono piu' acquisti). */
    fun priceTrend(entries: List<PurchaseEntry>): List<Pair<Long, Double>> =
        entries.groupBy { it.purchase.day }.toSortedMap().map { (day, list) -> day to averagePerKg(list) }
}
