package com.revlog.app.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class BackupException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** A zip holding data.json and the bill photos. */
object BackupFile {
    private const val DATA = "data.json"
    private const val PHOTOS = "bills/"
    fun newPhotoName() = "${UUID.randomUUID()}.jpg"
    private val photoName = Regex("[A-Za-z0-9-]+\\.jpg")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun write(data: Snapshot, photoDir: File, output: OutputStream) {
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(DATA))
            zip.write(json.encodeToString(Snapshot.serializer(), data).toByteArray())
            zip.closeEntry()
            for (name in data.photos.map { it.fileName }.distinct()) {
                val file = File(photoDir, name)
                if (!file.exists()) continue
                zip.putNextEntry(ZipEntry(PHOTOS + name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Photos go to [photoDir]. Names are checked so a crafted file cannot write anywhere else. */
    fun read(input: InputStream, photoDir: File): Snapshot {
        var data: Snapshot? = null
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.removePrefix(PHOTOS)
                if (entry.name == DATA) {
                    data = parse(zip.readBytes().decodeToString())
                } else if (entry.name.startsWith(PHOTOS) && photoName.matches(name)) {
                    File(photoDir, name).outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val result = data ?: throw BackupException("This is not a RevLog backup file.")
        if (result.photos.any { !photoName.matches(it.fileName) }) throw BackupException("This backup file is damaged.")
        return result
    }

    private fun parse(text: String): Snapshot {
        return try {
            // Checked first, because a newer file may hold things this version cannot read.
            val version = json.parseToJsonElement(text).jsonObject["formatVersion"]?.jsonPrimitive?.int ?: Snapshot.FORMAT_VERSION
            if (version > Snapshot.FORMAT_VERSION) {
                throw BackupException("This backup was made by a newer version of RevLog. Update the app first.")
            }
            json.decodeFromString(Snapshot.serializer(), text)
        } catch (e: IllegalArgumentException) {
            throw BackupException("This backup file is damaged.", e)
        } catch (e: java.time.DateTimeException) {
            throw BackupException("This backup file is damaged.", e)
        }
    }
}
