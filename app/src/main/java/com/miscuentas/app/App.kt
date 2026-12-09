package com.miscuentas.app

import android.app.Application
import com.miscuentas.app.data.AppDatabase
import com.miscuentas.app.data.BillsRepository
import com.miscuentas.app.data.SettingsRepository
import com.miscuentas.app.notify.Notifications

class App : Application() {
    val database by lazy { AppDatabase.build(this) }
    val repository by lazy { BillsRepository(this, database) }
    val settings by lazy { SettingsRepository(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannel(this)
    }
}

val android.content.Context.app: App get() = applicationContext as App
