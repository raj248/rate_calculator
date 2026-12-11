package com.rate.calculator.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Syncing : SyncStatus

    /** A network problem; the manager retries on its own. */
    data class Failed(val message: String) : SyncStatus

    /** Needs the user: a conflict, a bad token, the old gist format... */
    data class NeedsAttention(val message: String) : SyncStatus
}

/** Phone and gist both changed since the last sync; the user picks which one wins. */
data class SyncConflict(val local: AppData, val remote: AppData, val fileName: String)

sealed interface SyncOutcome {
    data class NotConfigured(val message: String) : SyncOutcome
    data object NothingToSync : SyncOutcome
    data object UpToDate : SyncOutcome
    data class Uploaded(val days: Int) : SyncOutcome
    data class Downloaded(val days: Int) : SyncOutcome
    data class Conflict(val conflict: SyncConflict) : SyncOutcome
    data class LegacyRemote(val json: String) : SyncOutcome
    data class Failed(val message: String, val retryable: Boolean) : SyncOutcome
}

/**
 * Keeps the phone and the gist in step. One instance for the whole app.
 *
 * - Automatically: after every change to the data (a short pause after the last edit), and once
 *   when the app starts. Network failures retry a few times; anything that needs a decision
 *   (conflict, old-format gist, bad token) stops and is reported in [status].
 * - Manually: [sync], [resolveConflict], [uploadCurrent] from the Settings screen.
 *
 * Syncs never overlap, and a sync that has started always finishes, even if the screen that
 * started it is closed.
 */
