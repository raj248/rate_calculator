package com.rate.calculator

import android.app.Application
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.SettingsStore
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
}
