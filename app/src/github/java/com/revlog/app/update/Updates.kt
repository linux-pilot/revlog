package com.revlog.app.update

import android.app.ActivityManager
import android.content.Context
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.revlog.app.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** GitHub was reached but refused, such as when people sharing one connection ask more than 60 times an hour. */
private class GitHubBusy(code: Int) : IOException("GitHub answered $code")

object Updates {
    private const val WORK = "update"
    private const val AUTOMATIC = "automatic"
    private const val DECLINED = "declined"
    private val oneAtATime = Mutex()
    private val current = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = current
    val configured: Boolean get() = BuildConfig.GITHUB_REPO.isNotEmpty()

    private fun prefs(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    fun automatic(context: Context): Boolean = prefs(context).getBoolean(AUTOMATIC, true)

    fun setAutomatic(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(AUTOMATIC, on) }
        setUp(context)
    }

    /** A version the user or Android turned down. Offering it again every day would be nagging. Settings still can. */
    fun declined(context: Context): String? = prefs(context).getString(DECLINED, null)

    fun setUp(context: Context) {
        val work = WorkManager.getInstance(context)
        if (!configured || !automatic(context)) {
            work.cancelUniqueWork(WORK)
            return
        }
        // Wi-Fi only, so an update never uses up someone's mobile data.
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build()
        work.enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS).setConstraints(constraints).build(),
        )
    }

    /** For the button in Settings. */
    suspend fun check() = step("Could not check for updates. Check your internet connection.") {
        current.value = UpdateState.Checking
        current.value = newest()?.let(UpdateState::Available) ?: UpdateState.UpToDate
    }

    suspend fun installNow(context: Context, release: Release) = step("The update could not be downloaded. Try again.") {
        current.value = UpdateState.Installing(release)
        install(context, release) { true }
    }

    /** Settings was closed. By the next visit "You have the latest version" may no longer be true. */
    fun forgetResult() = current.update { if (it == UpdateState.UpToDate) UpdateState.Idle else it }

    private suspend fun step(failure: String, block: suspend () -> Unit) = try {
        block()
    } catch (e: CancellationException) {
        current.value = UpdateState.Idle
        throw e
    } catch (_: GitHubBusy) {
        current.value = UpdateState.Failed("GitHub is too busy to check right now. Try again in an hour.")
    } catch (_: Exception) {
        current.value = UpdateState.Failed(failure)
    }

    /** Android asks the user now. It never says so if they leave its screen, so let them start again. */
    fun askingUser() = current.update { if (it is UpdateState.Installing) UpdateState.Available(it.release) else it }

    /** Android's answer. [problem] is null when it was installed or the user said no. */
    fun finished(context: Context, version: String?, canRetry: Boolean, problem: String?) {
        if (!canRetry) prefs(context).edit { putString(DECLINED, version) }
        current.value = problem?.let(UpdateState::Failed) ?: UpdateState.Idle
    }

    /** The newest full release if it is newer than this app. GitHub leaves out drafts and pre-releases. */
    suspend fun newest(): Release? = withContext(Dispatchers.IO) {
        val connection = open("${BuildConfig.GITHUB_API}/repos/${BuildConfig.GITHUB_REPO}/releases/latest")
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            when (val code = connection.responseCode) {
                200 -> parseRelease(connection.inputStream.use { it.readBytes().decodeToString() })
                    .takeIf { it.apk != null && isNewer(it.version, BuildConfig.VERSION_NAME) }
                404 -> null // Nothing released yet.
                else -> throw GitHubBusy(code)
            }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Downloads and checks the file, then hands it to Android, which also checks it has the same signature.
     * [ready] is asked after the download, because installing closes the app. Returns false if it said no.
     */
    suspend fun install(context: Context, release: Release, ready: () -> Boolean): Boolean = oneAtATime.withLock {
        withContext(Dispatchers.IO) { downloadAndInstall(context, release, ready) }
    }

    private suspend fun downloadAndInstall(context: Context, release: Release, ready: () -> Boolean): Boolean {
        val asset = release.apk ?: throw IOException("No app file in the release")
        val file = File(context.cacheDir, "update.apk")
        try {
            download(asset, file)
            val found = context.packageManager.getPackageArchiveInfo(file.path, 0)
            val installed = context.packageManager.getPackageInfo(context.packageName, 0)
            if (found == null || found.packageName != context.packageName ||
                PackageInfoCompat.getLongVersionCode(found) <= PackageInfoCompat.getLongVersionCode(installed)
            ) throw BadRelease("The file is not a newer RevLog")
            currentCoroutineContext().ensureActive() // Someone who left Settings did not wait for it.
            if (!ready()) return false
            Installer.start(context, file, release.version)
            return true
        } finally {
            file.delete()
        }
    }

    private fun open(url: String): HttpURLConnection {
        if (!BuildConfig.DEBUG && !url.startsWith("https://")) throw IOException("Not a secure address")
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "RevLog")
        }
    }

    private suspend fun download(asset: Asset, file: File) {
        val job = currentCoroutineContext()
        val connection = open(asset.url)
        try {
            if (connection.responseCode != 200) throw IOException("Download answered ${connection.responseCode}")
            connection.inputStream.use { input -> file.outputStream().use { copyChecked(input, it, asset, job::ensureActive) } }
        } finally {
            connection.disconnect()
        }
    }

    fun onScreen(): Boolean = ActivityManager.RunningAppProcessInfo()
        .also(ActivityManager::getMyMemoryState).importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val release = Updates.newest()
        when {
            release == null || release.version == Updates.declined(applicationContext) -> Result.success()
            // Installing closes the app, so not while someone is using it. Try again later.
            Updates.onScreen() || !Updates.install(applicationContext, release) { !Updates.onScreen() } -> Result.retry()
            else -> Result.success()
        }
    } catch (_: IOException) {
        Result.retry() // Anything else that goes wrong waits for tomorrow's check.
    }
}
