package com.revlog.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.revlog.app.ui.AppNavigation
import com.revlog.app.ui.MainViewModel
import com.revlog.app.ui.RevLogTheme

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start, when no half-filled form can be holding a photo.
        if (savedInstanceState == null) {
            model.cleanUpPhotos()
            openVehicle(intent)
        }
        setContent { RevLogTheme { AppNavigation(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openVehicle(intent)
    }

    private fun openVehicle(intent: Intent) {
        if (intent.hasExtra(VEHICLE)) model.openVehicle.value = intent.getLongExtra(VEHICLE, 0)
    }

    companion object {
        /** The id of the vehicle to open. */
        const val VEHICLE = "vehicle"
    }
}
