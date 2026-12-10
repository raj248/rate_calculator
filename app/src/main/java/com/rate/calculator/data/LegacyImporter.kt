package com.rate.calculator.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate

/**
 * Converts the old Expo app's rate-data.json:
 *
 *   { "10-2026": { "01": [126, 36], "03": [0, 0], ... }, ... }
 *
 * Each array slot becomes its own work type. All-zero days become holidays.
 */
object LegacyImporter {

    data class Result(val data: AppData, val importedDays: Int, val skipped: List<String>)

    /** Returns true if [json] looks like the old format rather than a v2 file. */
    fun isLegacy(json: String): Boolean {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return false
        return root.keys.isNotEmpty() && root.keys.all { MONTH_KEY.matches(it) }
    }

    /** How many work kinds the old file has (the longest day array). Usually 2. */
    fun slotCount(json: String): Int =
        Json.parseToJsonElement(json).jsonObject.values
            .flatMap { it.jsonObject.values }
            .maxOfOrNull { (it as? JsonArray)?.size ?: 0 } ?: 0

    /**
     * Rates for one column of the old file. If the rate changed once, days before
     * [changedFrom] are priced at [earlier] and days from it onwards at [current].
     */
    data class ColumnRates(
        val current: Double,
        val earlier: Double? = null,
        val changedFrom: LocalDate? = null,
    ) {
        fun rateOn(date: LocalDate): Double =
            if (earlier != null && changedFrom != null && date < changedFrom) earlier else current
    }

    /** Same rate for every day in each column. */
    fun parse(json: String, rates: List<Double>, now: Long = System.currentTimeMillis()): Result =
        parseWithRates(json, rates.map { ColumnRates(it) }, now = now)

    /**
     * @param columns one entry per array slot, in slot order.
     * @param names optional display names for the created work types.
     */
    fun parseWithRates(
        json: String,
        columns: List<ColumnRates>,
        names: List<String> = columns.map { "₹${Money.formatRate(it.current)} work" },
        now: Long = System.currentTimeMillis(),
    ): Result {
        require(columns.isNotEmpty()) { "Need at least one rate" }
        val workTypes = columns.mapIndexed { i, col ->
            WorkType(id = i + 1, name = names.getOrElse(i) { "Work ${i + 1}" }, rate = col.current, sortOrder = i)
        }

        val days = sortedMapOf<String, DayRecord>()
        val skipped = mutableListOf<String>()
        val root = Json.parseToJsonElement(json).jsonObject

        for ((monthKey, monthValue) in root) {
            val m = MONTH_KEY.matchEntire(monthKey)
            if (m == null) { skipped += monthKey; continue }
            val (mm, yyyy) = m.destructured

            for ((dayKey, value) in monthValue.jsonObject) {
                val label = "$dayKey-$monthKey"
                val date = runCatching {
                    LocalDate.of(yyyy.toInt(), mm.toInt(), dayKey.toInt())
                }.getOrNull()
                val counts = runCatching {
                    (value as JsonArray).map { it.jsonPrimitive.int }
                }.getOrNull()
                if (date == null || counts == null) { skipped += label; continue }

                val items = counts.mapIndexedNotNull { slot, pieces ->
                    if (pieces <= 0 || slot >= columns.size) null
                    else WorkItem(type = slot + 1, pieces = pieces, rate = columns[slot].rateOn(date))
                }
                days[date.toString()] = DayRecord(holiday = items.isEmpty(), items = items)
            }
        }
        return Result(AppData(workTypes = workTypes, days = days, updatedAt = now), days.size, skipped)
    }

    private val MONTH_KEY = Regex("""(\d{2})-(\d{4})""")
}
