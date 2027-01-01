package com.revlog.app.text

import com.revlog.app.data.*
import com.revlog.app.domain.Status
import com.revlog.app.domain.forVehicle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TasksTest {
    private val bought: LocalDate = LocalDate.of(2026, 1, 1)
    private fun tasks(data: Snapshot, today: LocalDate) = data.forVehicle(1)!!.tasks(today)
    private fun data(km: Int) = Snapshot(
        vehicles = listOf(Vehicle(1, "Pulsar", VehicleType.BIKE, purchaseDate = bought)),
        plannedServices = listOf(
            PlannedService(1, 1, 1, true, 500, 750), PlannedService(2, 1, 2, true, 4500, 5000),
        ),
        items = listOf(
            MaintenanceItem(1, 1, "Engine oil", Action.REPLACE, 10000, startKm = 0, startDate = bought),
            MaintenanceItem(2, 1, "Brake fluid", Action.REPLACE),
        ),
        readings = listOf(OdometerReading(1, 1, bought, km)),
    )

    @Test fun `nothing is sent when nothing is due or set`() = assertTrue(tasks(data(100), bought).isEmpty())

    @Test fun `only the next open service is announced`() {
        val tasks = tasks(data(6000), bought)
        assertEquals(listOf("1st free service: overdue, 5,250 km over"), tasks.map { it.text() })
    }

    @Test fun `most urgent comes first and the key changes with urgency`() {
        val late = tasks(data(10500), bought)
        assertEquals(2, late.size)
        val soon = tasks(data(9600), bought).single { it.key.startsWith("item") }
        assertEquals(Status.DUE_SOON, soon.due.status)
        assertNotEquals(soon.key, late.single { it.key.startsWith("item") }.key)
    }

    @Test fun `vehicles that need attention come first and the rest keep their order`() {
        fun vehicle(id: Long, name: String) = Vehicle(id, name, VehicleType.BIKE, purchaseDate = bought)
        fun paper(vehicle: Long, days: Long) = VehicleDocument(vehicle, vehicle, DocumentKind.PUC, expiryDate = bought.plusDays(days))
        val data = Snapshot(
            vehicles = listOf(vehicle(1, "Activa"), vehicle(2, "Hunter"), vehicle(3, "Jupiter"), vehicle(4, "Pulsar")),
            documents = listOf(paper(3, 5), paper(4, -1)),
        )
        assertEquals(listOf("Pulsar", "Jupiter", "Activa", "Hunter"), data.byUrgency(bought).map { it.vehicle.name })
    }

    @Test fun `fill-ups count as readings`() {
        val fuelled = data(100).copy(fuel = listOf(FuelEntry(1, 1, bought.plusDays(9), 600, 5000, 0)))
        assertEquals(Status.DUE, tasks(fuelled, bought.plusDays(9)).single().due.status)
    }
}
