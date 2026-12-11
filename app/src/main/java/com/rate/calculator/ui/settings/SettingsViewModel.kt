package com.rate.calculator.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rate.calculator.data.Accent
import com.rate.calculator.data.AppData
import com.rate.calculator.data.AppSettings
import com.rate.calculator.data.DataRepository
import com.rate.calculator.data.FontSize
import com.rate.calculator.data.LegacyImporter
import com.rate.calculator.data.SettingsStore
import com.rate.calculator.data.SyncConflict
import com.rate.calculator.data.SyncManager
import com.rate.calculator.data.SyncOutcome
import com.rate.calculator.data.SyncPlanner
import com.rate.calculator.data.SyncStatus
import com.rate.calculator.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** An old-format file waiting for the user to confirm its rates. */
data class PendingLegacy(val json: String, val fromGist: Boolean)

class SettingsViewModel(
    private val repo: DataRepository,
    private val store: SettingsStore,
    private val sync: SyncManager,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = store.settings
    val status: StateFlow<SyncStatus> = sync.status

    /** One-shot message for a snackbar. */
    val message = MutableStateFlow<String?>(null)

    val pendingLegacy = MutableStateFlow<PendingLegacy?>(null)
    val conflict = MutableStateFlow<SyncConflict?>(null)

    /** A new-format file waiting for the user to confirm replacing what's on the phone. */
    val pendingReplace = MutableStateFlow<AppData?>(null)

    val hasData: Boolean get() = repo.data.value?.let { !SyncPlanner.isEmpty(it) } == true

    // ---------- Appearance ----------

    fun setThemeMode(v: ThemeMode) = store.setThemeMode(v)
    fun setAccent(v: Accent) = store.setAccent(v)
    fun setFontSize(v: FontSize) = store.setFontSize(v)

    // ---------- Gist settings ----------

    fun setGistId(id: String) = store.setGist(id, settings.value.gistFileName)
    fun setGistFileName(name: String) = store.setGist(settings.value.gistId, name)
    fun setAutoSync(v: Boolean) = store.setAutoSync(v)
    fun saveToken(token: String) { store.saveToken(token); message.value = "Token saved" }
    fun clearToken() { store.clearToken(); message.value = "Token removed" }

    // ---------- Sync ----------

    fun syncNow() {
        if (status.value is SyncStatus.Syncing) return
        viewModelScope.launch { handle(sync.sync()) }
    }

    /** [useGist] true = download (overwrite the phone); false = upload (overwrite the gist). */
    fun resolveConflict(useGist: Boolean) {
        val c = conflict.value ?: return
        conflict.value = null
        viewModelScope.launch { handle(sync.resolveConflict(c, useGist)) }
    }

    fun dismissConflict() { conflict.value = null }

    private fun handle(outcome: SyncOutcome) {
        when (outcome) {
            is SyncOutcome.NotConfigured -> message.value = outcome.message
            SyncOutcome.NothingToSync -> message.value = "Nothing to sync yet"
            SyncOutcome.UpToDate -> message.value = "Already up to date"
            is SyncOutcome.Uploaded -> message.value = "Uploaded ${outcome.days} days to the gist"
            is SyncOutcome.Downloaded -> message.value = "Downloaded ${outcome.days} days from the gist"
            is SyncOutcome.Conflict -> conflict.value = outcome.conflict
            is SyncOutcome.LegacyRemote -> pendingLegacy.value = PendingLegacy(outcome.json, fromGist = true)
            is SyncOutcome.Failed -> message.value = outcome.message
        }
    }

    // ---------- Import / export ----------

    fun onFilePicked(text: String) {
        runCatching {
            if (text.isNotBlank() && LegacyImporter.isLegacy(text)) {
                pendingLegacy.value = PendingLegacy(text, fromGist = false)
            } else {
                // Already the new format (e.g. an export from this app). Stamp it as a local
                // change so the next sync treats this phone's data as the newer one.
                val data = repo.fromJson(text).copy(updatedAt = System.currentTimeMillis())
                if (hasData) pendingReplace.value = data else applyReplace(data)
            }
        }.onFailure { message.value = "Couldn't read file: ${it.message}" }
    }

    fun confirmReplace() {
        val data = pendingReplace.value ?: return
        pendingReplace.value = null
        applyReplace(data)
    }

    fun dismissReplace() { pendingReplace.value = null }

    private fun applyReplace(data: AppData) {
        viewModelScope.launch {
            repo.replaceAll(data)
            message.value = "Imported ${data.days.size} days"
        }
    }

    fun confirmLegacyImport(columns: List<LegacyImporter.ColumnRates>) {
        val pending = pendingLegacy.value ?: return
        pendingLegacy.value = null
        runCatching { LegacyImporter.parseWithRates(pending.json, columns) }
            .onSuccess { result ->
                viewModelScope.launch {
                    repo.replaceAll(result.data)
                    val summary = buildString {
                        append("Imported ${result.importedDays} days")
                        if (result.skipped.isNotEmpty()) append(", skipped ${result.skipped.size}")
                    }
                    if (!pending.fromGist) {
                        message.value = summary
                        return@launch
                    }
                    // Convert the gist to the new format straight away
                    message.value = when (val o = sync.uploadCurrent()) {
                        is SyncOutcome.Uploaded -> "$summary. The gist now uses the new format"
                        is SyncOutcome.Failed -> "$summary, but uploading failed: ${o.message}"
                        else -> summary
                    }
                }
            }
            .onFailure { message.value = "Import failed: ${it.message}" }
    }

    fun cancelLegacyImport() { pendingLegacy.value = null }

    fun export(resolver: ContentResolver, uri: Uri) {
        val data = repo.data.value ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    resolver.openOutputStream(uri, "wt")?.use { it.write(repo.toJson(data).encodeToByteArray()) }
                        ?: throw IOException("Couldn't open the file")
                }
            }.onSuccess { message.value = "Exported ${data.days.size} days" }
                .onFailure { message.value = "Export failed: ${it.message}" }
        }
    }
}
