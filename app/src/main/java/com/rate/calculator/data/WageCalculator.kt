package com.rate.calculator.data

import java.time.LocalDate
import java.time.YearMonth

data class DayEntry(val date: LocalDate, val record: DayRecord) {
    val totalPaise: Long get() = WageCalculator.dayPaise(record)
}

data class MonthSummary(
    val month: YearMonth,
    val days: List<DayEntry>,
) {
    val totalPaise: Long = days.sumOf { it.totalPaise }
    val holidays: Int = days.count { it.record.holiday }
    val workingDays: Int = days.size - holidays
    val avgPaise: Long = if (workingDays == 0) 0 else totalPaise / workingDays

    /** Work type ids that appear in this month, for building table columns. */
    val usedTypeIds: Set<Int> = days.flatMap { d -> d.record.items.map { it.type } }.toSet()
}

/** Pure functions, no Android dependencies, so they run in plain JVM unit tests. */
object WageCalculator {

    fun itemPaise(item: WorkItem): Long = item.pieces * Money.toPaise(item.rate)

    fun dayPaise(day: DayRecord): Long =
        if (day.holiday) 0 else day.items.sumOf { itemPaise(it) }

    fun parseDays(data: AppData): List<DayEntry> =
        data.days.mapNotNull { (key, record) ->
            runCatching { LocalDate.parse(key) }.getOrNull()?.let { DayEntry(it, record) }
        }.sortedBy { it.date }

    /** Every month that has at least one entry, newest first. */
    fun months(data: AppData): List<MonthSummary> =
        parseDays(data)
            .groupBy { YearMonth.from(it.date) }
            .map { (month, days) -> MonthSummary(month, days) }
            .sortedByDescending { it.month }

    fun month(data: AppData, month: YearMonth): MonthSummary =
        MonthSummary(month, parseDays(data).filter { YearMonth.from(it.date) == month })
}
