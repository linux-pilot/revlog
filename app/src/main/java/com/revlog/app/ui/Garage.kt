package com.revlog.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.revlog.app.R
import com.revlog.app.data.Snapshot
import com.revlog.app.domain.Missing
import com.revlog.app.domain.VehicleData
import com.revlog.app.domain.forVehicle
import com.revlog.app.text.byUrgency
import com.revlog.app.text.km
import com.revlog.app.text.tasks
import java.time.LocalDate

@Composable
fun GarageScreen(
    data: Snapshot, today: LocalDate, model: MainViewModel, onAdd: () -> Unit, onOpen: (Long) -> Unit, onSettings: () -> Unit,
) {
    var updating by rememberSaveable { mutableStateOf<Long?>(null) }
    val empty = data.vehicles.isEmpty()
    Page(
        if (empty) "" else "My vehicles",
        button = if (empty) "Add your first vehicle" else "Add vehicle", onButton = onAdd, mainButton = empty,
        actions = { IconButton(onClick = onSettings) { Icon(painterResource(R.drawable.ic_settings), "Settings") } },
    ) {
        if (empty) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Never miss a service.", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                Text(
                    "Add your bike or scooter, copy its schedule from the owner’s manual, and RevLog tells you what is due.",
                    style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(data.byUrgency(today), key = { it.vehicle.id }) {
                    VehicleTile(it, today, { updating = it.vehicle.id }) { onOpen(it.vehicle.id) }
                }
            }
        }
    }
    updating?.let(data::forVehicle)?.let { ReadingSheet(it, model) { updating = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VehicleTile(data: VehicleData, today: LocalDate, onUpdate: () -> Unit, onOpen: () -> Unit) = Tile(onOpen) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(data.vehicle.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        val about = listOf("${data.vehicle.make} ${data.vehicle.model}".trim(), data.vehicle.registration)
            .filter { it.isNotBlank() }.joinToString(" · ")
        if (about.isNotEmpty()) Text(about, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(data.km?.let(::km) ?: "No reading yet", style = MaterialTheme.typography.titleLarge)

        val tasks = data.tasks(today)
        tasks.take(2).forEach { (_, name, due) ->
            Text(name, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            StatusText(due, align = TextAlign.Center)
        }
        val unknown = data.itemsWithDue(today).count { it.second.missing == Missing.LAST_DONE }
        val anySet = data.planned.isNotEmpty() || data.items.any { it.everyKm != null || it.every != null }
        val notes = listOfNotNull(
            if (tasks.size > 2) "${tasks.size - 2} more due" else null,
            when {
                unknown == 1 -> "1 item needs its last-done details"
                unknown > 1 -> "$unknown items need their last-done details"
                tasks.isNotEmpty() -> null
                data.km == null -> "Update the odometer to see what is due"
                anySet -> "Nothing due"
                else -> "Add service intervals to get reminders"
            },
        )
        notes.forEach { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
        FlowRow(
            Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            PrimaryButton("Update km", onUpdate)
            SecondaryButton("Details", onOpen)
        }
    }
}
