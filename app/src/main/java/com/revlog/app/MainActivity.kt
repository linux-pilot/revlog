package com.revlog.app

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
        if (savedInstanceState == null) model.cleanUpPhotos()
        setContent { RevLogTheme { AppNavigation(model) } }
    }
}