class SyncManager(
    private val repo: DataRepository,
    private val store: SettingsStore,
    private val gist: GistClient,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    /** Starts watching for changes. Call once, from Application.onCreate. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            repo.data.filterNotNull()
                .map { it.updatedAt }
                .distinctUntilChanged()
                .debounce(DEBOUNCE_MS)
                .collectIndexed { index, updatedAt ->
                    // The first value is the app opening: always check the gist (picks up changes
                    // made elsewhere). After that, only react to edits made on this phone.
                    if (index == 0 || updatedAt > store.settings.value.lastSyncedUpdatedAt) autoSync()
                }
        }
    }

    /** Runs [sync] in the background (not tied to a screen). */
    fun syncInBackground() { scope.launch { sync() } }

    suspend fun sync(): SyncOutcome = tracked {
        val cfg = readConfig()
        val local = repo.data.filterNotNull().first()
        val file = gist.fetch(cfg.gistId, cfg.token, cfg.fileName)
        if (file.name != cfg.fileName) store.setGist(store.settings.value.gistId, file.name)

        if (file.content.isNotBlank() && LegacyImporter.isLegacy(file.content)) {
            return@tracked SyncOutcome.LegacyRemote(file.content)
        }
        val remote = if (file.content.isBlank()) AppData() else repo.fromJson(file.content)
        if (remote.version > AppData.CURRENT_VERSION) {
            return@tracked SyncOutcome.Failed("The gist was written by a newer version of the app. Update the app first", false)
        }

        val s = store.settings.value
        when (SyncPlanner.decide(local, remote, s.lastSyncedUpdatedAt, s.pendingPushUpdatedAt)) {
            SyncAction.IN_SYNC -> {
                store.setLastSync(local.updatedAt, now())
                if (SyncPlanner.isEmpty(local)) SyncOutcome.NothingToSync else SyncOutcome.UpToDate
            }
            SyncAction.PUSH -> {
                push(cfg, file.name, local)
                SyncOutcome.Uploaded(local.days.size)
            }
            SyncAction.PULL -> {
                repo.replaceAll(remote)
                store.setLastSync(remote.updatedAt, now())
                SyncOutcome.Downloaded(remote.days.size)
            }
            SyncAction.CONFLICT -> SyncOutcome.Conflict(SyncConflict(local, remote, file.name))
        }
    }

    /** [useGist] true = download (overwrite the phone); false = upload (overwrite the gist). */
    suspend fun resolveConflict(c: SyncConflict, useGist: Boolean): SyncOutcome = tracked {
        val cfg = readConfig()
        if (useGist) {
            repo.replaceAll(c.remote)
            store.setLastSync(c.remote.updatedAt, now())
            SyncOutcome.Downloaded(c.remote.days.size)
        } else {
            push(cfg, c.fileName, c.local)
            SyncOutcome.Uploaded(c.local.days.size)
        }
    }

    /** Uploads whatever is on the phone now (used right after converting an old-format gist). */
    suspend fun uploadCurrent(): SyncOutcome = tracked {
        val cfg = readConfig()
        val data = repo.data.filterNotNull().first()
        push(cfg, cfg.fileName, data)
        SyncOutcome.Uploaded(data.days.size)
    }

    // ---------- Internals ----------

    private class Config(val gistId: String, val token: String, val fileName: String)
    private class NotConfigured(message: String) : Exception(message)

    private fun readConfig(): Config {
        val s = store.settings.value
        val gistId = GistId.normalize(s.gistId) ?: throw NotConfigured("Enter your gist ID first")
        if (s.gistFileName.isBlank()) throw NotConfigured("Enter the gist file name first")
        val token = store.token() ?: throw NotConfigured(
            if (s.hasToken) "The saved token can't be read any more. Enter it again" else "Add your GitHub token first",
        )
        return Config(gistId, token, s.gistFileName.trim())
    }

    private suspend fun push(cfg: Config, fileName: String, data: AppData) {
        store.setPendingPush(data.updatedAt)
        gist.push(cfg.gistId, cfg.token, fileName, repo.toJson(data))
        store.setLastSync(data.updatedAt, now())
    }

    private fun canAutoSync(): Boolean {
        val s = store.settings.value
        return s.autoSync && s.hasToken && GistId.normalize(s.gistId) != null && s.gistFileName.isNotBlank()
    }

    private suspend fun autoSync() {
        var attempt = 0
        while (canAutoSync()) {
            val outcome = sync()
            if (outcome !is SyncOutcome.Failed || !outcome.retryable || attempt >= RETRY_DELAYS_MS.size) return
            delay(RETRY_DELAYS_MS[attempt++])
        }
    }

    /** Runs [block] one at a time, always to completion, and turns the result into [status]. */
    private suspend fun tracked(block: suspend () -> SyncOutcome): SyncOutcome = mutex.withLock {
        _status.value = SyncStatus.Syncing
        val outcome = withContext(NonCancellable) {
            try {
                block()
            } catch (e: NotConfigured) {
                SyncOutcome.NotConfigured(e.message.orEmpty())
            } catch (e: GistException) {
                SyncOutcome.Failed(e.message.orEmpty(), retryable = e.code >= 500)
            } catch (e: IOException) {
                SyncOutcome.Failed("Couldn't reach GitHub. Check your connection", retryable = true)
            } catch (e: IllegalArgumentException) {
                // includes kotlinx.serialization.SerializationException
                SyncOutcome.Failed("The gist file isn't valid Work Tracker data", retryable = false)
            }
        }
        _status.value = when (outcome) {
            is SyncOutcome.Failed ->
                if (outcome.retryable) SyncStatus.Failed(outcome.message) else SyncStatus.NeedsAttention(outcome.message)
            is SyncOutcome.Conflict ->
                SyncStatus.NeedsAttention("Phone and gist both changed. Open Settings to choose which to keep.")
            is SyncOutcome.LegacyRemote ->
                SyncStatus.NeedsAttention("The gist still has the old format. Open Settings and tap Sync now to import it.")
            else -> SyncStatus.Idle
        }
        outcome
    }

    private fun now() = System.currentTimeMillis()

    private companion object {
        const val DEBOUNCE_MS = 1_500L
        val RETRY_DELAYS_MS = longArrayOf(30_000, 120_000, 600_000)
    }
}
