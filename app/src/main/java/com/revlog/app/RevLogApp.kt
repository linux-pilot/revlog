package com.revlog.app

import android.app.Application
import com.revlog.app.data.Repository
import com.revlog.app.data.RevLogDb
import com.revlog.app.reminders.Notifications
import com.revlog.app.reminders.Reminders
import com.revlog.app.update.Updates
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class RevLogApp : Application() {
    val repository by lazy { Repository(this, RevLogDb.open(this)) }

    override fun onCreate() {
        super.onCreate()
        Notifications.setUp(this)
        Reminders.setUp(this)
        Updates.setUp(this)
        // Any change can make something due, wherever it was saved from.
        MainScope().launch { repository.changes.collect { Reminders.checkNow(this@RevLogApp) } }
    }
}
