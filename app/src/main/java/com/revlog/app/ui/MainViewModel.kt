package com.revlog.app.ui

import android.app.Application
import android.database.SQLException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.revlog.app.RevLogApp
import com.revlog.app.data.BackupException
import com.revlog.app.data.RevLogDao
import com.revlog.app.data.Snapshot
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repository = (app as RevLogApp).repository

    /** Null until the first load finishes. */
    val snapshot: StateFlow<Snapshot?> =
        repository.snapshot.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Shown at the bottom of whichever screen is open. */
    val message = MutableStateFlow<String?>(null)

    /** The vehicle whose reminder was tapped, until its screen opens. */
    val openVehicle = MutableStateFlow<Long?>(null)

    fun edit(block: suspend RevLogDao.() -> Unit) {
        viewModelScope.launch {
            try {
                repository.dao.block()
            } catch (_: SQLException) {
                message.value = "That could not be saved. Check that your phone has free space."
            }
        }
    }

    fun cleanUpPhotos() { viewModelScope.launch { repository.deleteUnusedPhotos() } }

    /** The file names of the photos that could be copied. */
    suspend fun importPhotos(uris: List<Uri>): List<String> = uris.mapNotNull {
        try {
            repository.importPhoto(it)
        } catch (_: IOException) {
            message.value = "A photo could not be added."
            null
        }
    }

    fun backUpTo(uri: Uri) = files("Backup saved.", "The backup could not be saved.") {
        val resolver = getApplication<Application>().contentResolver
        try {
            // "wt" clears an existing file first, so a shorter backup leaves no old bytes at the end.
            repository.writeBackup(resolver.openOutputStream(uri, "wt") ?: throw IOException("No output stream"))
        } catch (e: Exception) {
            // Half a backup looks like a good one, so do not leave it behind.
            try {
                DocumentsContract.deleteDocument(resolver, uri)
            } catch (_: Exception) {
                // Not every file app allows deleting. The message below still says it failed.
            }
            throw e
        }
    }

    fun restoreFrom(uri: Uri) = files("Backup restored.", "The backup could not be restored. Your data was not changed.") {
        val input = getApplication<Application>().contentResolver.openInputStream(uri)
            ?: throw IOException("No input stream")
        input.use { repository.restoreBackup(it) }
    }

    private fun files(success: String, failure: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            message.value = try {
                block()
                success
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                e.message
            } catch (_: Exception) {
                failure // File providers and the database throw many types; none should crash the app.
            }
        }
    }
}
