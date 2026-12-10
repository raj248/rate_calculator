package com.rate.calculator

import android.app.Application
import com.rate.calculator.data.DataRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Holds app-wide singletons. Kept deliberately simple (no DI framework). */
class RateApp : Application() {
    val appScope = CoroutineScope(SupervisorJob())

    val repository: DataRepository by lazy {
        DataRepository(File(filesDir, "data.json"), appScope)
    }
}
