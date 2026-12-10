package com.rate.calculator.data

import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

/**
 * Single source of truth. Keeps [AppData] in memory and in one JSON file
 * (filesDir/data.json). The data is small (a few hundred days), so a JSON
 * file is simpler than a database and matches the gist format exactly.
 */
class DataRepository(file: File, scope: CoroutineScope) {

    private val atomicFile = AtomicFile(file)
    private val mutex = Mutex()

    /** null until the file has been read from disk. */
    private val _data = MutableStateFlow<AppData?>(null)
    val data: StateFlow<AppData?> = _data.asStateFlow()

    init {
        scope.launch { _data.value = withContext(Dispatchers.IO) { readFromDisk() } }
    }

    // ---------- Work types ----------

    suspend fun addWorkType(name: String, rate: Double) = update { d ->
        val nextId = (d.workTypes.maxOfOrNull { it.id } ?: 0) + 1
        val nextOrder = (d.workTypes.maxOfOrNull { it.sortOrder } ?: -1) + 1
        d.copy(workTypes = d.workTypes + WorkType(nextId, name.trim(), rate, sortOrder = nextOrder))
    }

    /** Rate changes apply to new entries only; saved days keep their own rate. */
    suspend fun updateWorkType(id: Int, name: String, rate: Double) = update { d ->
        d.copy(workTypes = d.workTypes.map {
            if (it.id == id) it.copy(name = name.trim(), rate = rate) else it
        })
    }

    suspend fun setArchived(id: Int, archived: Boolean) = update { d ->
        d.copy(workTypes = d.workTypes.map { if (it.id == id) it.copy(archived = archived) else it })
    }

    /** Moves a work type one place up (-1) or down (+1) in the list. */
    suspend fun moveWorkType(id: Int, delta: Int) = update { d ->
        val sorted = d.workTypes.sortedBy { it.sortOrder }.toMutableList()
        val from = sorted.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in sorted.indices) return@update d
        sorted.add(to, sorted.removeAt(from))
        d.copy(workTypes = sorted.mapIndexed { i, t -> t.copy(sortOrder = i) })
    }

    // ---------- Days ----------

    suspend fun saveDay(date: LocalDate, record: DayRecord) = update { d ->
        d.copy(days = (d.days + (date.toString() to record)).toSortedMap())
    }

    suspend fun deleteDay(date: LocalDate) = update { d ->
        d.copy(days = d.days - date.toString())
    }

    // ---------- Whole-dataset operations (import, sync) ----------

    suspend fun replaceAll(newData: AppData) = update(touch = false) {
        newData.copy(days = newData.days.toSortedMap())
    }

    fun toJson(d: AppData): String = json.encodeToString(AppData.serializer(), d)

    fun fromJson(text: String): AppData = json.decodeFromString(AppData.serializer(), text)

    // ---------- Internals ----------

    private suspend fun update(touch: Boolean = true, transform: (AppData) -> AppData) {
        mutex.withLock {
            val current = _data.value ?: withContext(Dispatchers.IO) { readFromDisk() }
            var next = transform(current)
            if (next == current) return
            if (touch) next = next.copy(updatedAt = System.currentTimeMillis())
            withContext(Dispatchers.IO) { writeToDisk(next) }
            _data.value = next
        }
    }

    private fun readFromDisk(): AppData =
        if (!atomicFile.baseFile.exists()) AppData()
        else runCatching { fromJson(atomicFile.readFully().decodeToString()) }.getOrElse { AppData() }

    private fun writeToDisk(d: AppData) {
        val out = atomicFile.startWrite()
        try {
            out.write(toJson(d).encodeToByteArray())
            atomicFile.finishWrite(out)
        } catch (e: Exception) {
            atomicFile.failWrite(out)
            throw e
        }
    }

    companion object {
        val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
