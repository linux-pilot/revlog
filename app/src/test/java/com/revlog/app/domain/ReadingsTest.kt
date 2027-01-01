package com.revlog.app.domain

import com.revlog.app.data.FuelEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ReadingsTest {
    private val day: LocalDate = LocalDate.of(2026, 6, 1)
    private fun fill(id: Long, km: Int, litres: Double, full: Boolean = true, missed: Boolean = false) =
        FuelEntry(id, 1, day.plusDays(id), km, (litres * 1000).toLong(), 0, full, missed)

    @Test fun `readings cannot go backwards in either direction`() {
        val others = listOf(Reading(day, 1000), Reading(day.plusDays(10), 2000))
        assertNull(conflictingReading(Reading(day.plusDays(5), 1500), others))
        assertEquals(1000, conflictingReading(Reading(day.plusDays(5), 900), others)?.km)
        assertEquals(2000, conflictingReading(Reading(day.plusDays(5), 2500), others)?.km)
        assertNull(conflictingReading(Reading(day, 1100), others))
    }

    @Test fun `a typo is found on the same day and on other days`() {
        val typo = Reading(day, 11500)
        assertEquals(listOf(typo), contradicting(Reading(day, 1150), listOf(Reading(day, 1100), typo)))
        assertEquals(listOf(typo), contradicting(Reading(day.plusDays(2), 1150), listOf(Reading(day, 1100), typo)))
        assertEquals(listOf(Reading(day.plusDays(1), 900)), contradicting(Reading(day, 1000), listOf(Reading(day.plusDays(1), 900), Reading(day, 1000))))
    }

    @Test fun `economy is measured full tank to full tank`() {
        val economy = fuelEconomy(listOf(fill(1, 1000, 5.0), fill(2, 1200, 2.0, full = false), fill(3, 1400, 6.0)))
        assertEquals(setOf(3L), economy.keys)
        assertEquals(50.0, economy.getValue(3), 0.001)
    }

    @Test fun `a missed fill-up breaks the measurement`() {
        val economy = fuelEconomy(listOf(fill(1, 1000, 5.0), fill(2, 1800, 5.0, missed = true), fill(3, 2000, 4.0)))
        assertEquals(setOf(3L), economy.keys)
        assertEquals(50.0, economy.getValue(3), 0.001)
    }

    @Test fun `current km is the highest reading`() {
        assertNull(currentKm(emptyList()))
        assertEquals(2000, currentKm(listOf(Reading(day, 2000), Reading(day, 1000))))
    }
}
