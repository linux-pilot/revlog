package com.revlog.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.revlog.app.data.Action
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.OdometerReading
import com.revlog.app.data.PlannedService
import com.revlog.app.data.Vehicle
import com.revlog.app.data.VehicleType
import com.revlog.app.text.km
import com.revlog.app.text.schedule
import com.revlog.app.text.title
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** The half-finished vehicle. */
@Serializable
private data class NewVehicle(
    val step: Int = 0,
    val isNew: Boolean = true,
    val vehicle: Vehicle,
    /** A used vehicle was not bought today, so its date has to be picked. */
    val datePicked: Boolean = false,
    val km: String = "",
    val showErrors: Boolean = false,
    val planned: List<PlannedService> = emptyList(),
    val items: List<MaintenanceItem> = checklist(vehicle.type),
) {
    val nameError get() = nameError(vehicle.name).takeIf { showErrors }
    val purchased get() = vehicle.purchaseDate.takeIf { isNew || datePicked }
    val dateError get() = if (showErrors && purchased == null) "Choose the date, or your best guess." else null
    val kmError: String? get() {
        val lastDone = items.mapNotNull { it.startKm }.maxOrNull()
        return when {
            !showErrors -> null
            km.isBlank() -> "Enter the current reading. A new vehicle may show a few km."
            lastDone != null && lastDone > km.toInt() -> "You entered a part last done at ${km(lastDone)}, so this cannot be lower."
            else -> null
        }
    }
}

@Composable
fun AddVehicleScreen(model: MainViewModel, onBack: () -> Unit) {
    var draft by rememberDraft(NewVehicle(vehicle = Vehicle(name = "", type = VehicleType.BIKE, purchaseDate = LocalDate.now())))
    val back: () -> Unit = { if (draft.step == 0) onBack() else draft = draft.copy(step = draft.step - 1) }
    BackHandler(enabled = draft.step > 0) { back() }
    val changed = isChanged(draft.copy(step = 0, showErrors = false))
    AnimatedContent(draft.step, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) }) { step ->
        // The next step's buttons take the place of these. Without this, a double tap would press both.
        // The time is for phones with animations turned off.
        val shownAt = remember { SystemClock.uptimeMillis() }
        fun whenStill(action: () -> Unit): () -> Unit = {
            if (!transition.isRunning && SystemClock.uptimeMillis() - shownAt > 300) action()
        }
        when (step) {
            0 -> FormScreen("Add vehicle", whenStill(back), "Next: service schedule", whenStill {
                draft = draft.copy(showErrors = true)
                if (draft.nameError == null && draft.dateError == null && draft.kmError == null) draft = draft.copy(step = 1)
            }, changed = changed) { DetailsStep(draft) { draft = it } }
            1 -> FormScreen("Services in your manual", whenStill(back), "Next: parts and fluids", whenStill { draft = draft.copy(step = 2) }) {
                ServicesStep(draft) { draft = it }
            }
            else -> FormScreen("Parts and fluids", whenStill(back), "Save vehicle", whenStill {
                val vehicle = draft.vehicle.trimmed()
                val reading = OdometerReading(vehicleId = 0, date = LocalDate.now(), km = draft.km.toInt())
                // On a new vehicle every part is as old as the vehicle. On a used one, blank means unknown.
                val items = draft.items.map {
                    if (draft.isNew) it.copy(startKm = it.startKm ?: 0, startDate = it.startDate ?: vehicle.purchaseDate) else it
                }
                val planned = draft.planned
                model.edit { addVehicle(vehicle, reading, planned, items) }
                onBack()
            }) { ItemsStep(draft) { draft = it } }
        }
    }
}

@Composable
private fun DetailsStep(draft: NewVehicle, onChange: (NewVehicle) -> Unit) {
    Choice(null, listOf(true to "New vehicle", false to "Already in use"), draft.isNew) { onChange(draft.copy(isNew = it)) }
    VehicleFields(
        draft.vehicle, draft.nameError, draft.purchased, draft.dateError,
        if (draft.isNew) "Service time limits count from this date" else "When it was first bought new. Service time limits count from this date.",
        onDate = { onChange(draft.copy(vehicle = draft.vehicle.copy(purchaseDate = it), datePicked = true)) },
    ) {
        onChange(draft.copy(vehicle = it, items = if (it.type == draft.vehicle.type) draft.items else checklist(it.type)))
    }
    NumberField("Odometer now", draft.km, { onChange(draft.copy(km = it)) }, suffix = "km", error = draft.kmError)
}

