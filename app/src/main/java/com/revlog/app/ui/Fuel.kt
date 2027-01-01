package com.revlog.app.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.revlog.app.data.FuelEntry
import com.revlog.app.domain.VehicleData
import com.revlog.app.domain.fuelEconomy
import com.revlog.app.text.costText
import com.revlog.app.text.date
import com.revlog.app.text.decimalText
import com.revlog.app.text.economy
import com.revlog.app.text.km
import com.revlog.app.text.litres
import com.revlog.app.text.money
import com.revlog.app.text.parseDecimal
import java.time.LocalDate

fun LazyListScope.fuelTab(data: VehicleData, onFuel: (Long) -> Unit) {
    val measured = fuelEconomy(data.fuel)
    item {
        SectionTitle("Fuel economy")
        Tile {
            val latest = data.fuel.firstOrNull { it.id in measured }
            if (latest != null) {
                Text(economy(measured.getValue(latest.id)), style = MaterialTheme.typography.headlineLarge)
                Text("Measured on ${date(latest.date)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text("Log two full-tank fill-ups in a row to see km per litre.")
        }
        SectionTitle("Fill-ups")
    }
    if (data.fuel.isEmpty()) item { Quiet("No fill-ups logged yet.") }
    itemsIndexed(data.fuel, key = { _, it -> "fuel${it.id}" }) { i, entry ->
        val detail = listOfNotNull(
            "${date(entry.date)} · ${km(entry.km)}",
            measured[entry.id]?.let(::economy) ?: if (entry.fullTank) null else "Part fill",
        ).joinToString("\n")
        ListRow(i, data.fuel.size, litres(entry.millilitres), detail, trailing = if (entry.costPaise > 0) money(entry.costPaise) else null) { onFuel(entry.id) }
    }
}

@Composable
fun FuelForm(data: VehicleData, entryId: Long, model: MainViewModel, onBack: () -> Unit) {
    val existing = data.fuel.find { it.id == entryId }
    var day by rememberSaveable { mutableStateOf(existing?.date ?: LocalDate.now()) }
    var km by rememberSaveable { mutableStateOf(existing?.km?.toString() ?: "") }
    var litres by rememberSaveable { mutableStateOf(decimalText(existing?.millilitres ?: 0, 3)) }
    var cost by rememberSaveable { mutableStateOf(costText(existing?.costPaise ?: 0)) }
    var full by rememberSaveable { mutableStateOf(existing?.fullTank ?: true) }
    var missed by rememberSaveable { mutableStateOf(existing?.missedPrevious ?: false) }
    var kmError by rememberSaveable { mutableStateOf<String?>(null) }
    var litresError by rememberSaveable { mutableStateOf<String?>(null) }
    var costError by rememberSaveable { mutableStateOf<String?>(null) }
    var dateError by rememberSaveable { mutableStateOf<String?>(null) }
    FormScreen(
        title = if (existing == null) "Add fill-up" else "Edit fill-up",
        onBack = onBack,
        saveLabel = "Save fill-up",
        changed = isChanged(day, km, litres, cost, full, missed),
        onDelete = existing?.let { { model.edit { delete(it) }; onBack() } },
        deleteQuestion = "Delete this fill-up?",
        onSave = {
            val ml = parseDecimal(litres, 3)?.takeIf { it > 0 }
            val paise = parseCost(cost)
            kmError = readingError(km, day, data.allReadings(exceptFuel = entryId))
            litresError = if (ml == null) "Enter the litres filled." else null
            costError = costError(cost)
            // An entry saved with its date earlier can still have the rest of it corrected.
            dateError = if (day == existing?.date) null else dayError(day, data.vehicle.purchaseDate)
            if (kmError == null && dateError == null && ml != null && paise != null) {
                val entry = FuelEntry(entryId, data.vehicle.id, day, km.toInt(), ml, paise, full, missed)
                model.edit { save(entry) }
                onBack()
            }
        },
    ) {
        DateField("Date", day, { day = it; kmError = null; dateError = null }, error = dateError)
        OdometerField(km, data.km, kmError) { km = it; kmError = null }
        NumberField("Fuel", litres, { litres = it; litresError = null }, suffix = "L", decimal = true, error = litresError)
        CostField(cost, costError) { cost = it; costError = null }
        CheckRow("Filled the tank", full, { full = it }, "Needed to work out km per litre")
        CheckRow("I missed logging a fill-up before this", missed, { missed = it }, "Starts the km per litre count again")
    }
}
