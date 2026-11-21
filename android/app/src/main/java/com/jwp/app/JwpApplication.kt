package com.jwp.app

import android.app.Application
import com.jwp.app.core.di.AppContainer
import com.jwp.app.feature.reminders.channel.ensureReminderChannel
import com.jwp.app.feature.reminders.schedule.scheduleReminderChecks

class JwpApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ensureReminderChannel(this)
        scheduleReminderChecks(this)
    }
}
