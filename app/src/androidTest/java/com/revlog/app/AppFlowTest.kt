package com.revlog.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.revlog.app.data.Action
import com.revlog.app.data.MaintenanceItem
import com.revlog.app.data.OdometerReading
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
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Fuel economy") // One form had opened, not two.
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
