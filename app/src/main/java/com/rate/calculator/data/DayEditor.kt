package com.rate.calculator.data

/** One pieces field on the Add/Edit day screen. */
data class EntryRow(
    val typeId: Int,
    val name: String,
    /** Rate this day is (or will be) saved at: the saved rate if the day already has this type, else the current rate. */
    val rate: Double,
    val archived: Boolean,
)

/**
 * Pure helpers behind the Add/Edit day screen. No Android dependencies, so they
 * run in plain JVM unit tests.
 */
object DayEditor {

    const val MAX_DIGITS = 6

    /**
     * Fields to show, in work-type order: every active type, plus any archived
     * type the day being edited already uses (so its pieces stay visible and
     * editable). A type id that no longer exists in the list shows as "Work #id".
     *
     * A type that is already on the day keeps its saved rate, so correcting a
     * piece count never re-prices the day. Types new to the day use the
     * type's current rate.
     *
     * The app only ever saves one item per type per day; if a hand-edited file
     * has several, the first item's rate is used.
     */
    fun rows(workTypes: List<WorkType>, existing: DayRecord?): List<EntryRow> {
        val savedRate = existing?.items.orEmpty()
            .groupBy { it.type }
            .mapValues { (_, items) -> items.first().rate }

        val known = workTypes
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .filter { !it.archived || it.id in savedRate }
            .map { EntryRow(it.id, it.name, savedRate[it.id] ?: it.rate, it.archived) }

        val knownIds = workTypes.map { it.id }.toSet()
        val orphans = savedRate.keys
            .filter { it !in knownIds }
            .sorted()
            .map { EntryRow(it, "Work #$it", savedRate.getValue(it), archived = true) }

        return known + orphans
    }

    /** Text for each field when opening an existing day. */
    fun initialPieces(existing: DayRecord?): Map<Int, String> =
        existing?.items.orEmpty()
            .groupBy { it.type }
            .mapValues { (_, items) -> items.sumOf { it.pieces }.toString() }
            .filterValues { it != "0" }

    /** Keeps digits only, so the field can't hold "-", "." or "1e5". */
    fun filterPieces(text: String): String = text.filter { it in '0'..'9' }.take(MAX_DIGITS)

    fun parsePieces(text: String?): Int = text?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    fun linePaise(row: EntryRow, text: String?): Long =
        WageCalculator.itemPaise(WorkItem(row.typeId, parsePieces(text), row.rate))

    fun totalPaise(rows: List<EntryRow>, pieces: Map<Int, String>, holiday: Boolean): Long =
        if (holiday) 0 else rows.sumOf { linePaise(it, pieces[it.typeId]) }

    /** A day can be saved if it is a holiday or has at least one piece entered. */
    fun canSave(rows: List<EntryRow>, pieces: Map<Int, String>, holiday: Boolean): Boolean =
        holiday || rows.any { parsePieces(pieces[it.typeId]) > 0 }

    /** Fields left empty or at 0 are not saved. A holiday saves no items. */
    fun buildRecord(
        rows: List<EntryRow>,
        pieces: Map<Int, String>,
        holiday: Boolean,
        note: String,
    ): DayRecord {
        val cleanNote = note.trim().ifBlank { null }
        if (holiday) return DayRecord(holiday = true, items = emptyList(), note = cleanNote)
        val items = rows.mapNotNull { row ->
            val n = parsePieces(pieces[row.typeId])
            if (n > 0) WorkItem(row.typeId, n, row.rate) else null
        }
        return DayRecord(holiday = false, items = items, note = cleanNote)
    }
}
