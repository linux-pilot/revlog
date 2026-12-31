package com.revlog.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

class Converters {
    @TypeConverter fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
    @TypeConverter fun fromEpochDay(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
}

enum class VehicleType { BIKE, SCOOTER }
enum class TimeUnit { DAYS, MONTHS }

/** What a planned service's time limit is counted from. Manufacturers use both. */
enum class LimitFrom { PURCHASE, PREVIOUS_SERVICE }
enum class Action { REPLACE, TOP_UP, INSPECT, CLEAN, LUBRICATE, SERVICE }
enum class DocumentKind { INSURANCE, PUC, WARRANTY, REGISTRATION, OTHER }

@Serializable
@Entity
data class Vehicle(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: VehicleType,
    val make: String = "",
    val model: String = "",
    val registration: String = "",
    @Serializable(LocalDateSerializer::class) val purchaseDate: LocalDate,
)

/** A numbered service from the manual, such as "1st free service, 500-750 km or 2 months". */
@Serializable
@Entity(
    foreignKeys = [ForeignKey(Vehicle::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class PlannedService(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val number: Int,
    val isFree: Boolean,
    val kmFrom: Int? = null,
    val kmTo: Int? = null,
    val limit: Int? = null,
    val limitUnit: TimeUnit = TimeUnit.MONTHS,
    val limitFrom: LimitFrom = LimitFrom.PURCHASE,
    /** Done before the user started using the app, so there is no record for it. */
    val doneEarlier: Boolean = false,
) {
    /** The one after this in the manual, which usually counts its limits the same way. */
    fun following() = PlannedService(
        vehicleId = vehicleId, number = number + 1, isFree = isFree, limitUnit = limitUnit, limitFrom = limitFrom,
    )
}

/** A repeating job, such as "replace engine oil every 6000 km". */
@Serializable
@Entity(
    foreignKeys = [ForeignKey(Vehicle::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class MaintenanceItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val part: String,
    val action: Action,
    val everyKm: Int? = null,
    val every: Int? = null,
    val everyUnit: TimeUnit = TimeUnit.MONTHS,
    /** Last done before the first record in the app. Null means the user does not know. */
    val startKm: Int? = null,
    @Serializable(LocalDateSerializer::class) val startDate: LocalDate? = null,
)

@Serializable
@Entity(
    foreignKeys = [
        ForeignKey(Vehicle::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(PlannedService::class, ["id"], ["plannedServiceId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("vehicleId"), Index("plannedServiceId")],
)
data class ServiceRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    @Serializable(LocalDateSerializer::class) val date: LocalDate,
    val km: Int,
    val plannedServiceId: Long? = null,
    val workshop: String = "",
    val costPaise: Long = 0,
    val notes: String = "",
)

/** Which maintenance items were done during a service. */
@Serializable
@Entity(
    primaryKeys = ["recordId", "itemId"],
    foreignKeys = [
        ForeignKey(ServiceRecord::class, ["id"], ["recordId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(MaintenanceItem::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("itemId")],
)
data class RecordItem(val recordId: Long, val itemId: Long)

@Serializable
@Entity(
    foreignKeys = [ForeignKey(ServiceRecord::class, ["id"], ["recordId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recordId")],
)
data class BillPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordId: Long,
    val fileName: String,
)

@Serializable
@Entity(
    foreignKeys = [ForeignKey(Vehicle::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class FuelEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    @Serializable(LocalDateSerializer::class) val date: LocalDate,
    val km: Int,
    val millilitres: Long,
    val costPaise: Long,
    val fullTank: Boolean = true,
    /** A fill-up before this one was not logged, so economy cannot be measured across it. */
    val missedPrevious: Boolean = false,
)

@Serializable
@Entity(
    foreignKeys = [ForeignKey(Vehicle::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class OdometerReading(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    @Serializable(LocalDateSerializer::class) val date: LocalDate,
    val km: Int,
)

@Serializable
@Entity(
    foreignKeys = [ForeignKey(Vehicle::class, ["id"], ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class VehicleDocument(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val kind: DocumentKind,
    val title: String = "",
    @Serializable(LocalDateSerializer::class) val expiryDate: LocalDate? = null,
    /** Some warranties also end at a distance, such as 5 years or 75,000 km. */
    val expiryKm: Int? = null,
)
