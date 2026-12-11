package com.rate.calculator.data

/** What a sync should do after comparing this phone with the gist. */
enum class SyncAction { IN_SYNC, PUSH, PULL, CONFLICT }

/**
 * Pure sync decision, no Android or network, so it runs in plain JVM tests.
 *
 * [lastSyncedUpdatedAt] is the `updatedAt` both sides agreed on at the last
 * successful sync (0 if never synced). Any side whose `updatedAt` is newer than
 * that has changes the other side hasn't seen; if both do, it's a conflict.
 */
object SyncPlanner {

    fun isEmpty(d: AppData): Boolean = d.days.isEmpty() && d.workTypes.isEmpty()

    fun decide(local: AppData, remote: AppData, lastSyncedUpdatedAt: Long): SyncAction {
        if (local == remote) return SyncAction.IN_SYNC
        if (isEmpty(local)) return if (isEmpty(remote)) SyncAction.IN_SYNC else SyncAction.PULL
        if (isEmpty(remote)) return SyncAction.PUSH

        val localChanged = local.updatedAt > lastSyncedUpdatedAt
        val remoteChanged = remote.updatedAt > lastSyncedUpdatedAt
        return when {
            localChanged && remoteChanged -> SyncAction.CONFLICT
            localChanged -> SyncAction.PUSH
            remoteChanged -> SyncAction.PULL
            else -> SyncAction.IN_SYNC
        }
    }
}

object GistId {
    private val valid = Regex("[0-9a-fA-F]{6,}")

    /**
     * Accepts a bare ID or a pasted gist URL
     * ("https://gist.github.com/user/abc123..." -> "abc123...").
     * Returns null if it doesn't look like a gist ID.
     */
    fun normalize(input: String): String? {
        val cleaned = input.trim().substringBefore('#').substringBefore('?').trimEnd('/')
        val last = cleaned.substringAfterLast('/').removeSuffix(".git")
        return last.takeIf { valid.matches(it) }
    }
}
