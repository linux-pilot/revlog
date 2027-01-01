package com.revlog.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.revlog.app.data.DocumentKind
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.OdometerReading
import com.revlog.app.data.PlannedService
import com.revlog.app.data.VehicleDocument
import com.revlog.app.domain.VehicleData
import com.revlog.app.text.date
import com.revlog.app.text.km
import java.time.LocalDate

private enum class Tab(val label: String, val button: String) {
    DUE("Due", "Log service"), HISTORY("History", "Log service"), FUEL("Fuel", "Add fill-up"), PAPERS("Papers", "Add document")
}

@Composable
fun VehicleScreen(
    data: VehicleData,
    today: LocalDate,
    model: MainViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onService: (recordId: Long, plannedId: Long) -> Unit,
    onFuel: (Long) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.DUE) }
    var showUnset by rememberSaveable { mutableStateOf(false) }
    var showPlan by rememberSaveable { mutableStateOf(false) }
    var readingOpen by rememberSaveable { mutableStateOf(false) }
    var planned by rememberDraft<PlannedService?>(null)
    var item by rememberDraft<MaintenanceItem?>(null)
    var document by rememberDraft<VehicleDocument?>(null)
    var deleteReading by rememberDraft<OdometerReading?>(null)
    val id = data.vehicle.id

    val onButton = {
        when (tab) {
            Tab.DUE, Tab.HISTORY -> onService(0L, 0L)
            Tab.FUEL -> onFuel(0L)
            Tab.PAPERS -> document = VehicleDocument(vehicleId = id, kind = DocumentKind.INSURANCE)
        }
    }
    Page(
        "", onBack, button = tab.button, onButton = onButton,
        actions = { TextButton(onClick = onEdit) { Text("Edit") } },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(data.vehicle.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                    Text(data.km?.let(::km) ?: "No reading yet", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                    data.lastReadingDate?.let { Text("Read on ${date(it)}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    SecondaryButton("Update km", { readingOpen = true }, Modifier.padding(top = 14.dp, bottom = 24.dp))
                }
                Segmented(Tab.entries.map { it to it.label }, tab, Role.Tab, 2) { tab = it }
            }
            when (tab) {
                Tab.DUE -> dueTab(data, today, showUnset, { showUnset = !showUnset }, showPlan, { showPlan = !showPlan }, { planned = it }, { item = it }, { onService(0L, it) })
                Tab.HISTORY -> historyTab(data, { onService(it, 0L) }, { deleteReading = it })
                Tab.FUEL -> fuelTab(data, onFuel)
                Tab.PAPERS -> documentsTab(data, today) { document = it }
            }
        }
    }

    if (readingOpen) ReadingSheet(data, model) { readingOpen = false }
    planned?.let { value ->
        val close = { planned = null }
        PlannedServiceSheet(value, data.planned.filter { it.id != value.id }.map { it.number }.toSet(), close, { model.edit { save(it) }; close() }, onDelete(value.id) { model.edit { delete(value) }; close() })
    }
    item?.let { value ->
        val close = { item = null }
        ItemSheet(value, data.km, close, { model.edit { save(it) }; close() }, onDelete(value.id) { model.edit { delete(value) }; close() })
    }
    document?.let { value ->
        val close = { document = null }
        DocumentSheet(value, close, { model.edit { save(it) }; close() }, onDelete(value.id) { model.edit { delete(value) }; close() })
    }
    deleteReading?.let { value ->
        ConfirmDialog("Delete the reading of ${km(value.km)} on ${date(value.date)}?", "Delete", { deleteReading = null }) {
            model.edit { delete(value) }; deleteReading = null
        }
    }
}

/** Something with id 0 is not saved yet, so there is nothing to delete. */
private fun onDelete(id: Long, delete: () -> Unit): (() -> Unit)? = delete.takeIf { id != 0L }
