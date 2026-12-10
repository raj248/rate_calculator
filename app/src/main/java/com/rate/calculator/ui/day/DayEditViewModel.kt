package com.rate.calculator.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.DayEditor
import com.rate.calculator.data.DayRecord
import com.rate.calculator.data.EntryRow
import com.rate.calculator.data.WageCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DayRowUi(val row: EntryRow, val text: String, val linePaise: Long)

data class DayEditUi(
    val date: LocalDate,
    val holiday: Boolean,
    val rows: List<DayRowUi>,
    val note: String,
    val totalPaise: Long,
    val canSave: Boolean,
    /** true when the screen opened on a day that already had an entry */
    val isEditing: Boolean,
    /** The entry on [date] that saving would overwrite, if any (never the entry being edited). */
    val replaces: DayRecord?,
) {
    val replacesPaise: Long get() = replaces?.let { WageCalculator.dayPaise(it) } ?: 0L
}

/**
 * Form state for one entry. Opening a date that already has an entry edits it;
 * otherwise it starts blank. Changing the date of an entry being edited moves it.
 */
class DayEditViewModel(
    private val repo: DataRepository,
    initialDate: LocalDate,
) : ViewModel() {

    private data class Form(
        val date: LocalDate,
        val holiday: Boolean,
        val pieces: Map<Int, String>,
        val note: String,
    )

    private val form = MutableStateFlow<Form?>(null)

    /** The record this screen opened on (null = new entry), and the date it lives on. */
    private var original: DayRecord? = null
    private var originalDate: LocalDate? = null
    private var saving = false

    init {
        viewModelScope.launch {
            val data = repo.data.filterNotNull().first()
            val record = data.days[initialDate.toString()]
            original = record
            originalDate = record?.let { initialDate }
            form.value = Form(
                date = initialDate,
                holiday = record?.holiday == true,
                pieces = DayEditor.initialPieces(record),
                note = record?.note.orEmpty(),
            )
        }
    }

    /** null while loading */
    val ui: StateFlow<DayEditUi?> = combine(repo.data, form) { data, f ->
        if (data == null || f == null) return@combine null
        val rows = DayEditor.rows(data.workTypes, original)
        DayEditUi(
            date = f.date,
            holiday = f.holiday,
            rows = rows.map { DayRowUi(it, f.pieces[it.typeId].orEmpty(), DayEditor.linePaise(it, f.pieces[it.typeId])) },
            note = f.note,
            totalPaise = DayEditor.totalPaise(rows, f.pieces, f.holiday),
            canSave = DayEditor.canSave(rows, f.pieces, f.holiday),
            isEditing = originalDate != null,
            replaces = if (f.date != originalDate) data.days[f.date.toString()] else null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setDate(date: LocalDate) = form.update { it.copy(date = date) }

    fun setHoliday(holiday: Boolean) = form.update { it.copy(holiday = holiday) }

    fun setPieces(typeId: Int, text: String) =
        form.update { it.copy(pieces = it.pieces + (typeId to DayEditor.filterPieces(text))) }

    fun setNote(text: String) = form.update { it.copy(note = text) }

    /** [onDone] runs after the entry is written. */
    fun save(onDone: () -> Unit) {
        val f = form.value ?: return
        val data = repo.data.value ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            val rows = DayEditor.rows(data.workTypes, original)
            if (!DayEditor.canSave(rows, f.pieces, f.holiday)) { saving = false; return@launch }
            val record = DayEditor.buildRecord(rows, f.pieces, f.holiday, f.note)
            val from = originalDate
            if (from != null && from != f.date) repo.moveDay(from, f.date, record)
            else repo.saveDay(f.date, record)
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val date = originalDate ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            repo.deleteDay(date)
            onDone()
        }
    }

    private fun MutableStateFlow<Form?>.update(change: (Form) -> Form) {
        value = value?.let(change)
    }
}
