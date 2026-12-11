package com.rate.calculator

import com.rate.calculator.data.AppData
import com.rate.calculator.data.DayRecord
import com.rate.calculator.data.WageCalculator
import com.rate.calculator.data.WorkItem
import com.rate.calculator.ui.months.buildMonthsUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthsUiTest {
    private fun work(pieces: Int) = DayRecord(items = listOf(WorkItem(1, pieces, 2.0)))

    // Dec 2025: 2 days of 100 pieces @2 = ₹200/day; Jan 2026: 1 day of 150 = ₹300/day;
    // Feb 2026: holiday only; Apr 2026: 1 day of 100 (no March, so no comparison)
    private val data = AppData(
        days = mapOf(
            "2025-12-01" to work(100), "2025-12-02" to work(100),
            "2026-01-05" to work(150),
            "2026-02-03" to DayRecord(holiday = true),
            "2026-04-01" to work(100),
        ),
    )
    private val ui = buildMonthsUi(WageCalculator.months(data))

    @Test
    fun heroIsTheNewestMonth() {
        assertEquals("2026-04", ui.hero!!.summary.month.toString())
    }

    @Test
    fun groupsAreByYearNewestFirstWithTotals() {
        assertEquals(listOf(2026, 2025), ui.groups.map { it.year })
        val y2025 = ui.groups.last()
        assertEquals(40000L, y2025.totalPaise)
        assertEquals(2, y2025.workingDays)
        assertEquals(listOf("2026-04", "2026-02", "2026-01"), ui.groups.first().rows.map { it.summary.month.toString() })
    }

    @Test
    fun barIsRelativeToBestMonth() {
        // best month is Dec 2025 (₹400); Jan is ₹300; Apr is ₹200
        val rows = ui.groups.flatMap { it.rows }.associateBy { it.summary.month.toString() }
        assertEquals(1.0f, rows.getValue("2025-12").fraction, 0.0001f)
        assertEquals(0.75f, rows.getValue("2026-01").fraction, 0.0001f)
        assertEquals(0.5f, rows.getValue("2026-04").fraction, 0.0001f)
        assertEquals(0.0f, rows.getValue("2026-02").fraction, 0.0001f)
    }

    @Test
    fun changeComparesAveragePerWorkingDayWithPreviousCalendarMonth() {
        val rows = ui.groups.flatMap { it.rows }.associateBy { it.summary.month.toString() }
        assertEquals(50, rows.getValue("2026-01").avgChangePercent)   // ₹200/day -> ₹300/day
        assertEquals(null, rows.getValue("2025-12").avgChangePercent) // no November
        assertEquals(null, rows.getValue("2026-02").avgChangePercent) // holiday-only month
        assertEquals(null, rows.getValue("2026-04").avgChangePercent) // no March
    }

    @Test
    fun emptyDataHasNoHero() {
        val empty = buildMonthsUi(emptyList())
        assertEquals(null, empty.hero)
        assertTrue(empty.groups.isEmpty())
    }
}
