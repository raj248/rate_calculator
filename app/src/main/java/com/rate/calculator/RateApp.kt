package com.rate.calculator

import android.app.Application
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.GistClient
import com.rate.calculator.data.SettingsStore
import com.rate.calculator.data.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Holds app-wide singletons. Kept deliberately simple (no DI framework). */
class RateApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())

    val settings: SettingsStore by lazy { SettingsStore(this) }

    val repository: DataRepository by lazy {
        DataRepository(File(filesDir, "data.json"), appScope)
    }

    val sync: SyncManager by lazy { SyncManager(repository, settings, GistClient(), appScope) }

    override fun onCreate() {
        super.onCreate()
        sync.start() // uploads after every change, and checks the gist when the app opens
    }
}
