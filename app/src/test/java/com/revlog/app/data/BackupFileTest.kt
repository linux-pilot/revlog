package com.revlog.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupFileTest {
    @get:Rule val temp = TemporaryFolder()
    private val day: LocalDate = LocalDate.of(2026, 5, 1)

    private val data = Snapshot(
        vehicles = listOf(Vehicle(1, "Pulsar", VehicleType.BIKE, purchaseDate = day)),
        plannedServices = listOf(PlannedService(1, 1, 1, true, 500, 750)),
        items = listOf(MaintenanceItem(4, 1, "Engine oil", Action.REPLACE, 10000, startKm = 0, startDate = day)),
        records = listOf(ServiceRecord(2, 1, day, 600, 1, "Bajaj", 45050, "ok")),
        recordItems = listOf(RecordItem(2, 4)),
        photos = listOf(BillPhoto(3, 2, "abc-1.jpg")),
        fuel = listOf(FuelEntry(5, 1, day, 300, 5250, 55000)),
        readings = listOf(OdometerReading(6, 1, day, 10)),
        documents = listOf(VehicleDocument(7, 1, DocumentKind.PUC, expiryDate = day.plusYears(1))),
    )

    private fun zip(vararg entries: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            entries.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
        }
    }.toByteArray().inputStream()

    @Test fun `round trip keeps data and photos`() {
        val from = temp.newFolder("from")
        val to = temp.newFolder("to")
        File(from, "abc-1.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val out = ByteArrayOutputStream()
        BackupFile.write(data, from, out)
        assertEquals(data, BackupFile.read(out.toByteArray().inputStream(), to))
        assertArrayEquals(byteArrayOf(1, 2, 3), File(to, "abc-1.jpg").readBytes())
    }

    @Test fun `rejects files that are not usable backups`() {
        val dir = temp.newFolder()
        for (bad in listOf(
            "hello".byteInputStream(),
            zip("other.txt" to "x"),
            zip("data.json" to "{broken"),
            zip("data.json" to """{"formatVersion":99}"""),
            zip("data.json" to """{"vehicles":[{"name":"A","type":"BIKE","purchaseDate":"not a date"}]}"""),
        )) assertThrows(BackupException::class.java) { BackupFile.read(bad, dir) }
    }

    @Test fun `a newer backup asks for an app update even if it holds unknown things`() {
        val newer = zip("data.json" to """{"formatVersion":2,"vehicles":[{"name":"A","type":"CAR","purchaseDate":"2026-01-01"}]}""")
        val error = assertThrows(BackupException::class.java) { BackupFile.read(newer, temp.newFolder()) }
        assertTrue(error.message!!.contains("newer version"))
    }

    @Test fun `ignores photo names that point outside the folder`() {
        val dir = temp.newFolder("outer", "inner")
        BackupFile.read(zip("bills/../evil.jpg" to "x", "data.json" to "{}"), dir)
        assertTrue(dir.list()!!.isEmpty())
        assertEquals(listOf("inner"), dir.parentFile!!.list()!!.toList())
    }
}
