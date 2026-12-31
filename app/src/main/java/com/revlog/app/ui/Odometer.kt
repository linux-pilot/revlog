package com.revlog.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.revlog.app.data.OdometerReading
import com.revlog.app.domain.Reading
import com.revlog.app.domain.VehicleData
import com.revlog.app.domain.conflictingReading
import com.revlog.app.text.date
import com.revlog.app.text.km
import java.time.LocalDate

/** What is wrong with a typed reading, or null if it fits with the [others]. */
fun readingError(typed: String, date: LocalDate, others: List<Reading>): String? {
    val km = typed.toIntOrNull() ?: return "Enter the odometer reading."
    return conflictingReading(Reading(date, km), others)?.let { "The odometer was ${km(it.km)} on ${date(it.date)}. Check the km or the date." }
}

@Composable
fun OdometerField(typed: String, lastKm: Int?, error: String?, onChange: (String) -> Unit) =
    NumberField("Odometer", typed, onChange, suffix = "km", error = error, help = lastKm?.let { "Last reading: ${km(it)}" })

@Composable
fun ReadingSheet(data: VehicleData, model: MainViewModel, onClose: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    FormSheet("Update odometer", onClose, onSave = {
        error = readingError(typed, day, data.allReadings())
        if (error == null) {
            val reading = OdometerReading(vehicleId = data.vehicle.id, date = day, km = typed.toInt())
            model.edit { save(reading) }
            onClose()
        }
    }) {
        OdometerField(typed, data.km, error) { typed = it; error = null }
        DateField("Date", day, { day = it; error = null })
    }
}
