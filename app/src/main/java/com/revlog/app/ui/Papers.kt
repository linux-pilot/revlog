package com.revlog.app.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.revlog.app.data.DocumentKind
import com.revlog.app.data.VehicleDocument
import com.revlog.app.domain.VehicleData
import com.revlog.app.text.date
import com.revlog.app.text.displayTitle
import com.revlog.app.text.km
import com.revlog.app.text.label
import java.time.LocalDate

fun LazyListScope.documentsTab(data: VehicleData, today: LocalDate, onDocument: (VehicleDocument) -> Unit) {
    item { SectionTitle("Papers") }
    if (data.documents.isEmpty()) item { Quiet("Add insurance, PUC or warranty dates to be reminded before they expire.") }
    val sorted = data.documentsWithDue(today).sortedBy { it.second.status }
    itemsIndexed(sorted, key = { _, it -> "document${it.first.id}" }) { i, (value, due) ->
        val expiry = listOfNotNull(value.expiryDate?.let { "Expires ${date(it)}" }, value.expiryKm?.let { "ends at ${km(it)}" }).joinToString(" or ")
        ListRow(i, sorted.size, value.displayTitle, expiry, due) { onDocument(value) }
    }
}

@Composable
fun DocumentSheet(
    initial: VehicleDocument,
    onDismiss: () -> Unit,
    onSave: (VehicleDocument) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var day by rememberSaveable { mutableStateOf(initial.expiryDate) }
    var limit by rememberSaveable { mutableStateOf(initial.expiryKm?.toString() ?: "") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    FormSheet(
        title = if (onDelete == null) "Add document" else "Edit document",
        onDismiss = onDismiss,
        onDelete = onDelete,
        changed = isChanged(kind, title, day, limit),
        onSave = {
            val distance = if (kind == DocumentKind.WARRANTY) limit.toIntOrNull() else null
            error = if (day == null && distance == null) "Choose the expiry date." else null
            if (error == null) onSave(
                initial.copy(kind = kind, title = title.trim(), expiryDate = day, expiryKm = distance),
            )
        },
    ) {
        Choice(null, DocumentKind.entries.map { it to it.label }, kind) { kind = it }
        TextField("Name (optional)", title, { title = it })
        DateField(
            "Expires on", day, { day = it; error = null }, onClear = { day = null },
            allowFuture = true, error = error,
        )
        if (kind == DocumentKind.WARRANTY) {
            NumberField("Or ends at (optional)", limit, { limit = it; error = null }, suffix = "km")
        }
    }
}
