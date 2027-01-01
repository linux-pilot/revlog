package com.revlog.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.revlog.app.data.Action
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.OdometerReading
import com.revlog.app.data.PlannedService
import com.revlog.app.data.ServiceRecord
import com.revlog.app.data.Vehicle
import com.revlog.app.data.VehicleType
import com.revlog.app.text.date
import com.revlog.app.ui.MainViewModel
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Walks through the app the way a person would. */
class AppFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val permission: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RevLogApp
    private val dao = app.repository.dao
    private val today: LocalDate = LocalDate.now()
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun clear() = runBlocking { dao.clearVehicles() }
    @After fun close() = scenario.close()

    private fun open() { scenario = ActivityScenario.launch(MainActivity::class.java) }
    private fun data() = runBlocking { app.repository.snapshot.first() }

    private fun waitFor(text: String) =
        compose.waitUntil(5000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) { waitFor(text); compose.onNodeWithText(text).performClick() }
    /** New steps ignore taps for a moment, as part of a double tap. A person needs longer than that to find the button. */
    private fun next(text: String) { waitFor(text); Thread.sleep(350); tap(text) }
    private fun scrollTap(text: String) { waitFor(text); compose.onNodeWithText(text).performScrollTo().performClick() }
    private fun type(label: String, value: String) =
        compose.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextInput(value)

    @Test fun savingABackupSaysSo() {
        open()
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Save backup file")
        val file = File(app.cacheDir, "backup-test.zip")
        try {
            scenario.onActivity { ViewModelProvider(it)[MainViewModel::class.java].backUpTo(Uri.fromFile(file)) }
            waitFor("Backup saved.")
            Thread.sleep(1500) // Long enough to read, not only a flash.
            compose.onNodeWithText("Backup saved.").assertIsDisplayed()
        } finally {
            file.delete()
        }
    }

    @Test fun addNewScooterThenLogItsFirstService() {
        open()
        tap("Add your first vehicle")
        tap("Scooter")
        next("Next: service schedule")
        compose.onNodeWithText("Enter a name.").assertExists()
        type("Name", "My NTORQ")
        type("Odometer now", "520")
        next("Next: service schedule")
        tap("Add service")
        type("From", "500")
        type("To", "750")
        type("Time limit", "2")
        tap("Save")
        waitFor("500–750 km or 2 months from purchase")
        // The second tap of a double tap must not press the button that replaces this one.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Next: parts and fluids").performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("Save vehicle").performClick()
        compose.mainClock.autoAdvance = true
        waitFor("Save vehicle")
        assertEquals(0, data().vehicles.size)
        // Nor may a double tap on Back leave the form and lose it all.
        Thread.sleep(350)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Back").performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.onAllNodesWithContentDescription("Back").onLast().performClick()
        compose.mainClock.autoAdvance = true
        next("Next: parts and fluids") // Went back one step, not two.
        scrollTap("Engine oil, replace")
        type("Every", "6000")
        scenario.recreate() // Turning the phone must not close the form or lose the vehicle.
        tap("Save")
        waitFor("Every 6,000 km")
        tap("Save vehicle")

        waitFor("1st free service")
        compose.onNode(hasText("Due now", substring = true)).assertIsDisplayed()
        tap("Details")
        tap("Mark as done")
        type("Odometer", "530")
        scrollTap("Engine oil, replace")
        type("Cost (optional)", "250.50")
        // Both taps land before the screen has gone.
        compose.onNodeWithText("Save service").performTouchInput { doubleClick() }

        compose.waitUntil(5000) { data().records.isNotEmpty() }
        val saved = data()
        val record = saved.records.single()
        assertEquals(530, record.km)
        assertEquals(25050L, record.costPaise)
        assertEquals(saved.plannedServices.single().id, record.plannedServiceId)
        val oil = saved.items.single { it.part == "Engine oil" && it.action == Action.REPLACE }
        assertEquals(listOf(oil.id), saved.recordItems.map { it.itemId })
        waitFor("6,000 km left") // Went back one screen, not two.
        tap("History")
        waitFor("Total")
        // Service cost, total, and the service itself.
        assertEquals(3, compose.onAllNodesWithText("₹250.50").fetchSemanticsNodes().size)
    }

    @Test fun usedBikeShowsUnknownAndRejectsLowerReading() {
        runBlocking {
            dao.addVehicle(
                Vehicle(name = "Old Pulsar", type = VehicleType.BIKE, purchaseDate = today.minusYears(4)),
                OdometerReading(vehicleId = 0, date = today.minusDays(3), km = 40000), emptyList(),
                listOf(MaintenanceItem(vehicleId = 0, part = "Coolant", action = Action.REPLACE, everyKm = 30000)),
            )
        }
        open()
        waitFor("1 item needs its last-done details")
        tap("Details")
        waitFor("Add when it was last done")
        tap("Fuel")
        compose.onNodeWithText("Add fill-up").performTouchInput { doubleClick() }
        waitFor("Save fill-up")
        type("Odometer", "39000")
        type("Fuel", "10.5")
        tap("Save fill-up")
        compose.onNode(hasText("The odometer was 40,000 km", substring = true)).assertExists()
        assertEquals(0, data().fuel.size)
        // Leaving asks first, because something was typed.
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Keep editing")
        compose.onNodeWithText("39000").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        tap("Discard")
        waitFor("Fuel economy") // One form had opened, not two.
    }

    private fun addHunter(items: List<MaintenanceItem> = emptyList(), planned: List<PlannedService> = emptyList()) = runBlocking {
        dao.addVehicle(
            Vehicle(name = "Hunter", type = VehicleType.BIKE, purchaseDate = today.minusDays(3)),
            OdometerReading(vehicleId = 0, date = today.minusDays(3), km = 1000), planned, items,
        )
    }

    @Test fun aMistypedReadingIsReplaced() {
        addHunter()
        open()
        tap("Details")
        tap("Update km")
        type("Odometer", "11500")
        tap("Save")
        waitFor("11,500 km")
        tap("Update km")
        type("Odometer", "1150")
        tap("Save")
        tap("Replace it")
        waitFor("1,150 km")
        assertEquals(listOf(1150, 1000), data().readings.map { it.km })
        // Here the new reading is the odd one out, so nothing old may be offered for removal.
        tap("Update km")
        type("Odometer", "115")
        tap("Save")
        waitFor("The odometer was 1,150 km on ${date(today)}. Check the km or the date. You can correct old entries under History and Fuel.")
        assertEquals(2, data().readings.size)
    }

    @Test fun impossibleScheduleValuesAreRefused() {
        addHunter(
            listOf(MaintenanceItem(vehicleId = 0, part = "Drive chain", action = Action.LUBRICATE, everyKm = 500)),
            listOf(PlannedService(vehicleId = 0, number = 1, isFree = true, kmTo = 5000)),
        )
        open()
        tap("Details")
        tap("Drive chain, lubricate")
        type("Last done at", "99999")
        tap("Save")
        val error = "The odometer is at 1,000 km, so this cannot have been done at 99,999 km."
        waitFor(error)
        compose.onNode(hasSetTextAction() and hasText("Last done at")).performTextReplacement("900")
        compose.onNodeWithText(error).assertDoesNotExist() // Gone once the value changes.
        tap("Save")
        waitFor("400 km left")
        scrollListTo("Show service plan")
        scrollListTo("Add a service to the plan")
        compose.onNode(hasSetTextAction() and hasText("Service number")).performTextReplacement("1")
        type("To", "9000")
        tap("Save")
        waitFor("Service number 1 is already in the plan. Free and paid services share one count.")
        assertEquals(1, data().plannedServices.size)
        // The sheet asks before it closes, too.
        compose.onNodeWithContentDescription("Close").performClick()
        tap("Discard")
        compose.waitUntil(5000) { compose.onAllNodesWithText("Add service").fetchSemanticsNodes().isEmpty() }
    }

    private fun scrollListTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).performClick()
    }

    @Test fun aServiceWithNothingTickedSaysWhatStaysDue() {
        addHunter(listOf(MaintenanceItem(vehicleId = 0, part = "Drive chain", action = Action.LUBRICATE, everyKm = 500, startKm = 0)))
        open()
        tap("Details")
        tap("Log service")
        waitFor("Overdue · 500 km over")
        type("Odometer", "1000")
        tap("Save service")
        tap("Go back")
        assertEquals(0, data().records.size)
        // Not a touch: the keyboard is sliding back in and moves the button.
        compose.onNodeWithText("Save service").performSemanticsAction(SemanticsActions.OnClick)
        tap("Save anyway")
        compose.waitUntil(5000) { data().records.size == 1 }
    }

    @Test fun aBillPhotoCanBeZoomed() {
        val id = addHunter()
        val file = app.repository.photoFile("zoom-test.jpg")
        file.outputStream().use { Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
        open()
        // Added after opening, because a fresh start deletes photos that no service uses.
        runBlocking { dao.saveRecord(ServiceRecord(vehicleId = id, date = today, km = 1000), emptySet(), listOf(file.name)) }
        tap("Details")
        tap("History")
        waitFor("Money spent")
        compose.onNode(hasText("1 bill photo", substring = true)).performClick()
        compose.onNodeWithContentDescription("Bill photo").performScrollTo().performClick()
        val photo = compose.onNodeWithContentDescription("Bill photo, large")
        fun width() = photo.fetchSemanticsNode().layoutInfo.coordinates.let { it.findRootCoordinates().localBoundingBoxOf(it, clipBounds = false).width }
        val before = width()
        photo.performTouchInput { pinch(center - Offset(50f, 0f), center - Offset(200f, 0f), center + Offset(50f, 0f), center + Offset(200f, 0f)) }
        assertTrue("$before to ${width()}", width() > before * 2)
        photo.performTouchInput { doubleClick() } // Back to the whole bill.
        compose.waitUntil(3000) { width() == before }
        photo.performTouchInput { doubleClick() }
        compose.waitUntil(3000) { width() > before * 2 }
        compose.onNodeWithContentDescription("Close photo").performClick()
        waitFor("Edit service")
    }

    @Test fun aUsedVehicleNeedsItsPurchaseDate() {
        open()
        tap("Add your first vehicle")
        tap("Already in use")
        tap("Bike") // Already chosen, so this must not count as choosing a date.
        type("Name", "Old Activa")
        type("Odometer now", "18000")
        next("Next: service schedule")
        waitFor("Choose the date, or your best guess.")
        compose.onNodeWithText("Purchase date").performScrollTo().performClick()
        tap("OK")
        next("Next: service schedule")
        waitFor("Next: parts and fluids")
    }

    @Test fun aReminderOpensItsVehicle() {
        val id = addHunter()
        runBlocking { dao.save(Vehicle(name = "Activa", type = VehicleType.SCOOTER, purchaseDate = today)) }
        val intent = Intent(app, MainActivity::class.java).putExtra(MainActivity.VEHICLE, id)
        scenario = ActivityScenario.launch(intent)
        waitFor("Read on ${date(today.minusDays(3))}")
        compose.onNodeWithText("Hunter").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("My vehicles")
    }

    @Test fun documentAndOdometerAreSavedAndReminderIsPosted() {
        val notifications = app.getSystemService(NotificationManager::class.java)
        notifications.cancelAll()
        app.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().clear().commit()
        val id = runBlocking {
            dao.addVehicle(
                Vehicle(name = "Hunter", type = VehicleType.BIKE, purchaseDate = today.minusMonths(1)), null,
                emptyList(),
                listOf(MaintenanceItem(vehicleId = 0, part = "Drive chain", action = Action.LUBRICATE, everyKm = 500, startKm = 0, startDate = today)),
            )
        }
        open()
        tap("Details")
        tap("Update km")
        type("Odometer", "501")
        tap("Save")
        waitFor("Overdue · 1 km over")
        tap("Papers")
        tap("Add document")
        tap("PUC")
        tap("Save")
        compose.onNodeWithText("Choose the expiry date.").assertExists()
        tap("Expires on")
        tap("OK")
        tap("Save")
        waitFor("Due now · today")
        waitFor("Expires ${date(today)}")
        // Saving anything starts the check in the background.
        compose.waitUntil(8000) { notifications.activeNotifications.any { it.id == id.toInt() } }
        val shown = notifications.activeNotifications.single { it.id == id.toInt() }.notification.extras
        assertEquals("Hunter", shown.getString(Notification.EXTRA_TITLE))
        assertEquals("Drive chain, lubricate: overdue, 1 km over", shown.getCharSequence(Notification.EXTRA_TEXT).toString())

        // Doing the work takes it off the notification, and removing the document clears the rest.
        fun text() = notifications.activeNotifications.find { it.id == id.toInt() }?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val now = data()
        runBlocking { dao.saveRecord(ServiceRecord(vehicleId = id, date = today, km = 501), setOf(now.items.single().id), emptyList()) }
        compose.waitUntil(8000) { text() == "PUC: due now, today" }
        runBlocking { dao.delete(now.documents.single()) }
        compose.waitUntil(8000) { notifications.activeNotifications.none { it.id == id.toInt() } }
    }
}
