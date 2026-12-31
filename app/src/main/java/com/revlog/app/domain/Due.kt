package com.revlog.app.domain

import com.revlog.app.data.Action
import com.revlog.app.data.LimitFrom
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.PlannedService
import com.revlog.app.data.RecordItem
import com.revlog.app.data.ServiceRecord
import com.revlog.app.data.TimeUnit
import com.revlog.app.data.Vehicle
import com.revlog.app.data.VehicleDocument
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Ordered from most to least urgent, so sorting by status puts urgent things first. */
enum class Status { OVERDUE, DUE, DUE_SOON, UNKNOWN, OK, NOT_SET, DONE }

/** What the user has to add before the rest can be worked out. */
enum class Missing { ODOMETER, LAST_DONE, PREVIOUS_SERVICE }

data class Due(
    val status: Status,
    val dueKm: Int? = null,
    val dueDate: LocalDate? = null,
    val kmLeft: Int? = null,
    val daysLeft: Long? = null,
    val missing: Missing? = null,
)

data class Done(val km: Int?, val date: LocalDate?)

fun LocalDate.plusInterval(n: Int, unit: TimeUnit): LocalDate = when (unit) {
    TimeUnit.DAYS -> plusDays(n.toLong())
    TimeUnit.MONTHS -> plusMonths(n.toLong())
}

/** Warn at 10% of the interval, up to these limits, so a 500 km job does not always show as due soon. */
private const val MAX_SOON_KM = 500
private const val MAX_SOON_DAYS = 15L
private fun soonKm(interval: Int) = minOf(MAX_SOON_KM, interval / 10)
private fun soonDays(intervalDays: Long) = minOf(MAX_SOON_DAYS, intervalDays / 10)

private fun kmStatus(now: Int, opens: Int, limit: Int, soon: Int) = when {
    now > limit -> Status.OVERDUE
    now >= opens -> Status.DUE
    now >= opens - soon -> Status.DUE_SOON
    else -> Status.OK
}

private fun dateStatus(today: LocalDate, limit: LocalDate, soon: Long) = when {
    today > limit -> Status.OVERDUE
    today == limit -> Status.DUE
    today >= limit.minusDays(soon) -> Status.DUE_SOON
    else -> Status.OK
}

/** Whichever comes first. A limit that cannot be worked out never hides one that is due. */
private fun earliest(km: Status?, date: Status?, missing: Missing?): Status =
    listOfNotNull(km, date, if (missing != null) Status.UNKNOWN else null).minOrNull() ?: Status.NOT_SET

/**
 * When [item] was last done. Replacing a part also restarts its smaller jobs: after an oil change,
 * the next top-up is counted from the change. The latest known value wins, because an old bill may be
 * logged after newer details were typed in.
 */
fun lastDone(
    item: MaintenanceItem,
    allItems: List<MaintenanceItem>,
    records: List<ServiceRecord>,
    recordItems: List<RecordItem>,
): Done {
    val counts = allItems.filter {
        it.id == item.id ||
            (it.action == Action.REPLACE && it.part.trim().equals(item.part.trim(), ignoreCase = true))
    }
    val itemIds = counts.map { it.id }.toSet()
    val recordIds = recordItems.filter { it.itemId in itemIds }.map { it.recordId }.toSet()
    val done = records.filter { it.id in recordIds }
    return Done(
        km = (done.map { it.km } + counts.mapNotNull { it.startKm }).maxOrNull(),
        date = (done.map { it.date } + counts.mapNotNull { it.startDate }).maxOrNull(),
    )
}

fun itemDue(item: MaintenanceItem, last: Done, currentKm: Int?, today: LocalDate): Due {
    val everyKm = item.everyKm
    val every = item.every
    val dueKm = if (everyKm != null && last.km != null) last.km + everyKm else null
    val dueDate = if (every != null) last.date?.plusInterval(every, item.everyUnit) else null
    val missing = when {
        (everyKm != null && dueKm == null) || (every != null && dueDate == null) -> Missing.LAST_DONE
        everyKm != null && currentKm == null -> Missing.ODOMETER
        else -> null
    }
    val km = if (dueKm != null && currentKm != null) {
        kmStatus(currentKm, dueKm, dueKm, soonKm(everyKm!!))
    } else null
    val date = dueDate?.let { dateStatus(today, it, soonDays(ChronoUnit.DAYS.between(last.date, it))) }
    return due(km, date, missing, dueKm, dueDate, currentKm, today)
}

/** [services] must all belong to [vehicle]. */
fun plannedDue(
    service: PlannedService,
    vehicle: Vehicle,
    services: List<PlannedService>,
    records: List<ServiceRecord>,
    currentKm: Int?,
    today: LocalDate,
): Due {
    if (service.doneEarlier || records.any { it.plannedServiceId == service.id }) return Due(Status.DONE)

    val opens = service.kmFrom ?: service.kmTo
    val closes = service.kmTo ?: service.kmFrom
    val previous = services.filter { it.number < service.number }.maxByOrNull { it.number }
    val countFrom = when {
        service.limitFrom == LimitFrom.PURCHASE || service.number == 1 -> vehicle.purchaseDate
        // On a used vehicle the plan may start later, so there may be no previous service to count from.
        else -> previous?.let { records.filter { r -> r.plannedServiceId == it.id }.maxOfOrNull { r -> r.date } }
    }
    val dueDate = service.limit?.let { countFrom?.plusInterval(it, service.limitUnit) }
    val missing = when {
        service.limit != null && dueDate == null -> Missing.PREVIOUS_SERVICE
        closes != null && currentKm == null -> Missing.ODOMETER
        else -> null
    }
    val km = if (opens != null && closes != null && currentKm != null) {
        kmStatus(currentKm, opens, closes, soonKm(opens))
    } else null
    val date = dueDate?.let { dateStatus(today, it, soonDays(ChronoUnit.DAYS.between(countFrom, it))) }
    return due(km, date, missing, closes, dueDate, currentKm, today)
}

fun documentDue(document: VehicleDocument, currentKm: Int?, today: LocalDate): Due {
    val km = document.expiryKm?.let { limit -> currentKm?.let { kmStatus(it, limit, limit, MAX_SOON_KM) } }
    val date = document.expiryDate?.let { dateStatus(today, it, MAX_SOON_DAYS) }
    val missing = if (document.expiryKm != null && currentKm == null) Missing.ODOMETER else null
    return due(km, date, missing, document.expiryKm, document.expiryDate, currentKm, today)
}

private fun due(
    km: Status?, date: Status?, missing: Missing?, dueKm: Int?, dueDate: LocalDate?, currentKm: Int?, today: LocalDate,
) = Due(
    status = earliest(km, date, missing),
    missing = missing,
    dueKm = dueKm,
    dueDate = dueDate,
    kmLeft = if (dueKm != null && currentKm != null) dueKm - currentKm else null,
    daysLeft = dueDate?.let { ChronoUnit.DAYS.between(today, it) },
)
