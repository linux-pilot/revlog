package com.revlog.app.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.revlog.app.domain.forVehicle
import com.revlog.app.reminders.Notifications
import com.revlog.app.reminders.Reminders
import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable private object Garage
@Serializable private object AddVehicle
@Serializable private object SettingsRoute
@Serializable private data class VehicleRoute(val id: Long)
@Serializable private data class EditVehicle(val id: Long)
@Serializable private data class Service(val vehicleId: Long, val recordId: Long, val plannedId: Long)
@Serializable private data class Fuel(val vehicleId: Long, val entryId: Long)

@Composable
fun AppNavigation(model: MainViewModel) {
    val loaded by model.snapshot.collectAsStateWithLifecycle()
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) { today = LocalDate.now(); onPauseOrDispose {} }
    Surface(Modifier.fillMaxSize()) {
        val data = loaded ?: return@Surface Box(Modifier.fillMaxSize())
        val nav = rememberNavController()
        // Taps are ignored while a screen is already changing, so a double tap cannot open or close two.
        val ready = { nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED }
        val back: () -> Unit = { if (ready()) nav.popBackStack() }
        val go: (Any) -> Unit = { if (ready()) nav.navigate(it) }
        AskForNotifications(ask = data.vehicles.isNotEmpty())
        NavHost(nav, startDestination = Garage) {
            composable<Garage> {
                GarageScreen(data, today, model, { go(AddVehicle) }, { go(VehicleRoute(it)) }, { go(SettingsRoute) })
            }
            composable<AddVehicle> { AddVehicleScreen(model, back) }
            composable<SettingsRoute> { SettingsScreen(model, back) }
            composable<VehicleRoute> { entry ->
                val id = entry.toRoute<VehicleRoute>().id
                data.forVehicle(id)?.let { vehicle ->
                    VehicleScreen(
                        vehicle, today, model,
                        onBack = back,
                        onEdit = { go(EditVehicle(id)) },
                        onService = { record, planned -> go(Service(id, record, planned)) },
                        onFuel = { go(Fuel(id, it)) },
                    )
                }
            }
            composable<EditVehicle> { entry ->
                data.forVehicle(entry.toRoute<EditVehicle>().id)?.let {
                    EditVehicleForm(it, model, back, { nav.popBackStack(Garage, false) })
                }
            }
            composable<Service> { entry ->
                val route = entry.toRoute<Service>()
                data.forVehicle(route.vehicleId)?.let { ServiceForm(it, route.recordId, route.plannedId, model, back) }
            }
            composable<Fuel> { entry ->
                val route = entry.toRoute<Fuel>()
                data.forVehicle(route.vehicleId)?.let { FuelForm(it, route.entryId, model, back) }
            }
        }
        // Opened on top, so a half-filled form is still there on the way back.
        LaunchedEffect(Unit) {
            model.openVehicle.collect { id ->
                if (id == null) return@collect
                model.openVehicle.value = null
                val here = nav.currentBackStackEntry?.takeIf { it.destination.hasRoute<VehicleRoute>() }?.toRoute<VehicleRoute>()?.id
                // The vehicle may have been deleted since the reminder.
                if (here != id && model.snapshot.value?.vehicles?.any { it.id == id } == true) nav.navigate(VehicleRoute(id))
            }
        }
        Messages(model)
    }
}

@Composable
private fun Messages(model: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    // Not keyed on the message: clearing it would then restart this and hide the text at once.
    LaunchedEffect(Unit) {
        model.message.collect { if (it != null) { model.message.value = null; snackbar.showSnackbar(it, duration = SnackbarDuration.Long) } }
    }
    // Above the main button, which sits at the bottom of most screens.
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 80.dp), Alignment.BottomCenter) { SnackbarHost(snackbar) }
}

@Composable
fun AskForNotifications(ask: Boolean) {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) Reminders.checkNow(context) }
    var asked by rememberSaveable { mutableStateOf(false) } // Turning the phone must not ask again.
    LaunchedEffect(ask) {
        if (ask && !asked && !Notifications.allowed(context)) {
            asked = true
            launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
