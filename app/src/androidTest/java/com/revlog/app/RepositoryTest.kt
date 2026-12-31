package com.revlog.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.revlog.app.data.Action
import com.revlog.app.data.BackupException
import com.revlog.app.data.BackupFile
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.RecordItem
import com.revlog.app.data.ServiceRecord
import com.revlog.app.data.Snapshot
import com.revlog.app.data.Vehicle
import com.revlog.app.data.VehicleType
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Uses the real database, so its rules are checked too. */
class RepositoryTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RevLogApp
    private val repository = app.repository
    private val dao = repository.dao
    private val day: LocalDate = LocalDate.of(2026, 4, 1)

    @Before fun clear() = runBlocking { dao.clearVehicles() }

    private suspend fun fill(): String {
        val id = dao.addVehicle(
            Vehicle(name = "Pulsar", type = VehicleType.BIKE, purchaseDate = day), null, emptyList(),
            listOf(MaintenanceItem(vehicleId = 0, part = "Engine oil", action = Action.REPLACE, everyKm = 10000)),
        )
        val source = File(app.cacheDir, "bill.png")
        source.outputStream().use { Bitmap.createBitmap(3000, 1000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val photo = repository.importPhoto(Uri.fromFile(source))
        val item = repository.snapshot.first().items.single().id
        dao.saveRecord(ServiceRecord(vehicleId = id, date = day, km = 600), setOf(item), listOf(photo))
        return photo
    }

    @Test fun readingWhileSavingNeverSeesHalfASave() = runBlocking {
        val id = dao.addVehicle(
            Vehicle(name = "Pulsar", type = VehicleType.BIKE, purchaseDate = day), null, emptyList(),
            listOf(MaintenanceItem(vehicleId = 0, part = "Engine oil", action = Action.REPLACE, everyKm = 10000)),
        )
        val item = repository.snapshot.first().items.single().id
        val saving = launch(Dispatchers.IO) {
            repeat(300) { dao.saveRecord(ServiceRecord(vehicleId = id, date = day, km = it), setOf(item), emptyList()) }
        }
        while (saving.isActive) {
            val seen = repository.snapshot.first()
            assertEquals(seen.records.map { it.id }.toSet(), seen.recordItems.map { it.recordId }.toSet())
        }
        assertEquals(300, repository.snapshot.first().records.size)
    }

    @Test fun backupRestoresDataAndPhotos() = runBlocking {
        val photo = fill()
        val stored = BitmapFactory.decodeFile(repository.photoFile(photo).path)
        assertEquals(2000 to 667, stored.width to stored.height)
        val before = repository.snapshot.first()
        val backup = ByteArrayOutputStream().also { repository.writeBackup(it) }.toByteArray()

        dao.clearVehicles()
        repository.deleteUnusedPhotos()
        assertFalse(repository.photoFile(photo).exists())
        assertEquals(Snapshot(), repository.snapshot.first())

        repository.restoreBackup(backup.inputStream())
        assertEquals(before, repository.snapshot.first())
        assertTrue(repository.photoFile(photo).length() > 0)
    }

    @Test fun aPhotoIsTurnedTheRightWayUp() = runBlocking {
        val source = File(app.cacheDir, "sideways.jpg")
        source.outputStream().use { Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(source.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
        val stored = BitmapFactory.decodeFile(repository.photoFile(repository.importPhoto(Uri.fromFile(source))).path)
        assertEquals(100 to 300, stored.width to stored.height)
    }

    @Test fun badBackupsChangeNothing() = runBlocking {
        fill()
        val before = repository.snapshot.first()
        val brokenLinks = ByteArrayOutputStream().also {
            BackupFile.write(Snapshot(recordItems = listOf(RecordItem(99, 99))), app.cacheDir, it)
        }.toByteArray()
        for (bad in listOf("not a zip".toByteArray(), brokenLinks)) {
            try {
                repository.restoreBackup(bad.inputStream())
                fail("Should have been refused")
            } catch (_: BackupException) {
            } catch (_: android.database.SQLException) {
            }
            assertEquals(before, repository.snapshot.first())
        }
    }

    @Test fun editingAServiceKeepsItsIdAndReplacesItsItems() = runBlocking {
        fill()
        val record = repository.snapshot.first().records.single()
        dao.saveRecord(record.copy(km = 650), emptySet(), emptyList())
        val after = repository.snapshot.first()
        assertEquals(record.copy(km = 650), after.records.single())
        assertTrue(after.recordItems.isEmpty() && after.photos.isEmpty())
    }
}
