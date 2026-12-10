package com.rate.calculator.data

import kotlinx.serialization.Serializable

/**
 * Everything the app stores. This is also exactly what gets written to the gist
 * (format version 2), so local storage and sync share one format.
 *
 * Day keys are ISO dates: "2026-10-01".
 */
@Serializable
data class AppData(
    val version: Int = CURRENT_VERSION,
    val workTypes: List<WorkType> = emptyList(),
    val days: Map<String, DayRecord> = emptyMap(),
    /** Epoch millis of the last local change; used to decide sync direction. */
    val updatedAt: Long = 0L,
) {
    companion object {
        const val CURRENT_VERSION = 2
    }
}

/**
 * A kind of piece work, e.g. "Collar" at ₹2.75 per piece.
 *
 * Changing [rate] only affects entries saved after the change, because every
 * [WorkItem] keeps its own copy of the rate. Archived types are hidden from the
 * entry screen but still show up in past months.
 */
@Serializable
data class WorkType(
    val id: Int,
    val name: String,
    val rate: Double,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
)

/** Pieces done for one work type on one day, with the rate that applied that day. */
@Serializable
data class WorkItem(
    val type: Int,
    val pieces: Int,
    val rate: Double,
)

@Serializable
data class DayRecord(
    val holiday: Boolean = false,
    val items: List<WorkItem> = emptyList(),
    val note: String? = null,
)
