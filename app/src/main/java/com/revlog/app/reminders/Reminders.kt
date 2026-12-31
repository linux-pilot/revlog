package com.revlog.app.reminders

import android.content.Context
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.revlog.app.RevLogApp
import com.revlog.app.data.Snapshot
import com.revlog.app.domain.forVehicle
import com.revlog.app.text.tasks
import com.revlog.app.text.text
import java.time.LocalDate
import java.util.concurrent.TimeUnit

object Reminders {
    private const val SENT = "sent"

    fun setUp(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "daily-check", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build(),
        )
    }

    /** A new odometer reading can reach a km limit at any time, so this does not wait for the daily check. */
    fun checkNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "check-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReminderWorker>().build(),
        )
    }

    fun send(context: Context, data: Snapshot, today: LocalDate) {
        // Leave alerts unsent while blocked, so they arrive once the user allows notifications.
        if (!Notifications.allowed(context)) return
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val sent = prefs.getStringSet(SENT, emptySet()).orEmpty()
        val due = data.vehicles.mapNotNull { data.forVehicle(it.id) }.associate { it.vehicle to it.tasks(today) }.filterValues { it.isNotEmpty() }
        // What was done since then should not still be announced as due.
        val showing = Notifications.showing(context)
        (showing - due.keys.map { it.id.toInt() }.toSet()).forEach { Notifications.remove(context, it) }
        for ((vehicle, tasks) in due) {
            val id = vehicle.id.toInt()
            val known = tasks.all { it.key in sent }
            // Already announced: refresh it if it is still there, but do not bring it back once swiped away.
            if (!known || id in showing) Notifications.post(context, id, vehicle.name, tasks.map { it.text() }, silent = known)
        }
        prefs.edit { putStringSet(SENT, due.values.flatten().map { it.key }.toSet()) }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as RevLogApp
        Reminders.send(app, app.repository.dao.readAll(), LocalDate.now())
        return Result.success()
    }
}
