package com.rate.calculator.ui.month

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rate.calculator.data.AppData
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.MonthSummary
import com.rate.calculator.data.WageCalculator
import com.rate.calculator.data.WorkType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

/** One table column: a work type and the rate(s) it was paid at this month. */
data class TypeColumn(
    val type: WorkType,
    val ratesUsed: List<Double>,
    val totalPieces: Int,
    val totalPaise: Long,
)

data class MonthDetailState(
    val summary: MonthSummary,
    val columns: List<TypeColumn>,
    /** null = no entry saved for that day */
    val todayPaise: Long?,
    val yesterdayPaise: Long?,
    val today: LocalDate,
)

class MonthDetailViewModel(
    repo: DataRepository,
    val month: YearMonth,
    private val clock: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    val state: StateFlow<MonthDetailState?> = repo.data
        .map { d -> d?.let { build(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun build(data: AppData): MonthDetailState {
        val summary = WageCalculator.month(data, month)
        val typesById = data.workTypes.associateBy { it.id }
        val allItems = summary.days.filterNot { it.record.holiday }.flatMap { it.record.items }

        val columns = summary.usedTypeIds
            // A type deleted from the list still shows, so old months stay readable
            .map { id -> typesById[id] ?: WorkType(id, "Work #$id", 0.0, archived = true, sortOrder = Int.MAX_VALUE) }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { type ->
                val items = allItems.filter { it.type == type.id }
                TypeColumn(
                    type = type,
                    ratesUsed = items.map { it.rate }.distinct().sorted(),
                    totalPieces = items.sumOf { it.pieces },
                    totalPaise = items.sumOf { WageCalculator.itemPaise(it) },
                )
            }

        val today = clock()
        fun totalOn(date: LocalDate): Long? =
            data.days[date.toString()]?.let { WageCalculator.dayPaise(it) }

        return MonthDetailState(
            summary = summary,
            columns = columns,
            todayPaise = totalOn(today),
            yesterdayPaise = totalOn(today.minusDays(1)),
            today = today,
        )
    }
}
