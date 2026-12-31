package com.revlog.app.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class Repository(private val context: Context, db: RevLogDb) {
    val dao: RevLogDao = db.dao()
    // res/xml/data_extraction_rules.xml names this folder too.
    private val photoDir = File(context.filesDir, "bills").apply { mkdirs() }

    val snapshot: Flow<Snapshot> = db.changes(now = true).map { dao.readAll() }
    val changes: Flow<*> = db.changes(now = false)

    fun photoFile(name: String) = File(photoDir, name)

    /** Copies a picked photo into the app, scaled down so backups stay small but bills stay readable. */
    suspend fun importPhoto(uri: Uri): String = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context).data(uri).size(MAX_PHOTO_PX)
            .precision(Precision.INEXACT) // Shrinks large photos but never enlarges small ones.
            .allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build()
        val loaded = SingletonImageLoader.get(context).execute(request)
        if (loaded !is SuccessResult) throw IOException("Cannot read photo")
        val file = photoFile(BackupFile.newPhotoName())
        val saved = file.outputStream().use { loaded.image.toBitmap().compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (!saved) {
            file.delete()
            throw IOException("Cannot save photo")
        }
        file.name
    }

    /** Photos left behind by deleted records or cancelled forms. Call only when no form is open. */
    suspend fun deleteUnusedPhotos() = withContext(Dispatchers.IO) {
        val used = dao.readAll().photos.map { it.fileName }.toSet()
        photoDir.listFiles()?.filter { it.name !in used }?.forEach { it.delete() }
    }

    suspend fun writeBackup(output: OutputStream) = withContext(Dispatchers.IO) {
        BackupFile.write(dao.readAll(), photoDir, output)
    }

    /** Replaces everything in the app. Nothing changes if the file is damaged. */
    suspend fun restoreBackup(input: InputStream) = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            val data = BackupFile.read(input, staging)
            // Photo names are random, so these never overwrite a bill that is already here.
            staging.listFiles()?.forEach { it.copyTo(photoFile(it.name), overwrite = true) }
            dao.replaceAll(data)
        } finally {
            staging.deleteRecursively()
        }
        deleteUnusedPhotos()
    }

    private companion object { const val MAX_PHOTO_PX = 2000 }
}
