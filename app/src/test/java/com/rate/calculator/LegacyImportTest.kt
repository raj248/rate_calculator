package com.rate.calculator

import com.rate.calculator.data.DayRecord
import com.rate.calculator.data.LegacyImporter
import com.rate.calculator.data.Money
import com.rate.calculator.data.WageCalculator
import com.rate.calculator.data.WorkItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Runs the real rate-data.json (src/test/resources) through the importer. */
class LegacyImportTest {

    private val json = javaClass.classLoader!!.getResource("rate-data.json")!!.readText()

    @Test
    fun detectsLegacyFormat() {
        assertTrue(LegacyImporter.isLegacy(json))
        assertEquals(2, LegacyImporter.slotCount(json))
    }

    @Test
    fun monthTotalsMatchOldAppMonthList() {
        // The old app's month list priced column 1 at ₹2.50 — these are its numbers.
        val data = LegacyImporter.parse(json, rates = listOf(2.5, 2.0)).data
        val expected = mapOf(
            "2026-12" to "₹1,118", "2026-11" to "₹7,395.5", "2026-10" to "₹9,945",
            "2026-09" to "₹10,435", "2026-08" to "₹10,040.5", "2026-07" to "₹9,989",
            "2026-06" to "₹9,366", "2026-05" to "₹1,282.5", "2026-04" to "₹9,437.5",
            "2026-03" to "₹6,400", "2026-02" to "₹8,511.5",
        )
        val months = WageCalculator.months(data).associateBy { it.month.toString() }
        expected.forEach { (month, total) ->
            assertEquals(month, total, Money.format(months.getValue(month).totalPaise))
        }
    }

    @Test
    fun october2026AtCurrentRates() {
        val data = LegacyImporter.parse(json, rates = listOf(2.75, 2.0)).data
        val oct = WageCalculator.month(data, YearMonth.of(2026, 10))
        assertEquals(31, oct.days.size)
        assertEquals(28, oct.workingDays)
        assertEquals(3, oct.holidays)
        assertEquals(1_078_750L, oct.totalPaise) // ₹10,787.50 = sum of the day rows in the old app
        // Day rows match the old app's month screen
        val byDay = oct.days.associate { it.date.dayOfMonth to Money.format(it.totalPaise) }
        assertEquals("₹418.5", byDay[1])
        assertEquals("₹404.25", byDay[8])
        assertEquals("₹0", byDay[3])
    }

    @Test
    fun zeroDaysBecomeHolidaysAndRatesAreStoredPerEntry() {
        val data = LegacyImporter.parse(json, rates = listOf(2.75, 2.0)).data
        assertTrue(data.days.getValue("2026-10-03").holiday)
        val oct1 = data.days.getValue("2026-10-01")
        assertFalse(oct1.holiday)
        assertEquals(listOf(WorkItem(1, 126, 2.75), WorkItem(2, 36, 2.0)), oct1.items)
        assertEquals(2, data.workTypes.size)
    }

    @Test
    fun allDaysImported() {
        val result = LegacyImporter.parse(json, rates = listOf(2.75, 2.0))
        assertTrue(result.skipped.isEmpty())
        assertEquals(LocalDate.parse("2025-02-01"), WageCalculator.parseDays(result.data).first().date)
    }

    @Test
    fun rateChangeFromJune2026() {
        val columns = listOf(
            LegacyImporter.ColumnRates(current = 2.75, earlier = 2.5, changedFrom = LocalDate.of(2026, 6, 1)),
            LegacyImporter.ColumnRates(current = 2.0),
        )
        val data = LegacyImporter.parseWithRates(json, columns).data
        val months = WageCalculator.months(data).associateBy { it.month.toString() }
        assertEquals("₹11,312.5", Money.format(months.getValue("2025-12").totalPaise)) // ₹2.50
        assertEquals("₹1,282.5", Money.format(months.getValue("2026-05").totalPaise))  // ₹2.50
        assertEquals("₹10,140", Money.format(months.getValue("2026-06").totalPaise))   // ₹2.75
        assertEquals("₹10,787.5", Money.format(months.getValue("2026-10").totalPaise)) // ₹2.75
        assertEquals(2.5, data.days.getValue("2026-05-15").items.first().rate, 0.0)
        assertEquals(2.75, data.days.getValue("2026-06-02").items.first().rate, 0.0)
        assertEquals(2.75, data.workTypes.first().rate, 0.0) // current rate for new entries
    }

    @Test
    fun rateChangeDoesNotAffectSavedEntries() {
        val old = DayRecord(items = listOf(WorkItem(type = 1, pieces = 100, rate = 2.5)))
        val new = DayRecord(items = listOf(WorkItem(type = 1, pieces = 100, rate = 2.75)))
        assertEquals(25_000L, WageCalculator.dayPaise(old))
        assertEquals(27_500L, WageCalculator.dayPaise(new))
    }
}
