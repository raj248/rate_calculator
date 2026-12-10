package com.rate.calculator

import com.rate.calculator.data.DayEditor
import com.rate.calculator.data.DayRecord
import com.rate.calculator.data.WorkItem
import com.rate.calculator.data.WorkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayEditorTest {
    private val types = listOf(
        WorkType(1, "A", 2.75, sortOrder = 0),
        WorkType(2, "B", 2.0, sortOrder = 1, archived = true),
        WorkType(3, "C", 3.0, sortOrder = 2),
    )

    @Test
    fun newDayShowsActiveTypesOnly() {
        assertEquals(listOf(1, 3), DayEditor.rows(types, null).map { it.typeId })
    }

    @Test
    fun editingShowsArchivedTypeTheDayUses() {
        val day = DayRecord(items = listOf(WorkItem(2, 10, 2.0)))
        assertEquals(listOf(1, 2, 3), DayEditor.rows(types, day).map { it.typeId })
    }

    @Test
    fun unknownTypeStillShowsWithSavedRate() {
        val day = DayRecord(items = listOf(WorkItem(9, 4, 1.5)))
        val row = DayEditor.rows(types, day).last()
        assertEquals(9, row.typeId)
        assertEquals("Work #9", row.name)
        assertEquals(1.5, row.rate, 0.0)
    }

    @Test
    fun savedRateIsKeptAndNewItemsUseCurrentRate() {
        // Day was saved when type 1 paid 2.50; it now pays 2.75
        val day = DayRecord(items = listOf(WorkItem(1, 100, 2.5)))
        val rows = DayEditor.rows(types, day)
        assertEquals(2.5, rows.first { it.typeId == 1 }.rate, 0.0)
        assertEquals(3.0, rows.first { it.typeId == 3 }.rate, 0.0)

        // Changing the pieces keeps the 2.50 rate; adding type 3 uses 3.00
        val rec = DayEditor.buildRecord(rows, mapOf(1 to "120", 3 to "5"), false, "")
        assertEquals(listOf(WorkItem(1, 120, 2.5), WorkItem(3, 5, 3.0)), rec.items)
    }

    @Test
    fun totalIsExactInPaise() {
        val rows = DayEditor.rows(types, null) // A 2.75, C 3.00
        // 147 × 2.75 = 404.25 ; 3 × 3 = 9
        assertEquals(41325L, DayEditor.totalPaise(rows, mapOf(1 to "147", 3 to "3"), false))
    }

    @Test
    fun holidayTotalsZeroAndSavesNoItems() {
        val rows = DayEditor.rows(types, null)
        val pieces = mapOf(1 to "50")
        assertEquals(0L, DayEditor.totalPaise(rows, pieces, true))
        val rec = DayEditor.buildRecord(rows, pieces, true, " ")
        assertTrue(rec.holiday)
        assertTrue(rec.items.isEmpty())
        assertEquals(null, rec.note)
    }

    @Test
    fun emptyAndZeroFieldsAreNotSaved() {
        val rows = DayEditor.rows(types, null)
        val rec = DayEditor.buildRecord(rows, mapOf(1 to "0", 3 to ""), false, "  late shift ")
        assertTrue(rec.items.isEmpty())
        assertEquals("late shift", rec.note)
    }

    @Test
    fun cannotSaveEmptyWorkingDay() {
        val rows = DayEditor.rows(types, null)
        assertFalse(DayEditor.canSave(rows, emptyMap(), false))
        assertFalse(DayEditor.canSave(rows, mapOf(1 to "0"), false))
        assertTrue(DayEditor.canSave(rows, mapOf(1 to "1"), false))
        assertTrue(DayEditor.canSave(rows, emptyMap(), true))
    }

    @Test
    fun piecesFieldKeepsDigitsOnly() {
        assertEquals("125", DayEditor.filterPieces("1-2.5e"))
        assertEquals("123456", DayEditor.filterPieces("1234567890"))
    }

    @Test
    fun openingADayFillsFieldsFromSavedItems() {
        val day = DayRecord(items = listOf(WorkItem(1, 126, 2.75), WorkItem(3, 36, 3.0)))
        assertEquals(mapOf(1 to "126", 3 to "36"), DayEditor.initialPieces(day))
    }
}
