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
import com.rate.calculator.data.GistClient
import com.rate.calculator.data.GistException
import com.rate.calculator.data.GistId
import com.rate.calculator.data.LegacyImporter
import com.rate.calculator.data.SettingsStore
import com.rate.calculator.data.SyncAction
import com.rate.calculator.data.SyncPlanner
import com.rate.calculator.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** An old-format file waiting for the user to confirm its rates. */
data class PendingLegacy(val json: String, val fromGist: Boolean)

/** Phone and gist both changed since the last sync; the user picks which one wins. */
data class SyncConflict(val local: AppData, val remote: AppData, val fileName: String)

class SettingsViewModel(
    private val repo: DataRepository,
    private val store: SettingsStore,
    private val gist: GistClient,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = store.settings

    val syncing = MutableStateFlow(false)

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
    fun saveToken(token: String) { store.saveToken(token); message.value = "Token saved" }
    fun clearToken() { store.clearToken(); message.value = "Token removed" }

    // ---------- Sync ----------

    fun syncNow() {
        if (syncing.value) return
        val s = settings.value
        val gistId = GistId.normalize(s.gistId)
        if (gistId == null) { message.value = "Enter your gist ID first"; return }
        if (s.gistFileName.isBlank()) { message.value = "Enter the gist file name first"; return }
        val token = store.token()
        if (token == null) {
            message.value = if (s.hasToken) "The saved token can't be read any more. Enter it again" else "Add your GitHub token first"
            return
        }
        guarded { runSync(gistId, token, s) }
    }

    private suspend fun runSync(gistId: String, token: String, s: AppSettings) {
        val local = repo.data.filterNotNull().first()
        val remoteFile = gist.fetch(gistId, token, s.gistFileName.trim())
        if (remoteFile.name != s.gistFileName) store.setGist(s.gistId, remoteFile.name)

        val text = remoteFile.content
        if (text.isNotBlank() && LegacyImporter.isLegacy(text)) {
            pendingLegacy.value = PendingLegacy(text, fromGist = true)
            return
        }
        val remote = if (text.isBlank()) AppData() else repo.fromJson(text)
        if (remote.version > AppData.CURRENT_VERSION) {
            message.value = "The gist was written by a newer version of the app. Update the app first"
            return
        }

        when (SyncPlanner.decide(local, remote, s.lastSyncedUpdatedAt)) {
            SyncAction.IN_SYNC -> {
                store.setLastSync(local.updatedAt, now())
                message.value = if (SyncPlanner.isEmpty(local)) "Nothing to sync yet" else "Already up to date"
            }
            SyncAction.PUSH -> {
                gist.push(gistId, token, remoteFile.name, repo.toJson(local))
                store.setLastSync(local.updatedAt, now())
                message.value = "Uploaded ${local.days.size} days to the gist"
            }
            SyncAction.PULL -> {
                repo.replaceAll(remote)
                store.setLastSync(remote.updatedAt, now())
                message.value = "Downloaded ${remote.days.size} days from the gist"
            }
            SyncAction.CONFLICT -> conflict.value = SyncConflict(local, remote, remoteFile.name)
        }
    }

    /** [useGist] true = download (overwrite the phone); false = upload (overwrite the gist). */
    fun resolveConflict(useGist: Boolean) {
        val c = conflict.value ?: return
        conflict.value = null
        val gistId = GistId.normalize(settings.value.gistId) ?: return
        val token = store.token() ?: return
        guarded {
            if (useGist) {
                repo.replaceAll(c.remote)
                store.setLastSync(c.remote.updatedAt, now())
                message.value = "Downloaded ${c.remote.days.size} days from the gist"
            } else {
                gist.push(gistId, token, c.fileName, repo.toJson(c.local))
                store.setLastSync(c.local.updatedAt, now())
                message.value = "Uploaded ${c.local.days.size} days to the gist"
            }
        }
    }

    fun dismissConflict() { conflict.value = null }

    // ---------- Import / export ----------

    fun onFilePicked(text: String) {
        runCatching {
            if (text.isNotBlank() && LegacyImporter.isLegacy(text)) {
                pendingLegacy.value = PendingLegacy(text, fromGist = false)
            } else {
                // Already the new format (e.g. an export from this app). Stamp it as a local
                // change so the next sync treats this phone's data as the newer one.
                val data = repo.fromJson(text).copy(updatedAt = now())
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
                guarded {
                    repo.replaceAll(result.data)
                    val summary = buildString {
                        append("Imported ${result.importedDays} days")
                        if (result.skipped.isNotEmpty()) append(", skipped ${result.skipped.size}")
                    }
                    if (pending.fromGist) {
                        // Convert the gist to the new format straight away
                        val s = settings.value
                        val gistId = GistId.normalize(s.gistId)
                        val token = store.token()
                        if (gistId != null && token != null) {
                            val saved = repo.data.value ?: result.data
                            gist.push(gistId, token, s.gistFileName.trim(), repo.toJson(saved))
                            store.setLastSync(saved.updatedAt, now())
                            message.value = "$summary. The gist now uses the new format"
                            return@guarded
                        }
                    }
                    message.value = summary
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

    // ---------- Internals ----------

    private fun now() = System.currentTimeMillis()

    /** Runs [block] with the syncing flag set, turning known failures into a message. */
    private fun guarded(block: suspend () -> Unit) {
        syncing.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: GistException) {
                message.value = e.message
            } catch (e: IOException) {
                message.value = "Couldn't reach GitHub. Check your connection (${e.message})"
            } catch (e: IllegalArgumentException) {
                // includes kotlinx.serialization.SerializationException
                message.value = "The gist file isn't valid Work Tracker data"
            } finally {
                syncing.value = false
            }
        }
    }
}
