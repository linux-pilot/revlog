package com.revlog.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.revlog.app.R
import kotlinx.serialization.json.Json

private val MAX_WIDTH = 640.dp

/** Every screen: a plain bar, content kept to a readable width, and at most one main button at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    button: String? = null,
    onButton: () -> Unit = {},
    mainButton: Boolean = true,
    content: @Composable () -> Unit,
) = Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
        CenterAlignedTopAppBar(
            title = { Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium) },
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), "Back") }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background,
            ),
        )
    },
) { padding ->
    Column(
        Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).widthIn(max = MAX_WIDTH).fillMaxWidth()) { content() }
        if (button != null) {
            val wide = Modifier.widthIn(max = MAX_WIDTH).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            if (mainButton) PrimaryButton(button, onButton, wide) else SecondaryButton(button, onButton, wide)
        }
    }
}

@Composable
fun FormScreen(
    title: String,
    onBack: () -> Unit,
    saveLabel: String,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
    deleteQuestion: String = "",
    changed: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    BackHandler(enabled = changed) { confirmDiscard = true }
    Page(title, { if (changed) confirmDiscard = true else onBack() }, button = saveLabel, onButton = onlyOnce(onSave)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            content()
            if (onDelete != null) DeleteButton { confirmDelete = true }
        }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(deleteQuestion, "Delete", onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            onDelete()
        }
    }
    if (confirmDiscard) DiscardDialog({ confirmDiscard = false }) { confirmDiscard = false; onBack() }
}

@Composable
private fun DiscardDialog(onDismiss: () -> Unit, onDiscard: () -> Unit) =
    ConfirmDialog("Discard what you entered?", "Discard", onDismiss, dismiss = "Keep editing", onConfirm = onDiscard)

/** Whether any of [values], the contents of a form, differ from when the form opened. */
@Composable
fun isChanged(vararg values: Any?): Boolean {
    val now = values.joinToString("\u0000")
    val opened = rememberSaveable { now }
    return now != opened
}

/** A screen can still be tapped while it fades out. Without this, a double tap on Save would save twice. */
@Composable
fun onlyOnce(action: () -> Unit): () -> Unit {
    val screen = LocalLifecycleOwner.current.lifecycle
    return { if (screen.currentState == Lifecycle.State.RESUMED) action() }
}

/** A short form that slides up. It closes only when the caller says so, so mistakes can be shown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormSheet(
    title: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    error: String? = null,
    onDelete: (() -> Unit)? = null,
    confirmDelete: String = "Tap again to delete",
    changed: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val close = { if (changed) confirmDiscard = true else onDismiss() }
    val unsaved by rememberUpdatedState(changed)
    // Tapping outside hides the sheet before anyone is asked, so that has to be stopped here. Remembered,
    // because a new function would make a new sheet.
    val mayChange = remember { { to: SheetValue -> (to != SheetValue.Hidden || !unsaved).also { if (!it) confirmDiscard = true } } }
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded), mayChange),
        // Dragging to scroll must not throw away what was typed.
        sheetGesturesEnabled = false,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = close) { Icon(painterResource(R.drawable.ic_close), "Close") }
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            // Next to the button that was just pressed, so it is seen however far the form is scrolled.
            if (error != null) Text(error, Modifier.padding(bottom = 12.dp), color = MaterialTheme.colorScheme.error)
            PrimaryButton("Save", onSave, Modifier.fillMaxWidth())
            if (onDelete != null) DeleteButton(if (confirming) confirmDelete else "Delete") {
                if (confirming) onDelete() else confirming = true
            }
        }
    }
    if (confirmDiscard) DiscardDialog({ confirmDiscard = false }) { confirmDiscard = false; onDismiss() }
}

@Composable
fun ConfirmDialog(question: String, action: String, onDismiss: () -> Unit, dismiss: String = "Cancel", onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    text = { Text(question, color = MaterialTheme.colorScheme.onSurface) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(action, color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } },
)

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Button(
    onClick, modifier.heightIn(min = 50.dp), shape = CircleShape,
    colors = ButtonDefaults.buttonColors(containerColor = ButtonBlue, contentColor = Color.White),
) { Text(text, textAlign = TextAlign.Center) }

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = OutlinedButton(
    onClick, modifier.heightIn(min = 50.dp), shape = CircleShape,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
) { Text(text, textAlign = TextAlign.Center) }

@Composable
private fun DeleteButton(text: String = "Delete", onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(text, color = MaterialTheme.colorScheme.error) }

@Composable
fun LinkButton(text: String, onClick: () -> Unit) = TextButton(onClick, Modifier.heightIn(min = 48.dp)) { Text(text) }

/** Like rememberSaveable, for RevLog's own data. An open form then survives turning the phone or a trip to another app. */
@Composable
inline fun <reified T> rememberDraft(initial: T): MutableState<T> = rememberSaveable(saver = draftSaver<T>()) { mutableStateOf(initial) }

/** Restores nothing, which starts afresh, if the form was saved by another version of the app and no longer fits. */
inline fun <reified T> draftSaver(): Saver<MutableState<T>, String> = Saver(
    save = { Json.encodeToString(it.value) },
    restore = { text ->
        try {
            mutableStateOf(Json.decodeFromString<T>(text))
        } catch (_: IllegalArgumentException) {
            null
        }
    },
)
