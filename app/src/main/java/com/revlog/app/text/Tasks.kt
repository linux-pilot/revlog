package com.revlog.app.text

import com.revlog.app.data.Snapshot
import com.revlog.app.domain.Due
import com.revlog.app.domain.Status
import com.revlog.app.domain.VehicleData
import com.revlog.app.domain.forVehicle
import java.time.LocalDate

/** One thing that needs doing. [key] changes when the due point or urgency does. */
data class Task(val key: String, val title: String, val due: Due)

/** The line for a notification, such as "Engine oil, replace: overdue, 120 km over". */
fun Task.text(): String = "$title: " + due.describe().joinToString(", ").replaceFirstChar { it.lowercase() }

/** Everything due or due soon, most urgent first. The home screen and the notifications both show this list. */
fun VehicleData.tasks(today: LocalDate): List<Task> {
    fun task(kind: String, id: Long, title: String, due: Due) =
        Task("$kind-$id-${due.status}-${due.dueKm}-${due.dueDate}", title, due)
    return (listOfNotNull(nextService(today)?.let { (service, due) -> task("service", service.id, service.title, due) }) +
        itemsWithDue(today).map { (item, due) -> task("item", item.id, item.title, due) } +
        documentsWithDue(today).map { (document, due) -> task("document", document.id, document.displayTitle, due) })
        .filter { it.due.status <= Status.DUE_SOON }.sortedBy { it.due.status }
}

/** Vehicles that need attention first, then the rest. Equally urgent ones stay in name order. */
fun Snapshot.byUrgency(today: LocalDate): List<VehicleData> =
    vehicles.mapNotNull { forVehicle(it.id) }.sortedBy { it.tasks(today).firstOrNull()?.due?.status ?: Status.OK }
