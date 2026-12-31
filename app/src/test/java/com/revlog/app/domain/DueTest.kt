package com.revlog.app.domain

import com.revlog.app.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DueTest {
    private val bought: LocalDate = LocalDate.of(2026, 1, 10)
    private val vehicle = Vehicle(1, "NTORQ", VehicleType.SCOOTER, purchaseDate = bought)

    // TVS NTORQ service schedule, May 2020: 1st 500-750 km / 2 months, 2nd 2500-3000 km / 4 months.
    private val first = PlannedService(1, 1, 1, true, 500, 750, 2)
    private val second = PlannedService(2, 1, 2, true, 2500, 3000, 4)
    private val services = listOf(first, second)

    private fun planned(s: PlannedService, km: Int?, today: LocalDate, records: List<ServiceRecord> = emptyList()) =
        plannedDue(s, vehicle, services, records, km, today)

    @Test fun `service window follows the km range`() {
        val day = bought.plusDays(5)
        assertEquals(Status.OK, planned(first, 449, day).status)
        assertEquals(Status.DUE_SOON, planned(first, 450, day).status)
        assertEquals(Status.DUE, planned(first, 500, day).status)
        assertEquals(Status.DUE, planned(first, 750, day).status)
        assertEquals(Status.OVERDUE, planned(first, 751, day).status)
    }

    @Test fun `time limit applies even with few km`() {
        assertEquals(Status.DUE, planned(first, 100, LocalDate.of(2026, 3, 10)).status)
        assertEquals(Status.OVERDUE, planned(first, 100, LocalDate.of(2026, 3, 11)).status)
    }

    @Test fun `recorded and earlier services are done`() {
        val record = ServiceRecord(9, 1, bought.plusDays(20), 600, plannedServiceId = 1)
        assertEquals(Status.DONE, planned(first, 5000, bought.plusYears(1), listOf(record)).status)
        assertEquals(Status.DONE, planned(first.copy(doneEarlier = true), 5000, bought.plusYears(1)).status)
    }

    @Test fun `limit counted from previous service needs that service's date`() {
        val next90 = second.copy(limit = 90, limitUnit = TimeUnit.DAYS, limitFrom = LimitFrom.PREVIOUS_SERVICE)
        assertEquals(Status.UNKNOWN, planned(next90, 100, bought).status)
        val record = ServiceRecord(9, 1, LocalDate.of(2026, 2, 1), 600, plannedServiceId = 1)
        assertEquals(LocalDate.of(2026, 5, 2), planned(next90, 700, bought.plusDays(30), listOf(record)).dueDate)
    }

    @Test fun `a plan that starts later on a used vehicle is not overdue since purchase`() {
        val fifth = PlannedService(5, 1, 5, false, limit = 4, limitFrom = LimitFrom.PREVIOUS_SERVICE)
        val due = plannedDue(fifth, vehicle, listOf(fifth), emptyList(), 40000, bought.plusYears(3))
        assertEquals(Status.UNKNOWN to Missing.PREVIOUS_SERVICE, due.status to due.missing)
        val firstEver = fifth.copy(number = 1)
        assertEquals(Status.OVERDUE, plannedDue(firstEver, vehicle, listOf(firstEver), emptyList(), 40000, bought.plusYears(3)).status)
    }

    @Test fun `missing odometer does not hide an overdue date`() {
        assertEquals(Status.UNKNOWN, planned(first, null, bought).status)
        assertEquals(Status.OVERDUE, planned(first, null, bought.plusMonths(3)).status)
    }

    // NTORQ: engine oil replaced every 6000 km, topped up every 3000 km.
    private val change = MaintenanceItem(1, 1, "Engine oil", Action.REPLACE, 6000, startKm = 0, startDate = bought)
    private val topUp = MaintenanceItem(2, 1, "engine oil ", Action.TOP_UP, 3000, startKm = 0, startDate = bought)
    private val gearOil = MaintenanceItem(3, 1, "Gear oil", Action.REPLACE, 6000, startKm = 0, startDate = bought)
    private val items = listOf(change, topUp, gearOil)

    @Test fun `oil change restarts the top-up but not other parts`() {
        val records = listOf(ServiceRecord(1, 1, bought.plusDays(90), 6000))
        val done = listOf(RecordItem(1, change.id))
        assertEquals(6000, lastDone(change, items, records, done).km)
        assertEquals(6000, lastDone(topUp, items, records, done).km)
        assertEquals(0, lastDone(gearOil, items, records, done).km)
    }

    @Test fun `top-up does not restart the oil change`() {
        val records = listOf(ServiceRecord(1, 1, bought.plusDays(90), 3000))
        assertEquals(0, lastDone(change, items, records, listOf(RecordItem(1, topUp.id))).km)
    }

    @Test fun `an old bill logged later does not replace newer details`() {
        val typed = change.copy(startKm = 40000, startDate = bought)
        val records = listOf(ServiceRecord(1, 1, bought.minusYears(2), 20000))
        assertEquals(Done(40000, bought), lastDone(typed, listOf(typed), records, listOf(RecordItem(1, change.id))))
    }

    @Test fun `a typed oil change also restarts the top-up`() {
        val top = topUp.copy(startKm = null, startDate = null)
        assertEquals(Done(5000, bought), lastDone(top, listOf(change.copy(startKm = 5000), top), emptyList(), emptyList()))
        assertEquals(Done(null, null), lastDone(change.copy(startKm = null, startDate = null), listOf(top), emptyList(), emptyList()))
    }

    @Test fun `says what is missing`() {
        assertEquals(Missing.LAST_DONE, itemDue(change, Done(null, null), 9000, bought).missing)
        assertEquals(Missing.ODOMETER, itemDue(change, Done(0, bought), null, bought).missing)
        assertEquals(Missing.ODOMETER, planned(first, null, bought).missing)
        assertEquals(Missing.PREVIOUS_SERVICE, planned(second.copy(limitFrom = LimitFrom.PREVIOUS_SERVICE), 100, bought).missing)
        assertNull(planned(first, 100, bought).missing)
    }

    @Test fun `item is due at the interval and overdue after it`() {
        val last = Done(600, bought)
        assertEquals(Status.OK, itemDue(change, last, 6099, bought).status)
        assertEquals(Status.DUE_SOON, itemDue(change, last, 6100, bought).status)
        assertEquals(Status.DUE, itemDue(change, last, 6600, bought).status)
        assertEquals(Status.OVERDUE, itemDue(change, last, 6601, bought).status)
    }

    // Pulsar NS200: coolant every 30000 km or 3 years, whichever occurs earlier.
    @Test fun `whichever is earlier`() {
        val coolant = MaintenanceItem(4, 1, "Coolant", Action.REPLACE, 30000, 36, TimeUnit.MONTHS)
        val last = Done(0, bought)
        assertEquals(Status.OVERDUE, itemDue(coolant, last, 8000, bought.plusMonths(36).plusDays(1)).status)
        assertEquals(Status.OVERDUE, itemDue(coolant, last, 30001, bought.plusMonths(5)).status)
        assertEquals(Status.OK, itemDue(coolant, last, 8000, bought.plusMonths(5)).status)
    }

    @Test fun `blank interval is not set and unknown history is unknown`() {
        assertEquals(Status.NOT_SET, itemDue(change.copy(everyKm = null), Done(0, bought), 9000, bought).status)
        val unknown = itemDue(change, Done(null, null), 9000, bought)
        assertEquals(Status.UNKNOWN, unknown.status)
        assertNull(unknown.dueKm)
    }

    @Test fun `warranty ends at km or date`() {
        val warranty = VehicleDocument(1, 1, DocumentKind.WARRANTY, expiryDate = bought.plusYears(5), expiryKm = 75000)
        assertEquals(Status.OK, documentDue(warranty, 1000, bought).status)
        assertEquals(Status.OVERDUE, documentDue(warranty, 75001, bought).status)
        assertEquals(Status.OVERDUE, documentDue(warranty, 1000, bought.plusYears(5).plusDays(1)).status)
    }
}
