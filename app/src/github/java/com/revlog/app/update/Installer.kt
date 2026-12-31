package com.revlog.app.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.revlog.app.R
import java.io.File

private const val VERSION = "version"
private const val CHANNEL = "updates"

/** Hands a checked file to Android, which also checks that it has the same signature. */
object Installer {
    fun start(context: Context, file: File, version: String) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("revlog.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                // Android fills in the result, so the intent has to be mutable. It names our own receiver.
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallReceiver::class.java).putExtra(VERSION, version),
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
                session.commit(result.intentSender)
            }
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw e
        }
    }
}

/** Android reports here how it went. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val version = intent.getStringExtra(VERSION)
        fun finished(canRetry: Boolean, problem: String? = null) = Updates.finished(context, version, canRetry, problem)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> askUser(context, intent)
            PackageInstaller.STATUS_SUCCESS -> finished(canRetry = true)
            PackageInstaller.STATUS_FAILURE_ABORTED -> finished(canRetry = false)
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                finished(canRetry = false, "This update does not match the installed app.")
            // A full phone can be sorted out by tomorrow. Any other failure would only repeat.
            PackageInstaller.STATUS_FAILURE_STORAGE -> finished(canRetry = true, "There is not enough free space for the update.")
            else -> finished(canRetry = false, "The update could not be installed.")
        }
    }

    private fun askUser(context: Context, intent: Intent) {
        val ask = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
        ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Updates.onScreen()) {
            Updates.askingUser()
            return context.startActivity(ask)
        }
        // Android does not let apps open screens from the background, so ask with a notification there.
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 1, ask, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(
            CHANNEL, 0,
            NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("A RevLog update is ready").setContentText("Tap to install it.")
                .setContentIntent(open).setAutoCancel(true).build(),
        )
        // Asking once is enough. Without this, the same file would be downloaded again every day.
        Updates.finished(context, intent.getStringExtra(VERSION), canRetry = false, problem = null)
    }
}