@Composable
private fun ServicesStep(draft: NewVehicle, onChange: (NewVehicle) -> Unit) {
    var editing by rememberDraft<PlannedService?>(null)
    var index by rememberSaveable { mutableIntStateOf(-1) }
    Text(
        if (draft.isNew) "Add each numbered service from the schedule in your owner's manual. The number of free services differs by model."
        else "Add the numbered services still to come. If none are left, skip this step and set a General service interval next.",
    )
    if (draft.planned.isNotEmpty()) Column {
        draft.planned.forEachIndexed { i, service ->
            ListRow(i, draft.planned.size, service.title, if (service.doneEarlier) "Already done" else service.schedule()) { index = i; editing = service }
        }
    }
    SecondaryButton("Add service", {
        index = -1
        editing = draft.planned.lastOrNull()?.following() ?: PlannedService(vehicleId = 0, number = 1, isFree = true)
    }, Modifier.fillMaxWidth())
    editing?.let { service ->
        PlannedServiceSheet(
            service, draft.planned.filterIndexed { i, _ -> i != index }.map { it.number }.toSet(), onDismiss = { editing = null },
            onSave = { onChange(draft.copy(planned = draft.planned.with(index, it).sortedBy { s -> s.number })); editing = null },
            onDelete = { onChange(draft.copy(planned = draft.planned.without(index))); editing = null }.takeIf { index >= 0 },
        )
    }
}

@Composable
private fun ItemsStep(draft: NewVehicle, onChange: (NewVehicle) -> Unit) {
    var editing by rememberDraft<MaintenanceItem?>(null)
    var index by rememberSaveable { mutableIntStateOf(-1) }
    Text(
        if (draft.isNew) "Tap an item to add its interval from your manual. You can leave any blank and add them later."
        else "Tap an item to add its interval and when it was last done. You can leave any blank and add them later.",
    )
    Column {
        draft.items.forEachIndexed { i, item ->
            ListRow(i, draft.items.size, item.title, item.schedule()) { index = i; editing = item }
        }
    }
    SecondaryButton("Add another item", {
        index = -1
        editing = MaintenanceItem(vehicleId = 0, part = "", action = Action.REPLACE)
    }, Modifier.fillMaxWidth())
    editing?.let { item ->
        ItemSheet(
            item, draft.km.toIntOrNull(), onDismiss = { editing = null },
            onSave = { onChange(draft.copy(items = draft.items.with(index, it))); editing = null },
            onDelete = { onChange(draft.copy(items = draft.items.without(index))); editing = null }.takeIf { index >= 0 },
        )
    }
}

/** Replaces the row at [index], or adds one when [index] is -1. */
private fun <T> List<T>.with(index: Int, row: T): List<T> = if (index < 0) this + row else mapIndexed { i, old -> if (i == index) row else old }
private fun <T> List<T>.without(index: Int): List<T> = filterIndexed { i, _ -> i != index }

/** Names only. Intervals stay blank because they differ by model and must come from the user's manual. */
private fun checklist(type: VehicleType): List<MaintenanceItem> = buildList {
    add("General service" to Action.SERVICE)
    add("Engine oil" to Action.REPLACE)
    add("Engine oil" to Action.TOP_UP)
    add("Engine oil filter" to Action.REPLACE)
    if (type == VehicleType.SCOOTER) {
        add("Gear oil" to Action.REPLACE)
        add("Gear oil" to Action.TOP_UP)
        add("Drive belt" to Action.REPLACE)
    } else {
        add("Drive chain" to Action.LUBRICATE)
        add("Coolant" to Action.REPLACE)
    }
    add("Air filter" to Action.CLEAN)
    add("Air filter" to Action.REPLACE)
    add("Spark plug" to Action.REPLACE)
    add("Brake pads or shoes" to Action.INSPECT)
    add("Brake fluid" to Action.REPLACE)
    add("Front fork oil" to Action.REPLACE)
}.map { (part, action) -> MaintenanceItem(vehicleId = 0, part = part, action = action) }
