package com.revlog.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate

@Dao
interface RevLogDao {
    @Query("SELECT * FROM Vehicle ORDER BY name COLLATE NOCASE") suspend fun vehicles(): List<Vehicle>
    @Query("SELECT * FROM PlannedService ORDER BY number") suspend fun plannedServices(): List<PlannedService>
    @Query("SELECT * FROM MaintenanceItem ORDER BY id") suspend fun items(): List<MaintenanceItem>
    @Query("SELECT * FROM ServiceRecord ORDER BY date DESC, km DESC") suspend fun records(): List<ServiceRecord>
    @Query("SELECT * FROM RecordItem") suspend fun recordItems(): List<RecordItem>
    @Query("SELECT * FROM BillPhoto") suspend fun photos(): List<BillPhoto>
    @Query("SELECT * FROM FuelEntry ORDER BY date DESC, km DESC") suspend fun fuel(): List<FuelEntry>
    @Query("SELECT * FROM OdometerReading ORDER BY date DESC, km DESC") suspend fun readings(): List<OdometerReading>
    @Query("SELECT * FROM VehicleDocument ORDER BY expiryDate") suspend fun documents(): List<VehicleDocument>

    /** Returns the new row id, or -1 when an existing row was updated. */
    @Upsert suspend fun save(vehicle: Vehicle): Long
    @Upsert suspend fun save(service: PlannedService): Long
    @Upsert suspend fun save(item: MaintenanceItem): Long
    @Upsert suspend fun save(record: ServiceRecord): Long
    @Upsert suspend fun save(entry: FuelEntry): Long
    @Upsert suspend fun save(reading: OdometerReading): Long
    @Upsert suspend fun save(document: VehicleDocument): Long

    @Delete suspend fun delete(vehicle: Vehicle)
    @Delete suspend fun delete(service: PlannedService)
    @Delete suspend fun delete(item: MaintenanceItem)
    @Delete suspend fun delete(record: ServiceRecord)
    @Delete suspend fun delete(entry: FuelEntry)
    @Delete suspend fun delete(reading: OdometerReading)
    @Delete suspend fun delete(document: VehicleDocument)

    @Query("DELETE FROM RecordItem WHERE recordId = :recordId") suspend fun clearRecordItems(recordId: Long)
    @Query("DELETE FROM BillPhoto WHERE recordId = :recordId") suspend fun clearPhotos(recordId: Long)
    @Query("DELETE FROM Vehicle") suspend fun clearVehicles()

    @Insert suspend fun insertVehicles(rows: List<Vehicle>)
    @Insert suspend fun insertPlanned(rows: List<PlannedService>)
    @Insert suspend fun insertItems(rows: List<MaintenanceItem>)
    @Insert suspend fun insertRecords(rows: List<ServiceRecord>)
    @Insert suspend fun insertRecordItems(rows: List<RecordItem>)
    @Insert suspend fun insertPhotos(rows: List<BillPhoto>)
    @Insert suspend fun insertFuel(rows: List<FuelEntry>)
    @Insert suspend fun insertReadings(rows: List<OdometerReading>)
    @Insert suspend fun insertDocuments(rows: List<VehicleDocument>)

    /** One transaction, so a save happening at the same time is seen whole or not at all. */
    @Transaction
    suspend fun readAll() = Snapshot(
        vehicles = vehicles(), plannedServices = plannedServices(), items = items(), records = records(),
        recordItems = recordItems(), photos = photos(), fuel = fuel(), readings = readings(), documents = documents(),
    )

    @Transaction
    suspend fun addVehicle(
        vehicle: Vehicle,
        reading: OdometerReading?,
        planned: List<PlannedService>,
        items: List<MaintenanceItem>,
    ): Long {
        val id = save(vehicle)
        reading?.let { save(it.copy(vehicleId = id)) }
        insertPlanned(planned.map { it.copy(vehicleId = id) })
        insertItems(items.map { it.copy(vehicleId = id) })
        return id
    }

    /** Swaps mistyped readings for the right one. */
    @Transaction
    suspend fun replaceReadings(wrong: List<OdometerReading>, right: OdometerReading) {
        wrong.forEach { delete(it) }
        save(right)
    }

    @Transaction
    suspend fun saveRecord(record: ServiceRecord, itemIds: Set<Long>, photoFiles: List<String>) {
        val inserted = save(record)
        val id = if (record.id != 0L) record.id else inserted
        clearRecordItems(id)
        insertRecordItems(itemIds.map { RecordItem(id, it) })
        clearPhotos(id)
        insertPhotos(photoFiles.map { BillPhoto(recordId = id, fileName = it) })
    }

    /** Runs as one transaction, so a backup that breaks a rule leaves the current data as it was. */
    @Transaction
    suspend fun replaceAll(data: Snapshot) {
        clearVehicles()
        insertVehicles(data.vehicles)
        insertPlanned(data.plannedServices)
        insertItems(data.items)
        insertRecords(data.records)
        insertRecordItems(data.recordItems)
        insertPhotos(data.photos)
        insertFuel(data.fuel)
        insertReadings(data.readings)
        insertDocuments(data.documents)
    }
}

@Database(
    entities = [
        Vehicle::class, PlannedService::class, MaintenanceItem::class, ServiceRecord::class, RecordItem::class,
        BillPhoto::class, FuelEntry::class, OdometerReading::class, VehicleDocument::class,
    ],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class RevLogDb : RoomDatabase() {
    abstract fun dao(): RevLogDao

    /** Fires after each change, and once at the start if [now]. A new table must be added here too. */
    fun changes(now: Boolean): Flow<*> = invalidationTracker.createFlow(
        "Vehicle", "PlannedService", "MaintenanceItem", "ServiceRecord", "RecordItem",
        "BillPhoto", "FuelEntry", "OdometerReading", "VehicleDocument",
        emitInitialState = now,
    ).conflate()

    companion object {
        fun open(context: Context): RevLogDb =
            Room.databaseBuilder(context, RevLogDb::class.java, "revlog.db").build()
    }
}
