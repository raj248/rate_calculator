package com.rate.calculator.ui.months

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.MonthSummary
import com.rate.calculator.data.WageCalculator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class MonthsViewModel(repo: DataRepository) : ViewModel() {

    /** null while loading */
    val months: StateFlow<List<MonthSummary>?> = repo.data
        .map { d -> d?.let { WageCalculator.months(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
