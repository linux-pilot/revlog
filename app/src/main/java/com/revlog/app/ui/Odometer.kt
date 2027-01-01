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
import com.revlog.app.domain.contradicting
import com.revlog.app.text.date
import com.revlog.app.text.km
import java.time.LocalDate

/** What is wrong with a typed reading, or null if it fits with the [others]. */
fun readingError(typed: String, date: LocalDate, others: List<Reading>): String? {
    val km = typed.toIntOrNull() ?: return "Enter the odometer reading."
    return conflictingReading(Reading(date, km), others)?.let(::conflictText)
}

private fun conflictText(other: Reading) = "The odometer was ${km(other.km)} on ${date(other.date)}. Check the km or the date."

/** Service limits count from the purchase, so nothing can have happened to the vehicle before it. */
fun dayError(day: LocalDate, purchased: LocalDate): String? =
    if (day < purchased) "This is before the purchase date, ${date(purchased)}. To change that, tap Edit on the vehicle." else null

@Composable
fun OdometerField(typed: String, lastKm: Int?, error: String?, onChange: (String) -> Unit) =
    NumberField("Odometer", typed, onChange, suffix = "km", error = error, help = lastKm?.let { "Last reading: ${km(it)}" })

@Composable
fun ReadingSheet(data: VehicleData, model: MainViewModel, onClose: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var dateError by rememberSaveable { mutableStateOf<String?>(null) }
    var askReplace by rememberSaveable { mutableStateOf(false) }
    fun reading() = OdometerReading(vehicleId = data.vehicle.id, date = day, km = typed.toInt())
    /** Readings typed here that the new one shows to be wrong. */
    fun mistyped() = contradicting(Reading(day, typed.toInt()), data.odometer.map { Reading(it.date, it.km) })
    FormSheet("Update odometer", onClose, changed = isChanged(typed, day), onSave = {
        dateError = dayError(day, data.vehicle.purchaseDate)
        error = if (typed.isBlank()) readingError(typed, day, emptyList()) else null
        if (dateError == null && error == null) {
            val wrong = contradicting(Reading(day, typed.toInt()), data.allReadings())
            when {
                wrong.isEmpty() -> { model.edit { save(reading()) }; onClose() }
                // One odd reading is probably the typo. When several disagree, the new one probably is.
                wrong.distinct().size == 1 && wrong.size == mistyped().size -> askReplace = true
                else -> error = conflictText(wrong.maxBy { it.km }) + " You can correct old entries under History and Fuel."
            }
        }
    }) {
        OdometerField(typed, data.km, error) { typed = it; error = null }
        DateField("Date", day, { day = it; error = null; dateError = null }, error = dateError)
    }
    if (askReplace) mistyped().firstOrNull()?.let { old ->
        ConfirmDialog(
            "You entered ${km(old.km)} on ${date(old.date)}, which does not fit with ${km(typed.toInt())}. Was ${km(old.km)} a mistake?",
            "Replace it", { askReplace = false },
        ) {
            val right = reading()
            val wrong = data.odometer.filter { it.date == old.date && it.km == old.km }
            askReplace = false
            model.edit { replaceReadings(wrong, right) }
            onClose()
        }
    }
}
