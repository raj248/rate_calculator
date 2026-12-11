package com.rate.calculator.ui.months

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.SyncManager
import com.rate.calculator.data.SyncStatus
import com.rate.calculator.data.WageCalculator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class MonthsViewModel(repo: DataRepository, private val sync: SyncManager) : ViewModel() {

    /** null while loading */
    val ui: StateFlow<MonthsUi?> = repo.data
        .map { d -> d?.let { buildMonthsUi(WageCalculator.months(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val syncStatus: StateFlow<SyncStatus> = sync.status

    fun retrySync() = sync.syncInBackground()
}
