package com.rate.calculator.ui.worktypes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.Money
import com.rate.calculator.data.WorkType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WorkTypeRow(val type: WorkType, val usedOnDays: Int)

data class WorkTypesState(val active: List<WorkTypeRow>, val archived: List<WorkTypeRow>) {
    val allNames: List<String> get() = (active + archived).map { it.type.name }
}

class WorkTypesViewModel(private val repo: DataRepository) : ViewModel() {

    val state: StateFlow<WorkTypesState?> = repo.data
        .map { d ->
            d ?: return@map null
            val usage = mutableMapOf<Int, Int>()
            d.days.values.forEach { day ->
                day.items.map { it.type }.distinct().forEach { usage[it] = (usage[it] ?: 0) + 1 }
            }
            val rows = d.workTypes
                .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                .map { WorkTypeRow(it, usage[it.id] ?: 0) }
            WorkTypesState(rows.filterNot { it.type.archived }, rows.filter { it.type.archived })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(name: String, rate: Double) = exec { repo.addWorkType(name, round2(rate)) }

    fun update(id: Int, name: String, rate: Double) = exec { repo.updateWorkType(id, name, round2(rate)) }

    fun setArchived(id: Int, archived: Boolean) = exec { repo.setArchived(id, archived) }

    fun move(id: Int, delta: Int) = exec { repo.moveWorkType(id, delta) }

    fun delete(id: Int) = exec { repo.deleteWorkType(id) }

    private fun exec(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    /** Rates are stored to the paisa: 2.755 -> 2.76 */
    private fun round2(rate: Double) = Money.toPaise(rate) / 100.0
}
