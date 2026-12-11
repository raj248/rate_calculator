package com.rate.calculator.ui.months

import com.rate.calculator.data.MonthSummary
import kotlin.math.roundToInt

/** One month in the list. */
data class MonthRowUi(
    val summary: MonthSummary,
    /** This month's total relative to the best month (0..1), for the bar. */
    val fraction: Float,
    /**
     * Change in average pay per working day compared with the previous calendar month, in percent.
     * Averages (not totals) so a half-finished month isn't compared with a full one.
     * null when there is no previous month with working days.
     */
    val avgChangePercent: Int?,
)

data class YearGroup(
    val year: Int,
    val totalPaise: Long,
    val workingDays: Int,
    val rows: List<MonthRowUi>,
)

data class MonthsUi(
    /** The newest month, shown as the big summary card. */
    val hero: MonthRowUi?,
    /** Newest year first. */
    val groups: List<YearGroup>,
)

/** [months] must be newest first, as [com.rate.calculator.data.WageCalculator.months] returns them. */
fun buildMonthsUi(months: List<MonthSummary>): MonthsUi {
    if (months.isEmpty()) return MonthsUi(null, emptyList())

    val byMonth = months.associateBy { it.month }
    val best = months.maxOf { it.totalPaise }.coerceAtLeast(1L)

    val rows = months.map { m ->
        val prev = byMonth[m.month.minusMonths(1)]
        val change = if (prev != null && prev.avgPaise > 0 && m.workingDays > 0) {
            ((m.avgPaise - prev.avgPaise) * 100.0 / prev.avgPaise).roundToInt()
        } else null
        MonthRowUi(m, (m.totalPaise.toFloat() / best).coerceIn(0f, 1f), change)
    }

    val groups = rows
        .groupBy { it.summary.month.year }
        .map { (year, yearRows) ->
            YearGroup(
                year = year,
                totalPaise = yearRows.sumOf { it.summary.totalPaise },
                workingDays = yearRows.sumOf { it.summary.workingDays },
                rows = yearRows,
            )
        }
        .sortedByDescending { it.year }

    return MonthsUi(hero = rows.first(), groups = groups)
}
