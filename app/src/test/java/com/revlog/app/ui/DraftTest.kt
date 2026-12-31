package com.revlog.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import com.revlog.app.data.Action
import com.revlog.app.data.MaintenanceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftTest {
    private val saver = draftSaver<MaintenanceItem>()
    private val item = MaintenanceItem(vehicleId = 1, part = "Engine oil", action = Action.REPLACE)

    @Test fun `an open form is kept`() {
        val saved = with(saver) { SaverScope { true }.save(mutableStateOf(item)) }
        assertEquals(item, saver.restore(saved!!)?.value)
    }

    /** No state at all makes the form start afresh. A state holding null would crash it. */
    @Test fun `a form saved by another version is dropped`() {
        assertNull(saver.restore("""{"vehicleId":1,"part":"Engine oil","action":"REPLACE","added":"later"}"""))
        assertNull(saver.restore("""{"part":"Engine oil"}"""))
    }
}
