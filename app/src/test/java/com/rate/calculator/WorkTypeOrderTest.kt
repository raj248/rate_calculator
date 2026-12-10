package com.rate.calculator

import com.rate.calculator.data.WorkType
import com.rate.calculator.data.WorkTypeOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkTypeOrderTest {
    private val types = listOf(
        WorkType(1, "A", 2.75, sortOrder = 0),
        WorkType(2, "B", 2.0, sortOrder = 1, archived = true),
        WorkType(3, "C", 3.0, sortOrder = 2),
    )

    private fun order(list: List<WorkType>) = list.sortedBy { it.sortOrder }.map { it.name }

    @Test
    fun moveSkipsArchivedTypes() {
        // C moves above A in one step even though archived B sits between them
        assertEquals(listOf("C", "B", "A"), order(WorkTypeOrder.move(types, 3, -1)))
    }

    @Test
    fun moveAtEdgeDoesNothing() {
        assertEquals(types, WorkTypeOrder.move(types, 1, -1))
        assertEquals(types, WorkTypeOrder.move(types, 3, 1))
    }
}
