package com.revlog.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.revlog.app.data.OdometerReading
import com.revlog.app.data.ServiceRecord
import com.revlog.app.domain.Status
import com.revlog.app.domain.VehicleData
import com.revlog.app.text.costText
import com.revlog.app.text.date
import com.revlog.app.text.describe
import com.revlog.app.text.km
import com.revlog.app.text.money
import com.revlog.app.text.title
import java.time.LocalDate

fun LazyListScope.historyTab(data: VehicleData, onRecord: (Long) -> Unit, onReading: (OdometerReading) -> Unit) {
    val service = data.records.sumOf { it.costPaise }
    val fuel = data.fuel.sumOf { it.costPaise }
    item {
        SectionTitle("Money spent")
        Tile {
            CostRow("Service", service)
            CostRow("Fuel", fuel)
            CostRow("Total", service + fuel)
        }
        SectionTitle("Services")
    }
    if (data.records.isEmpty()) item { Quiet("No services logged yet.") }
    itemsIndexed(data.records, key = { _, it -> "record${it.id}" }) { i, record ->
        val planned = data.planned.find { it.id == record.plannedServiceId }
        val itemIds = data.recordItems.filter { it.recordId == record.id }.map { it.itemId }
        val names = data.items.filter { it.id in itemIds }.joinToString(" · ") { it.title }
        val bills = data.photos.count { it.recordId == record.id }
        val detail = listOf(
            "${date(record.date)} · ${km(record.km)}", record.workshop, names,
            when (bills) { 0 -> ""; 1 -> "1 bill photo"; else -> "$bills bill photos" },
        ).filter { it.isNotBlank() }.joinToString("\n")
        ListRow(i, data.records.size, planned?.title ?: "Service", detail, trailing = if (record.costPaise > 0) money(record.costPaise) else null) { onRecord(record.id) }
    }
    if (data.odometer.isNotEmpty()) item { SectionTitle("Odometer readings") }
    itemsIndexed(data.odometer, key = { _, it -> "reading${it.id}" }) { i, reading ->
        ListRow(i, data.odometer.size, km(reading.km), date(reading.date)) { onReading(reading) }
    }
}

@Composable
private fun CostRow(label: String, paise: Long) =
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(money(paise))
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceForm(data: VehicleData, recordId: Long, plannedId: Long, model: MainViewModel, onBack: () -> Unit) {
    val existing = data.records.find { it.id == recordId }
    var day by rememberSaveable { mutableStateOf(existing?.date ?: LocalDate.now()) }
    var km by rememberSaveable { mutableStateOf(existing?.km?.toString() ?: "") }
    var planned by rememberSaveable { mutableLongStateOf(existing?.plannedServiceId ?: plannedId) }
    var items by rememberSaveable { mutableStateOf(data.recordItems.filter { it.recordId == recordId }.map { it.itemId }) }
    var workshop by rememberSaveable { mutableStateOf(existing?.workshop ?: "") }
    var cost by rememberSaveable { mutableStateOf(costText(existing?.costPaise ?: 0)) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var photos by rememberSaveable { mutableStateOf(data.photos.filter { it.recordId == recordId }.map { it.fileName }) }
    var kmError by rememberSaveable { mutableStateOf<String?>(null) }
    var costError by rememberSaveable { mutableStateOf<String?>(null) }
    var dateError by rememberSaveable { mutableStateOf<String?>(null) }
    var askNothingDone by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    /** Photos still being copied into the app. Saved, so copying starts again if the phone is turned halfway. */
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(picked) {
        if (picked.isNotEmpty()) {
            val added = model.importPhotos(picked.map(Uri::parse))
            photos = photos + added // Read only now, as one may have been removed meanwhile.
            picked = emptyList()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        picked = picked + uris.map { it.toString() }
    }
    val dueItems = if (existing != null) emptyMap() else
        data.itemsWithDue(LocalDate.now()).filter { it.second.status <= Status.DUE_SOON }.associate { (item, due) -> item.id to due }
    fun save() {
        val record = ServiceRecord(recordId, data.vehicle.id, day, km.toInt(), planned.takeIf { it != 0L }, workshop.trim(), parseCost(cost) ?: 0, notes.trim())
        val ids = items.toSet()
        val files = photos
        model.edit { saveRecord(record, ids, files) }
        onBack()
    }
    FormScreen(
        title = if (existing == null) "Log service" else "Edit service",
        onBack = onBack,
        saveLabel = if (picked.isEmpty()) "Save service" else "Adding photos…",
        onDelete = existing?.let { { model.edit { delete(it) }; onBack() } },
        deleteQuestion = "Delete this service and its bill photos?",
        changed = isChanged(day, km, planned, items.sorted(), workshop, cost, notes, photos, picked),
        onSave = {
            kmError = readingError(km, day, data.allReadings(exceptRecord = recordId))
            costError = costError(cost)
            // An entry saved with its date earlier can still have the rest of it corrected.
            dateError = if (day == existing?.date) null else dayError(day, data.vehicle.purchaseDate)
            if (picked.isEmpty() && kmError == null && costError == null && dateError == null) {
                if (items.isEmpty() && dueItems.isNotEmpty()) askNothingDone = true else save()
            }
        },
    ) {
        DateField("Date", day, { day = it; kmError = null; dateError = null }, error = dateError)
        OdometerField(km, data.km, kmError) { km = it; kmError = null }
        val open = data.plannedWithDue(LocalDate.now()).filter { it.second.status != Status.DONE || it.first.doneEarlier || it.first.id == planned }.map { it.first }
        if (open.isNotEmpty()) {
            Choice("Which service was it?", open.map { it.id to it.title } + (0L to "Other"), planned) { planned = it }
        }
        if (data.items.isNotEmpty()) Column {
            Text("What was done?", style = MaterialTheme.typography.titleMedium)
            Text("Ticked items start counting again from this service.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            data.items.forEach { item ->
                CheckRow(item.title, item.id in items, { on -> items = if (on) items + item.id else items - item.id }, dueItems[item.id]?.describe()?.joinToString(" · "))
            }
        }
        TextField("Workshop (optional)", workshop, { workshop = it }, capitals = KeyboardCapitalization.Words)
        CostField(cost, costError) { cost = it; costError = null }
        TextField("Notes (optional)", notes, { notes = it }, singleLine = false)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEach { name ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AsyncImage(
                        model.repository.photoFile(name), "Bill photo",
                        Modifier.size(104.dp).clip(RoundedCornerShape(8.dp)).clickable { viewing = name },
                        contentScale = ContentScale.Crop,
                    )
                    TextButton(onClick = { photos = photos - name }) { Text("Remove") }
                }
            }
        }
        SecondaryButton("Add bill photo", { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth())
    }
    if (askNothingDone) {
        val names = data.items.filter { it.id in dueItems }.map { it.title }
        val rest = if (names.size > 1) " and ${names.size - 1} more" else ""
        ConfirmDialog(
            "Nothing is ticked under “What was done?”, so RevLog will keep reminding you about ${names.first()}$rest.",
            "Save anyway", { askNothingDone = false }, dismiss = "Go back",
        ) { askNothingDone = false; save() }
    }
    viewing?.let { name -> PhotoViewer(model.repository.photoFile(name)) { viewing = null } }
}
