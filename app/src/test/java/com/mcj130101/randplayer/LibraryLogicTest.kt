package com.mcj130101.randplayer

import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.smb.LocalHosts
import com.mcj130101.randplayer.data.smb.SourceProblem
import com.mcj130101.randplayer.data.smb.unavailableLabel
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.sync.SyncPolicy
import com.mcj130101.randplayer.ui.explorer.ExplorerPaths
import com.mcj130101.randplayer.util.SourceLocation.folderName
import com.mcj130101.randplayer.util.formatDayHeading
import com.mcj130101.randplayer.util.formatTotalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LibraryLogicTest {
    private val root = "smb://nas/media/"

    @Test fun breadcrumbsStartAtTheSource() {
        assertEquals(listOf("NAS"), ExplorerPaths.smb("NAS", root, root).map { it.name })
        val steps = ExplorerPaths.smb("NAS", root, root + "Trips/2024/")
        assertEquals(listOf("NAS", "Trips", "2024"), steps.map { it.name })
        assertEquals(listOf(root, root + "Trips/", root + "Trips/2024/"), steps.map { it.id })
    }

    @Test fun breadcrumbsForPhoneFolders() {
        val steps = ExplorerPaths.document("Movies", "primary:Movies", "primary:Movies/A/B")
        assertEquals(listOf("primary:Movies", "primary:Movies/A", "primary:Movies/A/B"), steps.map { it.id })
        assertEquals("primary:Films", ExplorerPaths.document("Card", "primary:", "primary:Films").last().id)
        // A sibling that merely starts with the same letters isn't inside the source.
        assertEquals(2, ExplorerPaths.document("Movies", "primary:Movies", "primary:Movies2/A").size)
    }

    @Test fun localHosts() {
        assertEquals("192.168.1.5", LocalHosts.hostOf("smb://192.168.1.5:445/share/"))
        listOf("192.168.1.5", "10.0.0.2", "172.16.0.1", "nas", "nas.local").forEach { assertTrue(it, LocalHosts.isLocal(it)) }
        listOf("8.8.8.8", "172.32.0.1", "files.example.com", "").forEach { assertFalse(it, LocalHosts.isLocal(it)) }
    }

    @Test fun folderNames() {
        assertEquals("2024", folderName("Trips/2024"))
        assertEquals("", folderName(""))
        val doc = "content://com.android.externalstorage.documents/tree/primary%3AMovies/document/primary%3AMovies"
        assertEquals("Movies", folderName(doc))
        assertEquals("A B", folderName("$doc%2FA%20B"))
    }

    @Test fun periodicSyncIsNotSkippedForRunningSlightlyEarly() {
        val hour = 3_600_000L
        val source = VideoSourceEntity("1", "s", SourceType.LOCAL, "x", null, true, true, 0, 100 * hour, SyncStatus.IDLE, null)
        val settings = AppSettings(syncIntervalHours = 6)
        assertTrue(SyncPolicy().shouldSync(source, settings, now = 106 * hour - 120_000))
        assertFalse(SyncPolicy().shouldSync(source, settings, now = 104 * hour))
        assertFalse(SyncPolicy().shouldSync(source.copy(enabled = false), settings, now = 200 * hour))
    }

    @Test fun labelsForSourcesThatCannotPlay() {
        val ok = VideoSourceEntity("1", "s", SourceType.SMB, "nas/x", null, true, true, 0, null, SyncStatus.IDLE, null)
        assertEquals(null, ok.unavailableLabel())
        assertEquals(null, ok.copy(lastSyncStatus = SyncStatus.SYNCING).unavailableLabel())
        assertEquals("Offline", ok.copy(lastSyncStatus = SyncStatus.OFFLINE, lastSyncError = "timeout").unavailableLabel())
        assertEquals("Sign in", ok.copy(lastSyncStatus = SyncStatus.ERROR, lastSyncError = SourceProblem.SIGN_IN.code).unavailableLabel())
        assertEquals("Source off", ok.copy(enabled = false, lastSyncStatus = SyncStatus.OFFLINE).unavailableLabel())
    }

    @Test fun dayHeadingsAndTotals() {
        val today = LocalDate.of(2026, 12, 24)
        assertEquals("Today", formatDayHeading(today, today))
        assertEquals("Yesterday", formatDayHeading(today.minusDays(1), today))
        assertTrue(formatDayHeading(today.minusYears(1), today).endsWith("2025"))
        assertEquals("45 min", formatTotalTime(45 * 60_000L))
        assertEquals("3 h 20 min", formatTotalTime(200 * 60_000L))
    }
}
