package com.revlog.app.domain

import com.revlog.app.data.FuelEntry
import java.time.LocalDate

data class Reading(val date: LocalDate, val km: Int)

/** The odometer never goes backwards, so the highest real reading is the current one. */
fun currentKm(readings: List<Reading>): Int? = readings.maxOfOrNull { it.km }

/** The reading that contradicts [new], or null if [new] fits between its neighbours. */
fun conflictingReading(new: Reading, others: List<Reading>): Reading? =
    others.filter { it.date < new.date && it.km > new.km }.maxByOrNull { it.km }
        ?: others.filter { it.date > new.date && it.km < new.km }.minByOrNull { it.km }

/**
 * Every reading that cannot be right if [new] is the latest word on its day. Unlike [conflictingReading], this
 * counts a higher reading from the same day, which would otherwise hide the one just typed.
 */
fun contradicting(new: Reading, others: List<Reading>): List<Reading> =
    others.filter { if (it.date > new.date) it.km < new.km else it.km > new.km }

/**
 * Km per litre for each full-tank entry, by entry id. Measured from one full tank to the next,
 * including any part fills between them, because only then is the fuel used actually known.
 */
fun fuelEconomy(entries: List<FuelEntry>): Map<Long, Double> {
    val result = mutableMapOf<Long, Double>()
    var lastFullKm: Int? = null
    var millilitres = 0L
    for (entry in entries.sortedWith(compareBy({ it.km }, { it.date }, { it.id }))) {
        if (entry.missedPrevious) lastFullKm = null
        millilitres += entry.millilitres
        if (entry.fullTank) {
            val from = lastFullKm
            if (from != null && entry.km > from && millilitres > 0) {
                result[entry.id] = (entry.km - from) * 1000.0 / millilitres
            }
            lastFullKm = entry.km
            millilitres = 0
        }
    }
    return result
}
