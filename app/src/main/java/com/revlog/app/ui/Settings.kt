package com.revlog.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.revlog.app.reminders.Notifications
import com.revlog.app.reminders.Reminders
import com.revlog.app.update.UpdateSection
import java.time.LocalDate

@Composable
fun SettingsScreen(model: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var restore by remember { mutableStateOf<Uri?>(null) }
    var allowed by remember { mutableStateOf(Notifications.allowed(context)) }
    LifecycleResumeEffect(Unit) {
        val now = Notifications.allowed(context)
        if (now && !allowed) Reminders.checkNow(context) // Send what was held back.
        allowed = now
        onPauseOrDispose {}
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(model::backUpTo) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restore = it }

    Page("Settings", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            SectionTitle("Reminders")
            Tile {
                Text(if (allowed) "Notifications are on. RevLog checks once a day and after each new reading." else "Notifications are off, so RevLog cannot remind you.")
                Note("Km reminders use only the readings you enter, so update the odometer now and then.")
                if (!allowed) PrimaryButton("Turn on notifications", {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }, Modifier.fillMaxWidth().padding(top = 16.dp))
            }

            SectionTitle("Backup")
            Tile {
                Text("A backup file holds all vehicles, history and bill photos.")
                Note("It is not encrypted, so keep it somewhere private.")
                SecondaryButton("Save backup file", { create.launch("revlog-${LocalDate.now()}.zip") }, Modifier.fillMaxWidth().padding(top = 16.dp))
                SecondaryButton("Restore from file", { open.launch(arrayOf("application/zip", "application/octet-stream")) }, Modifier.fillMaxWidth().padding(top = 12.dp))
            }

            UpdateSection()

            SectionTitle("About")
            Tile {
                val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
                Text("RevLog $version")
                Note("Free software under the GNU GPL, version 3.")
            }
        }
    }
    restore?.let { uri ->
        ConfirmDialog(
            "Replace everything in RevLog with this backup? Vehicles and history added since the backup will be lost.",
            "Replace", { restore = null },
        ) { restore = null; model.restoreFrom(uri) }
    }
}
