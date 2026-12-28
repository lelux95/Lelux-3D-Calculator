package com.lelux.calc3d.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lelux.calc3d.calc.Fmt
import com.lelux.calc3d.calc.PurchaseEntry
import com.lelux.calc3d.calc.PurchaseStats
import com.lelux.calc3d.data.Filament
import com.lelux.calc3d.data.Purchase
import com.lelux.calc3d.data.newId
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Acquisto di un filamento da inserire (purchase = null) o da modificare. */
data class PurchaseEdit(val filamentId: String, val purchase: Purchase?)

private const val DAY_MS = 86_400_000L

private fun spoolsLabel(p: Purchase) = "${p.spools} × ${Fmt.num(p.spoolKg)} kg"

private fun monthName(m: Int, style: TextStyle = TextStyle.FULL_STANDALONE) =
    java.time.Month.of(m).getDisplayName(style, Locale.ITALIAN).replaceFirstChar { it.uppercase() }

// ---------- Storico di tutti gli acquisti ----------

@Composable
fun PurchaseHistory(vm: AppViewModel, filaments: List<Filament>, onEdit: (PurchaseEntry) -> Unit) {
    val all = remember(filaments) { PurchaseStats.all(filaments) }
    if (all.isEmpty()) {
        Text("Nessun acquisto registrato. Tocca \"Acquisto\" per inserire il primo: puoi mettere anche quelli passati, con la loro data.",
            Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val context = LocalContext.current
    val years = PurchaseStats.years(all)
    var chosenYear by remember { mutableStateOf<Int?>(null) }
    val year = chosenYear?.takeIf { it in years }
    val shown = if (year == null) all else all.filter { it.date.year == year }

    // Per il grafico parte dal tipo comprato piu' spesso: mescolare materiali diversi non direbbe nulla
    val types = remember(all) { all.groupBy { it.filament.type }.toList().sortedByDescending { it.second.size }.map { it.first } }
    var chosenType by remember { mutableStateOf<String?>(null) }
    val type = chosenType?.takeIf { it in types } ?: types.first()

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = year == null, onClick = { chosenYear = null }, label = { Text("Tutti") })
                years.forEach { y -> FilterChip(selected = year == y, onClick = { chosenYear = y }, label = { Text("$y") }) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Spesa totale", Fmt.euro(PurchaseStats.spent(shown)), Modifier.fillMaxWidth(), highlight = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Comprati", "${Fmt.num(PurchaseStats.kg(shown))} kg", Modifier.weight(1f),
                        sub = PurchaseStats.spools(shown).let { if (it == 1) "1 bobina" else "$it bobine" })
                    StatTile("Media", "${Fmt.euro(PurchaseStats.averagePerKg(shown))}/kg", Modifier.weight(1f),
                        sub = if (shown.size == 1) "1 acquisto" else "${shown.size} acquisti")
                }
            }
        }
        item {
            SectionCard(if (year == null) "Spesa per anno" else "Spesa per mese") {
                if (year == null) Bars(PurchaseStats.byYear(all).map { (y, v) -> "$y" to v })
                else Bars(PurchaseStats.byMonth(all, year).mapIndexed { i, v -> monthName(i + 1).take(1) to v })
            }
        }
        item {
            SectionCard("Andamento del prezzo") {
                Selector("Tipo di filamento", types, type, { it }, { chosenType = it }, Modifier.fillMaxWidth())
                PriceChart(PurchaseStats.priceTrend(all.filter { it.filament.type == type }))
            }
        }
        item {
            OutlinedButton(onClick = { shareFile(context, vm.purchasesCsv(shown), "text/csv", "Acquisti filamenti") }, Modifier.fillMaxWidth()) {
                Text(if (year == null) "Esporta tutti gli acquisti (CSV)" else "Esporta gli acquisti $year (CSV)")
            }
        }
        shown.groupBy { it.date.year to it.date.monthValue }.forEach { (ym, list) ->
            item(key = "mese-${ym.first}-${ym.second}") {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text("${monthName(ym.second)} ${ym.first}", Modifier.weight(1f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(Fmt.euro(PurchaseStats.spent(list)), fontWeight = FontWeight.Bold)
                }
            }
            items(list, key = { it.purchase.id }) { e ->
                PurchaseRow(
                    title = listOf(e.filament.type, e.filament.colorName).filter { it.isNotBlank() }.joinToString(" · "),
                    sub = listOf(e.filament.brand, spoolsLabel(e.purchase), e.purchase.shop).filter { it.isNotBlank() }.joinToString(" · "),
                    day = e.purchase.day, purchase = e.purchase, colorHex = e.filament.colorHex, onClick = { onEdit(e) },
                )
            }
        }
        item { Spacer(Modifier.size(88.dp)) }
    }
}

