package com.rate.calculator

import com.rate.calculator.data.AppData
import com.rate.calculator.data.DayRecord
import com.rate.calculator.data.GistId
import com.rate.calculator.data.SyncAction
import com.rate.calculator.data.SyncPlanner
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncPlannerTest {
    private fun data(updatedAt: Long, vararg days: String) =
        AppData(days = days.associateWith { DayRecord(holiday = true) }, updatedAt = updatedAt)

    private val empty = AppData()

    @Test
    fun identicalDataIsInSync() {
        assertEquals(SyncAction.IN_SYNC, SyncPlanner.decide(data(5, "2026-10-01"), data(5, "2026-10-01"), 0))
    }

    @Test
    fun emptyPhoneDownloads() {
        assertEquals(SyncAction.PULL, SyncPlanner.decide(empty, data(5, "2026-10-01"), 0))
    }

    @Test
    fun emptyGistUploads() {
        assertEquals(SyncAction.PUSH, SyncPlanner.decide(data(5, "2026-10-01"), empty, 0))
    }

    @Test
    fun bothEmptyIsInSync() {
        assertEquals(SyncAction.IN_SYNC, SyncPlanner.decide(empty, empty, 0))
    }

    @Test
    fun onlyPhoneChangedSinceLastSyncUploads() {
        // last agreed at 10; phone edited at 20, gist untouched
        assertEquals(SyncAction.PUSH, SyncPlanner.decide(data(20, "2026-10-01", "2026-10-02"), data(10, "2026-10-01"), 10))
    }

    @Test
    fun onlyGistChangedSinceLastSyncDownloads() {
        assertEquals(SyncAction.PULL, SyncPlanner.decide(data(10, "2026-10-01"), data(30, "2026-10-01", "2026-10-02"), 10))
    }

    @Test
    fun bothChangedIsAConflict() {
        assertEquals(SyncAction.CONFLICT, SyncPlanner.decide(data(20, "2026-10-02"), data(30, "2026-10-03"), 10))
    }

    @Test
    fun firstSyncWithDataOnBothSidesIsAConflict() {
        assertEquals(SyncAction.CONFLICT, SyncPlanner.decide(data(20, "2026-10-02"), data(30, "2026-10-03"), 0))
    }

    @Test
    fun gistIdAcceptsIdsAndUrls() {
        val id = "0a1b2c3d4e5f60718293a4b5c6d7e8f9"
        assertEquals(id, GistId.normalize(" $id "))
        assertEquals(id, GistId.normalize("https://gist.github.com/zedd/$id"))
        assertEquals(id, GistId.normalize("https://gist.github.com/zedd/$id/"))
        assertEquals(id, GistId.normalize("https://gist.github.com/zedd/$id#file-rate-data-json"))
        assertEquals(null, GistId.normalize("not a gist"))
        assertEquals(null, GistId.normalize(""))
    }

    @Test
    fun interruptedUploadThatReachedTheGistIsNotAConflict() {
        // Phone uploaded version 20, crashed before recording it, then edited again (30).
        // The gist holds our own version 20, so this is a plain upload, not a conflict.
        val local = data(30, "2026-10-01", "2026-10-02", "2026-10-03")
        val remote = data(20, "2026-10-01", "2026-10-02")
        assertEquals(SyncAction.CONFLICT, SyncPlanner.decide(local, remote, 10))
        assertEquals(SyncAction.PUSH, SyncPlanner.decide(local, remote, 10, pendingPushUpdatedAt = 20))
    }

    @Test
    fun pendingMarkerIsIgnoredWhenGistHasSomeoneElsesVersion() {
        val local = data(30, "2026-10-01", "2026-10-02")
        val remote = data(25, "2026-10-09")
        assertEquals(SyncAction.CONFLICT, SyncPlanner.decide(local, remote, 10, pendingPushUpdatedAt = 20))
    }
}
