package com.revlog.app.text

import com.revlog.app.data.Action
import com.revlog.app.data.DocumentKind
import com.revlog.app.data.LimitFrom
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.PlannedService
import com.revlog.app.data.TimeUnit
import com.revlog.app.data.VehicleDocument
import com.revlog.app.domain.Due
import com.revlog.app.domain.Missing
import com.revlog.app.domain.Status
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Indian digit grouping, such as 1,25,000. Written out because Java and Android formatters disagree on it. */
fun grouped(value: Long): String {
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val head = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    return "$head,${digits.takeLast(3)}"
}

fun km(value: Int): String = "${grouped(value.toLong())} km"
fun date(value: LocalDate): String = value.format(dateFormat)

fun money(paise: Long): String {
    val fraction = paise % 100
    return "₹" + grouped(paise / 100) + if (fraction == 0L) "" else ".%02d".format(Locale.ENGLISH, fraction)
}

fun litres(millilitres: Long): String = "${BigDecimal.valueOf(millilitres, 3).stripTrailingZeros().toPlainString()} L"
fun economy(kmPerLitre: Double): String = String.format(Locale.ENGLISH, "%.1f km/L", kmPerLitre)

/** Reads "1234.50" as a whole number of the smallest unit, or null if it is not a sensible amount. */
fun parseDecimal(text: String, places: Int): Long? {
    val value = text.trim().toBigDecimalOrNull() ?: return null
    if (value.signum() < 0 || value > BigDecimal(10_000_000)) return null
    return value.movePointRight(places).setScale(0, RoundingMode.HALF_UP).toLong()
}

fun decimalText(value: Long, places: Int): String =
    if (value == 0L) "" else BigDecimal.valueOf(value, places).stripTrailingZeros().toPlainString()

/** An amount as it is typed, with both paise digits, such as "1250.50". */
fun costText(paise: Long): String =
    if (paise % 100 == 0L) decimalText(paise, 2) else BigDecimal.valueOf(paise, 2).toPlainString()

/** The urgency, then what is left or how far past, such as "Due soon", "320 km left", "by 4 Mar 2026". */
fun Due.describe(): List<String> {
    when (missing.takeIf { status == Status.UNKNOWN }) {
        Missing.LAST_DONE -> return listOf("Add when it was last done")
        Missing.ODOMETER -> return listOf("Update the odometer to see this")
        Missing.PREVIOUS_SERVICE -> return listOf("Log the previous service to count from it")
        null -> Unit
    }
    val distance = kmLeft?.let { if (it >= 0) "${km(it)} left" else "${km(-it)} over" }
    val time = daysLeft?.let {
        when {
            it < 0L -> "${interval((-it).toInt(), TimeUnit.DAYS)} late"
            it == 0L -> "today"
            it <= 60L -> "${interval(it.toInt(), TimeUnit.DAYS)} left"
            else -> "by ${date(dueDate!!)}"
        }
    }
    return listOfNotNull(status.label, distance, time)
}

private val Status.label: String? get() = when (this) {
    Status.OVERDUE -> "Overdue"
    Status.DUE -> "Due now"
    Status.DUE_SOON -> "Due soon"
    Status.NOT_SET -> "Not set"
    Status.DONE -> "Done"
    Status.OK, Status.UNKNOWN -> null // What is left, or what is missing, says enough.
}

val Action.label: String get() = when (this) {
    Action.REPLACE -> "Replace"
    Action.TOP_UP -> "Top up"
    Action.INSPECT -> "Inspect"
    Action.CLEAN -> "Clean"
    Action.LUBRICATE -> "Lubricate"
    Action.SERVICE -> "Service"
}

val DocumentKind.label: String get() = when (this) {
    DocumentKind.INSURANCE -> "Insurance"
    DocumentKind.PUC -> "PUC"
    DocumentKind.WARRANTY -> "Warranty"
    DocumentKind.REGISTRATION -> "Registration"
    DocumentKind.OTHER -> "Other"
}

fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

fun interval(n: Int, unit: TimeUnit): String = when (unit) {
    TimeUnit.DAYS -> if (n == 1) "1 day" else "$n days"
    TimeUnit.MONTHS -> if (n == 1) "1 month" else "$n months"
}

val PlannedService.title: String get() = "${ordinal(number)} ${if (isFree) "free" else "paid"} service"
val MaintenanceItem.title: String get() = if (action == Action.SERVICE) part else "$part, ${action.label.lowercase()}"
val VehicleDocument.displayTitle: String get() = title.ifBlank { kind.label }

fun PlannedService.schedule(): String {
    val distance = when {
        kmFrom != null && kmTo != null && kmFrom != kmTo -> "${km(kmFrom).removeSuffix(" km")}–${km(kmTo)}"
        else -> (kmTo ?: kmFrom)?.let(::km)
    }
    val from = if (limitFrom == LimitFrom.PURCHASE) "purchase" else "previous service"
    val time = limit?.let { "${interval(it, limitUnit)} from $from" }
    return listOfNotNull(distance, time).joinToString(" or ").ifEmpty { "No km or time limit set" }
}

fun MaintenanceItem.schedule(): String =
    listOfNotNull(everyKm?.let(::km), every?.let { interval(it, everyUnit) }).joinToString(" or ")
        .let { if (it.isEmpty()) "Add the interval from your manual" else "Every $it" }
