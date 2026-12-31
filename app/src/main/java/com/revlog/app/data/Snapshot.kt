package com.revlog.app.data

import kotlinx.serialization.Serializable

/** Everything the user has entered. This is also the format of the backup file. */
@Serializable
data class Snapshot(
    val formatVersion: Int = FORMAT_VERSION,
    val vehicles: List<Vehicle> = emptyList(),
    val plannedServices: List<PlannedService> = emptyList(),
    val items: List<MaintenanceItem> = emptyList(),
    val records: List<ServiceRecord> = emptyList(),
    val recordItems: List<RecordItem> = emptyList(),
    val photos: List<BillPhoto> = emptyList(),
    val fuel: List<FuelEntry> = emptyList(),
    val readings: List<OdometerReading> = emptyList(),
    val documents: List<VehicleDocument> = emptyList(),
) {
    companion object { const val FORMAT_VERSION = 1 }
}
