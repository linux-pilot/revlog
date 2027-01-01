package com.revlog.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.revlog.app.data.Action
import com.revlog.app.data.LimitFrom
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.PlannedService
import com.revlog.app.data.TimeUnit
import com.revlog.app.domain.Status
import com.revlog.app.domain.VehicleData
import com.revlog.app.text.km
import com.revlog.app.text.label
import com.revlog.app.text.schedule
import com.revlog.app.text.title
import java.time.LocalDate

fun LazyListScope.dueTab(
    data: VehicleData,
    today: LocalDate,
    showUnset: Boolean,
    onShowUnset: () -> Unit,
    showPlan: Boolean,
    onShowPlan: () -> Unit,
    onPlanned: (PlannedService) -> Unit,
    onItem: (MaintenanceItem) -> Unit,
    onLog: (Long) -> Unit,
) {
    val services = data.plannedWithDue(today)
    data.nextService(today)?.let { (service, due) ->
        item {
            SectionTitle("Next service")
            Tile {
                Text(service.title, style = MaterialTheme.typography.headlineSmall)
                StatusText(due, Modifier.padding(top = 4.dp))
                Text(service.schedule(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                SecondaryButton("Mark as done", { onLog(service.id) }, Modifier.fillMaxWidth().padding(top = 16.dp))
            }
        }
    }
    val (set, unset) = data.itemsWithDue(today).partition { it.second.status != Status.NOT_SET }
    item { SectionTitle("Parts and fluids") }
    if (set.isEmpty()) item { Quiet("Add an interval from your manual to any item below.") }
    val sorted = set.sortedWith(compareBy({ it.second.status }, { it.second.kmLeft ?: Int.MAX_VALUE }))
    itemsIndexed(sorted, key = { _, it -> "item${it.first.id}" }) { i, (value, due) ->
        ListRow(i, sorted.size, value.title, value.schedule(), due) { onItem(value) }
    }
    if (unset.isNotEmpty()) {
        val open = showUnset || set.isEmpty()
        if (set.isNotEmpty()) item { LinkButton(if (showUnset) "Hide items without an interval" else "Show ${unset.size} without an interval", onShowUnset) }
        if (open) itemsIndexed(unset, key = { _, it -> "item${it.first.id}" }) { i, (value, _) ->
            ListRow(i, unset.size, value.title, "Add interval") { onItem(value) }
        }
    }
    item { LinkButton("Add an item") { onItem(MaintenanceItem(vehicleId = data.vehicle.id, part = "", action = Action.REPLACE)) } }
    item { LinkButton(if (showPlan) "Hide service plan" else "Show service plan", onShowPlan) }
    if (showPlan) {
        if (services.isEmpty()) item { Quiet("No numbered services added.") }
        itemsIndexed(services, key = { _, it -> "service${it.first.id}" }) { i, (service, due) ->
            ListRow(i, services.size, service.title, service.schedule(), due) { onPlanned(service) }
        }
        item {
            LinkButton("Add a service to the plan") {
                onPlanned(data.planned.lastOrNull()?.following() ?: PlannedService(vehicleId = data.vehicle.id, number = 1, isFree = true))
            }
        }
    }
}

private const val MAX_TIME = 3650

@Composable
fun PlannedServiceSheet(
    initial: PlannedService,
    /** The numbers of the other services. The order of the numbers decides which comes next. */
    taken: Set<Int>,
    onDismiss: () -> Unit,
    onSave: (PlannedService) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var number by rememberSaveable { mutableStateOf(initial.number.toString()) }
    var free by rememberSaveable { mutableStateOf(initial.isFree) }
    var from by rememberSaveable { mutableStateOf(initial.kmFrom?.toString() ?: "") }
    var to by rememberSaveable { mutableStateOf(initial.kmTo?.toString() ?: "") }
    var limit by rememberSaveable { mutableStateOf(initial.limit?.toString() ?: "") }
    var unit by rememberSaveable { mutableStateOf(initial.limitUnit) }
    var countFrom by rememberSaveable { mutableStateOf(initial.limitFrom) }
    var earlier by rememberSaveable { mutableStateOf(initial.doneEarlier) }
    // Any change to the form clears the message.
    var error by rememberSaveable(number, free, from, to, limit, unit, countFrom, earlier) { mutableStateOf<String?>(null) }
    FormSheet(
        error = error,
        title = if (onDelete == null) "Add service" else "Edit service",
        changed = isChanged(number, free, from, to, limit, unit, countFrom, earlier),
        onDismiss = onDismiss,
        onDelete = onDelete,
        onSave = {
            val n = number.toIntOrNull() ?: 0
            val a = from.toIntOrNull()
            val b = to.toIntOrNull()
            val time = limit.toIntOrNull()
            error = when {
                n < 1 -> "Enter the service number."
                n in taken -> "Service number $n is already in the plan. Free and paid services share one count."
                a == null && b == null && time == null -> "Enter a km or time limit."
                a != null && b != null && a > b -> "The first km value must be the lower one."
                time != null && time !in 1..MAX_TIME -> "Enter a time limit from 1 to $MAX_TIME."
                else -> null
            }
            if (error == null) onSave(
                initial.copy(
                    number = n, isFree = free, kmFrom = a, kmTo = b, limit = time,
                    limitUnit = unit, limitFrom = countFrom, doneEarlier = earlier,
                ),
            )
        },
    ) {
        NumberField("Service number", number, { number = it })
        Choice(null, listOf(true to "Free", false to "Paid"), free) { free = it }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField("From", from, { from = it }, Modifier.weight(1f), suffix = "km")
            NumberField("To", to, { to = it }, Modifier.weight(1f), suffix = "km")
        }
        NumberField("Time limit", limit, { limit = it }, suffix = unitName(unit))
        Choice(null, unitOptions, unit) { unit = it }
        Choice(
            "Time is counted from",
            listOf(LimitFrom.PURCHASE to "Purchase", LimitFrom.PREVIOUS_SERVICE to "Previous service"), countFrom,
        ) { countFrom = it }
        CheckRow("Already done", earlier, { earlier = it }, "Before you started using RevLog")
    }
}

private fun unitName(unit: TimeUnit) = if (unit == TimeUnit.MONTHS) "months" else "days"

@Composable
fun ItemSheet(
    initial: MaintenanceItem,
    currentKm: Int?,
    onDismiss: () -> Unit,
    onSave: (MaintenanceItem) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var part by rememberSaveable { mutableStateOf(initial.part) }
    var action by rememberSaveable { mutableStateOf(initial.action) }
    var everyKm by rememberSaveable { mutableStateOf(initial.everyKm?.toString() ?: "") }
    var every by rememberSaveable { mutableStateOf(initial.every?.toString() ?: "") }
    var unit by rememberSaveable { mutableStateOf(initial.everyUnit) }
    var startKm by rememberSaveable { mutableStateOf(initial.startKm?.toString() ?: "") }
    var startDay by rememberSaveable { mutableStateOf(initial.startDate) }
    // Any change to the form clears the message.
    var error by rememberSaveable(part, action, everyKm, every, unit, startKm, startDay) { mutableStateOf<String?>(null) }
    FormSheet(
        error = error,
        title = if (onDelete == null) "Add item" else initial.title,
        onDismiss = onDismiss,
        confirmDelete = "Tap again to delete it here and from past services",
        changed = isChanged(part, action, everyKm, every, unit, startKm, startDay),
        onDelete = onDelete,
        onSave = {
            val distance = everyKm.toIntOrNull()
            val time = every.toIntOrNull()
            val doneAt = startKm.toIntOrNull()
            error = when {
                part.isBlank() -> "Enter a name."
                distance == 0 -> "Enter a distance above 0 km, or leave it blank."
                time != null && time !in 1..MAX_TIME -> "Enter a time from 1 to $MAX_TIME, or leave it blank."
                // It would hide the reminder until the vehicle had gone that far.
                doneAt != null && currentKm != null && doneAt > currentKm ->
                    "The odometer is at ${km(currentKm)}, so this cannot have been done at ${km(doneAt)}."
                else -> null
            }
            if (error == null) onSave(
                initial.copy(
                    part = part.trim(), action = action, everyKm = distance, every = time, everyUnit = unit,
                    startKm = doneAt, startDate = startDay,
                ),
            )
        },
    ) {
        if (onDelete == null) {
            TextField("Part or job", part, { part = it })
            Choice("What to do", Action.entries.map { it to it.label }, action) { action = it }
        }
        Text("Copy the interval from your owner's manual.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        NumberField("Every", everyKm, { everyKm = it }, suffix = "km")
        NumberField("Or every", every, { every = it }, suffix = unitName(unit))
        Choice(null, unitOptions, unit) { unit = it }
        Text(
            "Last done before using RevLog. Leave blank if you don't know.", color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NumberField("Last done at", startKm, { startKm = it }, suffix = "km")
        DateField("Last done on", startDay, { startDay = it }, onClear = { startDay = null })
    }
}