@Composable
private fun PurchaseRow(title: String, sub: String, day: Long, purchase: Purchase, colorHex: String?, change: Double? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (colorHex != null) { ColorDot(colorHex, 26.dp); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            if (colorHex != null) Text(Fmt.day(day), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.euro(purchase.totalPaid), fontWeight = FontWeight.Bold)
            Text("${Fmt.euro(purchase.pricePerKg)}/kg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (change != null && kotlin.math.abs(change) >= 0.05) {
                Text((if (change > 0) "▲ +" else "▼ ") + Fmt.percent(change), style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold, color = if (change > 0) Bad else Good)
            }
        }
    }
}

// ---------- Scheda del singolo filamento ----------

@Composable
fun FilamentDetail(
    f: Filament, onEdit: () -> Unit, onDelete: () -> Unit, onAddPurchase: () -> Unit,
    onEditPurchase: (Purchase) -> Unit, onDismiss: () -> Unit,
) {
    val list = f.purchasesByDate
    val entries = list.map { PurchaseEntry(f, it) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Suppress("DEPRECATION")
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.ArrowBack, "Indietro") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Modifica") }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Elimina") }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(f.colorHex, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(listOf(f.type, f.colorName).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            if (f.brand.isNotBlank()) Text(f.brand, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    StatTile("Prezzo nei preventivi", "${Fmt.euro(f.pricePerKg)}/kg", Modifier.fillMaxWidth(), highlight = true,
                        sub = f.lastPurchase?.let { "ultimo acquisto del ${Fmt.day(it.day)}" } ?: "inserito a mano")
                    if (list.isEmpty()) {
                        Text("Nessun acquisto registrato. Aggiungi quelli passati con la loro data: il prezzo nei preventivi seguirà l'ultimo.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("Speso", Fmt.euro(PurchaseStats.spent(entries)), Modifier.weight(1f), sub = "${Fmt.num(PurchaseStats.kg(entries))} kg")
                            StatTile("Media", "${Fmt.euro(PurchaseStats.averagePerKg(entries))}/kg", Modifier.weight(1f),
                                sub = "minimo ${Fmt.euro(list.minOf { it.pricePerKg })}")
                        }
                        if (list.size > 1) SectionCard("Andamento del prezzo") { PriceChart(PurchaseStats.priceTrend(entries)) }
                        Text("Acquisti", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        list.forEachIndexed { i, p ->
                            val prev = list.getOrNull(i + 1)?.pricePerKg ?: 0.0
                            PurchaseRow(
                                title = Fmt.day(p.day),
                                sub = listOf(spoolsLabel(p), p.shop).filter { it.isNotBlank() }.joinToString(" · "),
                                day = p.day, purchase = p, colorHex = null,
                                change = if (prev > 0) (p.pricePerKg / prev - 1) * 100 else null,
                                onClick = { onEditPurchase(p) },
                            )
                        }
                        if (list.size > 1) Text("La percentuale confronta il prezzo al kg con l'acquisto precedente.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Button(onClick = onAddPurchase, Modifier.fillMaxWidth().padding(16.dp).height(52.dp), shape = RoundedCornerShape(16.dp)) {
                    Text("Aggiungi acquisto", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------- Inserimento ----------

@Composable
fun PurchaseDialog(vm: AppViewModel, edit: PurchaseEdit, onDismiss: () -> Unit) {
    val data by vm.data.collectAsState()
    val old = edit.purchase
    fun plain(v: Double) = Fmt.num(v).replace(".", "")

    var day by remember { mutableStateOf(old?.day ?: LocalDate.now().toEpochDay()) }
    var spools by remember { mutableStateOf((old?.spools ?: 1).toString()) }
    var kg by remember { mutableStateOf(plain(old?.spoolKg ?: 1.0)) }
    var total by remember { mutableStateOf(old?.let { plain(it.totalPaid) } ?: "") }
    var shop by remember { mutableStateOf(old?.shop ?: "") }
    var pickDate by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    val filament = data.filaments.firstOrNull { it.id == edit.filamentId }
    val n = spools.toIntOrNull() ?: 0
    val w = Fmt.parse(kg) ?: 0.0
    val paid = Fmt.parse(total) ?: 0.0
    val valid = filament != null && n > 0 && w > 0 && paid > 0
    val shops = remember(data.filaments) {
        PurchaseStats.all(data.filaments).map { it.purchase.shop }.filter { it.isNotBlank() }.distinct().take(6)
    }

    fun save(): Boolean {
        val f = filament ?: return false
        if (!valid) return false
        vm.repo.upsertPurchase(f.id, (old ?: Purchase()).copy(day = day, spools = n, spoolKg = w, totalPaid = paid, shop = shop.trim()))
        return true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        // La finestra si accorcia sopra la tastiera, cosi' "Salva" resta sempre visibile
        modifier = Modifier.imePadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(if (old == null) "Nuovo acquisto" else "Modifica acquisto") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (filament != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(filament.colorHex, 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(filament.label, fontWeight = FontWeight.SemiBold)
                    }
                }
                old?.orderId?.let { id ->
                    val order = PurchaseStats.all(data.filaments).filter { it.purchase.orderId == id }
                    if (order.size > 1) Text("Fa parte di un ordine di ${order.size} filamenti, in tutto ${Fmt.euro(PurchaseStats.spent(order))}. Qui modifichi solo questa riga.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { pickDate = true }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Comprato il ${Fmt.day(day)}")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextIn("Bobine", spools, { t -> spools = t.filter { it.isDigit() }.take(3) }, Modifier.weight(1f), keyboard = KeyboardType.Number)
                    TextIn("Kg a bobina", kg, { kg = it }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
                }
                TextIn("Totale pagato (€)", total, { total = it }, placeholder = "Spedizione compresa", keyboard = KeyboardType.Decimal)
                Text(if (n > 0 && w > 0 && paid > 0) "${Fmt.euro(paid / (n * w))}/kg" else "Il prezzo al kg si calcola da solo",
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                TextIn("Negozio (facoltativo)", shop, { shop = it })
                if (shops.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    shops.forEach { s -> FilterChip(selected = s == shop, onClick = { shop = s }, label = { Text(s) }) }
                }
                if (old == null) TextButton(enabled = valid, onClick = {
                    // Utile per inserire di seguito gli acquisti passati: data e negozio restano
                    if (save()) { vm.toast("Acquisto registrato"); total = "" }
                }) { Text("Salva e inseriscine un altro") }
                else TextButton(onClick = { askDelete = true }) { Text("Elimina acquisto", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { if (save()) onDismiss() }) { Text("Salva") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (old == null) "Chiudi" else "Annulla") } },
    )

    if (pickDate) DayPicker(day, { day = it }, { pickDate = false })
    if (askDelete && old != null) ConfirmDialog("Eliminare l'acquisto?", "Del ${Fmt.day(old.day)}, ${Fmt.euro(old.totalPaid)}. L'operazione non si può annullare.", "Elimina", {
        vm.repo.deletePurchase(edit.filamentId, old.id)
        onDismiss()
    }, { askDelete = false })
}

@Composable
private fun DayPicker(day: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = day * DAY_MS)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onPick(Math.floorDiv(it, DAY_MS)) }; onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    ) { DatePicker(state) }
}

// ---------- Ordine con uno o piu' filamenti ----------

private data class OrderRow(val key: String = newId(), val filamentId: String? = null, val spools: String = "1", val kg: String = "1", val list: String = "") {
    val n: Int get() = spools.toIntOrNull() ?: 0
    val w: Double get() = Fmt.parse(kg) ?: 0.0
    val totalKg: Double get() = n * w
    val totalList: Double get() = n * (Fmt.parse(list) ?: 0.0)
    val ok: Boolean get() = filamentId != null && totalKg > 0
}

@Composable
fun OrderDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val data by vm.data.collectAsState()
    var day by remember { mutableStateOf(LocalDate.now().toEpochDay()) }
    var shop by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf(listOf(OrderRow())) }
    var pickDate by remember { mutableStateOf(false) }
    var newFor by remember { mutableStateOf<String?>(null) }
    var askClose by remember { mutableStateOf(false) }

    val paid = Fmt.parse(total) ?: 0.0
    val shares = PurchaseStats.splitOrder(paid, rows.map { it.totalKg }, rows.map { it.totalList })
    val valid = paid > 0 && rows.all { it.ok } && shares.all { it > 0 }
    val someList = rows.any { it.totalList > 0 } && !rows.all { it.totalList > 0 }
    val shops = remember(data.filaments) {
        PurchaseStats.all(data.filaments).map { it.purchase.shop }.filter { it.isNotBlank() }.distinct().take(6)
    }
    fun change(key: String, t: (OrderRow) -> OrderRow) { rows = rows.map { if (it.key == key) t(it) else it } }
    fun save() {
        val order = if (rows.size > 1) newId() else null
        vm.repo.addOrder(rows.mapIndexed { i, r ->
            r.filamentId!! to Purchase(day = day, spools = r.n, spoolKg = r.w, totalPaid = shares[i], shop = shop.trim(), orderId = order)
        })
        vm.toast(if (rows.size == 1) "Acquisto registrato" else "Ordine registrato: ${rows.size} filamenti")
    }
    fun close() { if (total.isNotBlank() || rows.any { it.filamentId != null }) askClose = true else onDismiss() }

    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { close() }) { Icon(Icons.Filled.Close, "Chiudi") }
                    Text("Nuovo acquisto", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { pickDate = true }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Comprato il ${Fmt.day(day)}")
                    }
                    TextIn("Totale pagato (€)", total, { total = it }, placeholder = "Tutto l'ordine, spedizione compresa", keyboard = KeyboardType.Decimal)
                    TextIn("Negozio (facoltativo)", shop, { shop = it })
                    if (shops.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        shops.forEach { s -> FilterChip(selected = s == shop, onClick = { shop = s }, label = { Text(s) }) }
                    }
                    rows.forEachIndexed { i, r ->
                        androidx.compose.runtime.key(r.key) {
                            SectionCard(if (rows.size > 1) "Filamento ${i + 1}" else "Filamento") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Selector("Quale", data.filaments.sortedBy { it.label }, data.filaments.firstOrNull { it.id == r.filamentId }, { it.label },
                                        { f -> change(r.key) { it.copy(filamentId = f.id) } }, Modifier.weight(1f), leading = { ColorDot(it.colorHex, 14.dp) })
                                    if (rows.size > 1) IconButton(onClick = { rows = rows.filterNot { it.key == r.key } }) { Icon(Icons.Filled.Delete, "Togli riga") }
                                }
                                if (r.filamentId == null) TextButton(onClick = { newFor = r.key }) { Text("+ Nuovo filamento") }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextIn("Bobine", r.spools, { t -> change(r.key) { it.copy(spools = t.filter { c -> c.isDigit() }.take(3)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
                                    TextIn("Kg l'una", r.kg, { t -> change(r.key) { it.copy(kg = t) } }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
                                    if (rows.size > 1) TextIn("€ l'una", r.list, { t -> change(r.key) { it.copy(list = t) } }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
                                }
                                if (paid > 0 && r.totalKg > 0) Text("${Fmt.euro(shares[i])} · ${Fmt.euro(shares[i] / r.totalKg)}/kg", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    OutlinedButton(onClick = { rows = rows + OrderRow() }, Modifier.fillMaxWidth()) { Text("+ Altro filamento nello stesso ordine") }
                    if (rows.size > 1) Text(
                        if (someList) "Per dividere in base ai prezzi, compila \"€ l'una\" in tutte le righe. Per ora il totale è diviso in base ai kg."
                        else if (rows.all { it.totalList > 0 }) "Totale diviso in proporzione ai prezzi: spedizione e sconti pesano su tutti allo stesso modo."
                        else "Totale diviso in base ai kg. Se i prezzi sono diversi, scrivi in ogni riga il prezzo di una bobina (\"€ l'una\").",
                        style = MaterialTheme.typography.bodySmall, color = if (someList) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Utile per recuperare gli acquisti passati: data e negozio restano
                    OutlinedButton(enabled = valid, onClick = { save(); total = ""; rows = listOf(OrderRow()) }, modifier = Modifier.weight(1f)) { Text("Salva e altro", maxLines = 1) }
                    Button(enabled = valid, onClick = { save(); onDismiss() }, modifier = Modifier.weight(1f)) { Text("Salva") }
                }
            }
        }
    }
    if (pickDate) DayPicker(day, { day = it }, { pickDate = false })
    newFor?.let { key ->
        val nf = remember(key) { Filament(colorName = "Bianco") }
        FilamentDialog(nf, onSave = { f -> vm.repo.upsertFilament(f); change(key) { it.copy(filamentId = f.id) } }, onDismiss = { newFor = null })
    }
    if (askClose) ConfirmDialog("Chiudere senza salvare?", "L'acquisto che stai inserendo andrà perso.", "Chiudi", onDismiss, { askClose = false })
}

// ---------- Grafici ----------

@Composable
private fun Bars(values: List<Pair<String, Double>>) {
    val max = values.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        values.forEach { (label, v) ->
            Column(Modifier.weight(1f, fill = false).width(64.dp).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (v > 0) "%.0f".format(v) else "", fontSize = 10.sp, maxLines = 1, softWrap = false)
                Box(Modifier.fillMaxWidth().height((95 * v / max).coerceAtLeast(2.0).dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                    .background(if (v > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    Text("Importi in euro", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Linea del prezzo al kg nel tempo; le distanze orizzontali rispettano le date. */
@Composable
private fun PriceChart(points: List<Pair<Long, Double>>) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (points.size < 2) {
        Text("Serve almeno un altro acquisto, in una data diversa, per vedere l'andamento.", style = MaterialTheme.typography.bodySmall, color = muted)
        return
    }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val lo = points.minOf { it.second }
    val hi = points.maxOf { it.second }
    val first = points.first().first
    val span = (points.last().first - first).coerceAtLeast(1).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (hi > lo) "Massimo ${Fmt.euro(hi)}/kg" else "Sempre ${Fmt.euro(hi)}/kg", style = MaterialTheme.typography.labelSmall, color = muted)
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val pad = 8.dp.toPx()
            val h = size.height - 2 * pad
            val pts = points.map { (d, v) ->
                val y = if (hi > lo) pad + h * (1 - ((v - lo) / (hi - lo)).toFloat()) else size.height / 2
                Offset(pad + (size.width - 2 * pad) * ((d - first) / span), y)
            }
            listOf(pad, pad + h).forEach { y -> drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) }
            pts.zipWithNext { a, b -> drawLine(line, a, b, 2.5.dp.toPx(), StrokeCap.Round) }
            pts.forEach { drawCircle(line, 4.5.dp.toPx(), it) }
        }
        if (hi > lo) Text("Minimo ${Fmt.euro(lo)}/kg", style = MaterialTheme.typography.labelSmall, color = muted)
        Row(Modifier.fillMaxWidth()) {
            Text(Fmt.day(points.first().first), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = muted)
            Text(Fmt.day(points.last().first), style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}
