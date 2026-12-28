package com.lelux.calc3d.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lelux.calc3d.calc.Fmt
import com.lelux.calc3d.calc.CostEngine
import com.lelux.calc3d.data.CatalogItem
import com.lelux.calc3d.data.Defaults
import com.lelux.calc3d.data.Quote
import com.lelux.calc3d.data.Filament
import com.lelux.calc3d.data.Printer

@Composable
fun StockScreen(vm: AppViewModel, openInCalculator: () -> Unit) {
    val data by vm.data.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var editFil by remember { mutableStateOf<Filament?>(null) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var purchaseEdit by remember { mutableStateOf<PurchaseEdit?>(null) }
    var priceItem by remember { mutableStateOf<CatalogItem?>(null) }
    var ordering by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var editPrinter by remember { mutableStateOf<Printer?>(null) }
    var confirmDelete by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Text("Filamenti", Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            PrimaryScrollableTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background, edgePadding = 8.dp) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Catalogo ${data.filaments.size}") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Acquisti ${data.filaments.sumOf { it.purchases.size }}") })
                Tab(tab == 2, { tab = 2 }, text = { Text("Stampanti ${data.printers.size}") })
                Tab(tab == 3, { tab = 3 }, text = { Text("Pezzi ${data.catalog.size}") })
            }
            if (tab == 1) PurchaseHistory(vm, data.filaments, onEdit = { e -> purchaseEdit = PurchaseEdit(e.filament.id, e.purchase) })
            else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Spacer(Modifier.size(4.dp)) }
                when (tab) {
                    0 -> {
                        if (data.filaments.size > 6) item {
                            TextIn("Cerca", search, { search = it }, placeholder = "Marca, tipo o colore")
                        }
                        val words = search.trim().split(" ").filter { it.isNotBlank() }
                        val groups = data.filaments.filter { f -> words.all { f.label.contains(it, ignoreCase = true) } }.sortedWith(compareBy({ it.type }, { it.brand }, { it.colorName }))
                        items(groups, key = { it.id }) { f ->
                            ListRow(
                                leading = { ColorDot(f.colorHex, 28.dp) },
                                title = listOf(f.type, f.colorName).filter { it.isNotBlank() }.joinToString(" · "),
                                sub = listOf(
                                    f.brand, "${Fmt.euro(f.pricePerKg)}/kg",
                                    f.lastPurchase?.let { "ultimo ${Fmt.day(it.day)}" } ?: "nessun acquisto",
                                ).filter { it.isNotBlank() }.joinToString(" · "),
                                onClick = { detailId = f.id },
                                onDelete = null,
                            )
                        }
                        if (data.filaments.isEmpty()) item { Empty("Nessun filamento. Aggiungi quelli che hai comprato e registra i loro acquisti.") }
                    }
                    2 -> {
                        items(data.printers, key = { it.id }) { p ->
                            ListRow(
                                leading = null,
                                title = p.name + if (p.id == data.settings.defaultPrinterId) "  ★" else "",
                                sub = "${Fmt.euro(p.purchasePrice)} · ${p.powerWatts.toInt()} W · ${Fmt.euro(p.purchasePrice / p.lifetimeHours.coerceAtLeast(1.0) + p.maintenancePerHour)}/h macchina",
                                onClick = { editPrinter = p },
                                onDelete = if (data.printers.size > 1) ({ confirmDelete = "Eliminare ${p.name}?" to { vm.repo.deletePrinter(p.id) } }) else null,
                            )
                        }
                        item {
                            Text("★ = stampante predefinita per i nuovi pezzi. Tocca una stampante per modificarla.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> {
                        items(data.catalog, key = { it.id }) { c ->
                            ListRow(
                                leading = { Thumb(c.part.thumbnailFile, 48.dp) },
                                title = c.part.name,
                                sub = "${Fmt.grams(c.part.totalGrams)} · ${Fmt.duration(c.part.printSeconds)} · " + (c.part.unitPrice?.let { "prezzo fisso ${Fmt.euro(it)}" } ?: "prezzo calcolato"),
                                onClick = { vm.addFromCatalog(c.part); openInCalculator() },
                                onEdit = { priceItem = c },
                                onDelete = { confirmDelete = "Togliere ${c.part.name} dai pezzi salvati?" to { vm.repo.deleteCatalog(c.id) } },
                            )
                        }
                        if (data.catalog.isEmpty()) item { Empty("Qui trovi i pezzi che stampi spesso. Quando aggiungi un pezzo spunta \"Salva anche nei pezzi salvati\".") }
                        else item { Text("Tocca un pezzo per aggiungerlo al preventivo aperto, la matita per dargli un prezzo fisso.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                item { Spacer(Modifier.size(88.dp)) }
            }
        }
        if (tab < 3) {
            ExtendedFloatingActionButton(
                onClick = {
                    when (tab) {
                        0 -> editFil = Filament(colorName = "Bianco")
                        1 -> ordering = true
                        else -> editPrinter = Printer(name = "Nuova stampante")
                    }
                },
                icon = { Icon(Icons.Filled.Add, "Aggiungi") },
                text = { Text(listOf("Filamento", "Acquisto", "Stampante")[tab]) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }

    detailId?.let { id ->
        val f = data.filaments.firstOrNull { it.id == id }
        if (f == null) detailId = null
        else FilamentDetail(
            f,
            onEdit = { editFil = f },
            onDelete = {
                val n = f.purchases.size
                confirmDelete = "Eliminare ${f.label}?" + (if (n > 0) " Verranno eliminati anche i suoi acquisti ($n)." else "") to { detailId = null; vm.repo.deleteFilament(f.id) }
            },
            onAddPurchase = { purchaseEdit = PurchaseEdit(f.id, null) },
            onEditPurchase = { p -> purchaseEdit = PurchaseEdit(f.id, p) },
            onDismiss = { detailId = null },
        )
    }
    editFil?.let { f ->
        FilamentDialog(f, onSave = {
            val isNew = data.filaments.none { x -> x.id == it.id }
            vm.repo.upsertFilament(it)
            // Un filamento nuovo si registra di solito perche' lo si e' comprato
            if (isNew) { detailId = it.id; purchaseEdit = PurchaseEdit(it.id, null) }
        }, onDismiss = { editFil = null })
    }
    if (ordering) OrderDialog(vm, onDismiss = { ordering = false })
    priceItem?.let { c ->
        val q = Quote(parts = listOf(c.part))
        UnitPriceDialog(c.part.name, c.part.unitPrice, CostEngine.suggested(q, data).unitPrices.firstOrNull() ?: 0.0,
            profitOf = { CostEngine.unitProfit(c.part, it, q, data) },
            onSave = { vm.repo.setCatalogPrice(c.id, it) }, onDismiss = { priceItem = null })
    }
    purchaseEdit?.let { e -> PurchaseDialog(vm, e, onDismiss = { purchaseEdit = null }) }
    editPrinter?.let { p ->
        PrinterDialog(p, isDefault = data.settings.defaultPrinterId == p.id,
            onSave = { np, def ->
                vm.repo.upsertPrinter(np)
                if (def) vm.repo.updateSettings { it.copy(defaultPrinterId = np.id) }
            }, onDismiss = { editPrinter = null })
    }
    confirmDelete?.let { (msg, action) -> ConfirmDialog(msg, "L'operazione non si può annullare.", "Elimina", action, { confirmDelete = null }) }
}

@Composable
private fun Empty(text: String) {
    Text(text, Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ListRow(leading: (@Composable () -> Unit)?, title: String, sub: String, onClick: () -> Unit, onDelete: (() -> Unit)?, onEdit: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        if (onEdit != null) IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Prezzo fisso") }
        if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Elimina") }
    }
}

@Composable
fun FilamentDialog(initial: Filament, onSave: (Filament) -> Unit, onDismiss: () -> Unit) {
    var f by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filamento") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Selector("Tipo", Defaults.filamentPresets, Defaults.filamentPresets.firstOrNull { it.type == f.type },
                    { it.type }, { pr -> f = f.copy(type = pr.type, density = pr.density, pricePerKg = if (f.pricePerKg <= 0) pr.pricePerKg else f.pricePerKg) }, Modifier.fillMaxWidth())
                TextIn("Tipo (testo libero)", f.type, { f = f.copy(type = it) })
                TextIn("Marca", f.brand, { f = f.copy(brand = it) }, placeholder = "Es. Bambu Lab, Sunlu, eSun")
                TextIn("Nome colore", f.colorName, { f = f.copy(colorName = it) })
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Defaults.namedColors.forEach { (name, hex) ->
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(parseHex(hex))
                                .border(if (f.colorHex.equals(hex, true)) 3.dp else 1.dp,
                                    if (f.colorHex.equals(hex, true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { f = f.copy(colorHex = hex, colorName = if (f.colorName.isBlank() || Defaults.namedColors.any { it.first == f.colorName }) name else f.colorName) }
                        )
                    }
                }
                TextIn("Codice colore", f.colorHex, { f = f.copy(colorHex = it) }, placeholder = "#RRGGBB")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (f.purchases.isEmpty()) NumField("Prezzo", f.pricePerKg, { f = f.copy(pricePerKg = it) }, Modifier.weight(1f), suffix = "€/kg")
                    NumField("Densità", f.density, { f = f.copy(density = it) }, Modifier.weight(1f), suffix = "g/cm³")
                }
                Text(
                    if (f.purchases.isEmpty()) "Il prezzo vale finché non registri un acquisto: poi si usa quello dell'ultimo."
                    else "Prezzo nei preventivi: ${Fmt.euro(f.pricePerKg)}/kg, dall'ultimo acquisto.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(f.copy(colorHex = com.lelux.calc3d.io.ModelImporter.normalizeColor(f.colorHex))); onDismiss() }) { Text("Salva") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

@Composable
fun PrinterDialog(initial: Printer, isDefault: Boolean, onSave: (Printer, Boolean) -> Unit, onDismiss: () -> Unit) {
    var p by remember { mutableStateOf(initial) }
    var def by remember { mutableStateOf(isDefault) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stampante") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Selector("Modello (compila i dati)", Defaults.printerPresets, null, { it.name }, { pr ->
                    p = p.copy(name = pr.name, powerWatts = pr.powerWatts, avgVolumetricSpeed = pr.volumetricSpeed,
                        purchasePrice = if (p.purchasePrice <= 0) pr.suggestedPrice else p.purchasePrice)
                }, Modifier.fillMaxWidth())
                TextIn("Nome", p.name, { p = p.copy(name = it) })
                NumField("Prezzo d'acquisto", p.purchasePrice, { p = p.copy(purchasePrice = it) }, Modifier.fillMaxWidth(), suffix = "€")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Vita utile", p.lifetimeHours, { p = p.copy(lifetimeHours = it) }, Modifier.weight(1f), suffix = "h")
                    NumField("Manutenzione", p.maintenancePerHour, { p = p.copy(maintenancePerHour = it) }, Modifier.weight(1f), suffix = "€/h")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField("Consumo medio", p.powerWatts, { p = p.copy(powerWatts = it) }, Modifier.weight(1f), suffix = "W")
                    NumField("Velocità media", p.avgVolumetricSpeed, { p = p.copy(avgVolumetricSpeed = it) }, Modifier.weight(1f), suffix = "mm³/s")
                }
                Text("La velocità serve solo a stimare il tempo dagli STL. Manutenzione: ugelli, piatti, cinghie, lubrificante.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SwitchRow("Stampante predefinita", null, def) { def = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(p, def); onDismiss() }) { Text("Salva") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}
