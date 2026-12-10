package com.rate.calculator.ui.months

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rate.calculator.data.AppData
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.LegacyImporter
import com.rate.calculator.data.MonthSummary
import com.rate.calculator.data.WageCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MonthsViewModel(private val repo: DataRepository) : ViewModel() {

    /** null while loading */
    val months: StateFlow<List<MonthSummary>?> = repo.data
        .map { d -> d?.let { WageCalculator.months(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val hasData: Boolean get() = repo.data.value?.days?.isNotEmpty() == true

    /** One-shot message for a snackbar. */
    val message = MutableStateFlow<String?>(null)

    /** A legacy file waiting for the user to confirm its rates. */
    val pendingLegacyJson = MutableStateFlow<String?>(null)

    fun onFilePicked(text: String) {
        runCatching {
            if (LegacyImporter.isLegacy(text)) {
                pendingLegacyJson.value = text
            } else {
                // Already the new format (e.g. an export from this app)
                val data: AppData = repo.fromJson(text)
                viewModelScope.launch {
                    repo.replaceAll(data)
                    message.value = "Imported ${data.days.size} days"
                }
            }
        }.onFailure { message.value = "Couldn't read file: ${it.message}" }
    }

    fun confirmLegacyImport(columns: List<LegacyImporter.ColumnRates>) {
        val text = pendingLegacyJson.value ?: return
        pendingLegacyJson.value = null
        runCatching { LegacyImporter.parseWithRates(text, columns) }
            .onSuccess { result ->
                viewModelScope.launch {
                    repo.replaceAll(result.data)
                    message.value = buildString {
                        append("Imported ${result.importedDays} days")
                        if (result.skipped.isNotEmpty()) append(", skipped ${result.skipped.size}")
                    }
                }
            }
            .onFailure { message.value = "Import failed: ${it.message}" }
    }

    fun cancelLegacyImport() { pendingLegacyJson.value = null }
}
