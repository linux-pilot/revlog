package com.revlog.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.revlog.app.data.Vehicle
import com.revlog.app.data.VehicleType
import com.revlog.app.domain.VehicleData
import com.revlog.app.text.date
import java.time.LocalDate

@Composable
fun EditVehicleForm(data: VehicleData, model: MainViewModel, onBack: () -> Unit, onDeleted: () -> Unit) {
    val vehicle = data.vehicle
    var draft by rememberDraft(vehicle)
    val first = data.allReadings().minOfOrNull { it.date }
    val dateError = if (first != null && draft.purchaseDate > first && draft.purchaseDate != vehicle.purchaseDate) {
        "There is already an entry on ${date(first)}, so the purchase cannot be later."
    } else null
    FormScreen(
        title = "Edit vehicle", onBack = onBack, saveLabel = "Save vehicle",
        onDelete = { onDeleted(); model.edit { delete(vehicle) } },
        deleteQuestion = "Delete ${vehicle.name} with its whole service, fuel and document history? This cannot be undone.",
        changed = isChanged(draft),
        onSave = {
            if (nameError(draft.name) == null && dateError == null) {
                val changed = draft.trimmed()
                model.edit { save(changed) }
                onBack()
            }
        },
    ) { VehicleFields(draft, nameError(draft.name), dateError = dateError) { draft = it } }
}

@Composable
fun VehicleFields(
    vehicle: Vehicle,
    nameError: String?,
    purchased: LocalDate? = vehicle.purchaseDate,
    dateError: String? = null,
    dateHelp: String = "Service time limits count from this date",
    onDate: ((LocalDate) -> Unit)? = null,
    onChange: (Vehicle) -> Unit,
) {
    Choice(null, listOf(VehicleType.BIKE to "Bike", VehicleType.SCOOTER to "Scooter"), vehicle.type) { onChange(vehicle.copy(type = it)) }
    TextField("Name", vehicle.name, { onChange(vehicle.copy(name = it)) }, error = nameError, help = "What you call it, such as My Pulsar")
    TextField("Make (optional)", vehicle.make, { onChange(vehicle.copy(make = it)) }, capitals = KeyboardCapitalization.Words)
    TextField("Model (optional)", vehicle.model, { onChange(vehicle.copy(model = it)) }, capitals = KeyboardCapitalization.Words)
    TextField(
        "Registration number (optional)", vehicle.registration, { onChange(vehicle.copy(registration = it)) },
        capitals = KeyboardCapitalization.Characters,
    )
    DateField(
        "Purchase date", purchased, onDate ?: { onChange(vehicle.copy(purchaseDate = it)) },
        error = dateError, help = dateHelp,
    )
}

fun nameError(name: String): String? = if (name.isBlank()) "Enter a name." else null

fun Vehicle.trimmed() = copy(name = name.trim(), make = make.trim(), model = model.trim(), registration = registration.trim().uppercase())
