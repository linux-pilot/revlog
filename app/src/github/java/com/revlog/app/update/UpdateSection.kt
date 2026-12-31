package com.revlog.app.update

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.revlog.app.ui.CheckRow
import com.revlog.app.ui.Note
import com.revlog.app.ui.PrimaryButton
import com.revlog.app.ui.SecondaryButton
import com.revlog.app.ui.SectionTitle
import com.revlog.app.ui.Tile
import kotlinx.coroutines.launch

/** Lasts while Settings is open, also when the phone is turned. */
class UpdateScope : ViewModel() {
    override fun onCleared() = Updates.forgetResult()
}

@Composable
fun UpdateSection() {
    if (!Updates.configured) return
    val context = LocalContext.current.applicationContext
    val scope = viewModel<UpdateScope>().viewModelScope
    val state by Updates.state.collectAsStateWithLifecycle()
    var automatic by remember { mutableStateOf(Updates.automatic(context)) }

    SectionTitle("Updates")
    Tile {
        val text = when (val now = state) {
            UpdateState.Idle -> null
            UpdateState.Checking -> "Checking…"
            UpdateState.UpToDate -> "You have the latest version."
            is UpdateState.Available -> "Version ${now.release.version} is available."
            is UpdateState.Installing -> "Installing ${now.release.version}. RevLog will close when it is done."
            is UpdateState.Failed -> now.message
        }
        if (text != null) Text(text, Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
        CheckRow("Update automatically", automatic, { automatic = it; Updates.setAutomatic(context, it) }, "Once a day, on Wi-Fi only")
        when (val now = state) {
            is UpdateState.Available -> PrimaryButton(
                "Update now", { scope.launch { Updates.installNow(context, now.release) } }, Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            UpdateState.Checking, is UpdateState.Installing -> Unit
            else -> SecondaryButton("Check for updates", { scope.launch { Updates.check() } }, Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        Note("Updates come from RevLog’s releases on GitHub.")
    }
}
