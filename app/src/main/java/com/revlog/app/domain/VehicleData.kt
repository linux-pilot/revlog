package com.revlog.app.domain

import com.revlog.app.data.BillPhoto
import com.revlog.app.data.FuelEntry
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.OdometerReading
import com.revlog.app.data.PlannedService
import com.revlog.app.data.RecordItem
import com.revlog.app.data.ServiceRecord
import com.revlog.app.data.Snapshot
import com.revlog.app.data.Vehicle
import com.revlog.app.data.VehicleDocument
import java.time.LocalDate

/** Everything about one vehicle, with what follows from it. */
data class VehicleData(
    val vehicle: Vehicle,
    val planned: List<PlannedService>,
    val items: List<MaintenanceItem>,
    val records: List<ServiceRecord>,
    val recordItems: List<RecordItem>,
    val photos: List<BillPhoto>,
    val fuel: List<FuelEntry>,
    val odometer: List<OdometerReading>,
    val documents: List<VehicleDocument>,
) {
    /** Services and fill-ups are real odometer readings too. */
    fun allReadings(exceptRecord: Long? = null, exceptFuel: Long? = null): List<Reading> =
        odometer.map { Reading(it.date, it.km) } +
            records.filter { it.id != exceptRecord }.map { Reading(it.date, it.km) } +
            fuel.filter { it.id != exceptFuel }.map { Reading(it.date, it.km) }

    val km: Int? = currentKm(allReadings())
    val lastReadingDate: LocalDate? = allReadings().maxOfOrNull { it.date }

    fun plannedWithDue(today: LocalDate): List<Pair<PlannedService, Due>> =
        planned.map { it to plannedDue(it, vehicle, planned, records, km, today) }

    /** Only the next open service: later ones share the same reading and would just repeat it. */
    fun nextService(today: LocalDate): Pair<PlannedService, Due>? = plannedWithDue(today).firstOrNull { it.second.status != Status.DONE }

    fun itemsWithDue(today: LocalDate): List<Pair<MaintenanceItem, Due>> =
        items.map { it to itemDue(it, lastDone(it, items, records, recordItems), km, today) }

    fun documentsWithDue(today: LocalDate): List<Pair<VehicleDocument, Due>> =
        documents.map { it to documentDue(it, km, today) }
}

fun Snapshot.forVehicle(id: Long): VehicleData? {
    val vehicle = vehicles.find { it.id == id } ?: return null
    val ownRecords = records.filter { it.vehicleId == id }
    val recordIds = ownRecords.map { it.id }.toSet()
    return VehicleData(
        vehicle = vehicle,
        planned = plannedServices.filter { it.vehicleId == id }.sortedBy { it.number },
        items = items.filter { it.vehicleId == id },
        records = ownRecords,
        recordItems = recordItems.filter { it.recordId in recordIds },
        photos = photos.filter { it.recordId in recordIds },
        fuel = fuel.filter { it.vehicleId == id },
        odometer = readings.filter { it.vehicleId == id },
        documents = documents.filter { it.vehicleId == id },
    )
}
