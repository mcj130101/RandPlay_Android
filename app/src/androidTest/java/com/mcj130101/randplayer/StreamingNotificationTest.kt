package com.mcj130101.randplayer

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.domain.model.PlayerSelectionMode
import com.mcj130101.randplayer.playback.PlaybackSource
import com.mcj130101.randplayer.playback.PrepareResult
import com.mcj130101.randplayer.ui.settings.SettingsViewModel
import com.mcj130101.randplayer.util.Notifications
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * A network video going to another player app. The question is asked once per install, so run each test on its own,
 * after `adb shell pm clear com.mcj130101.randplayer`; without that they skip themselves.
 *
 * Works from outside, through the accessibility tree: Compose's test rule holds back the app's frames while other
 * windows (Android's prompt, the player chooser) are in front.
 */
class StreamingNotificationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val question = context.getString(R.string.notif_reason_title)
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var activity: MainActivity

    @Before fun freshInstall() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        assumeTrue(!allowed())
        scenario = ActivityScenario.launch(MainActivity::class.java)
        lateinit var settings: SettingsViewModel
        scenario.onActivity {
            activity = it
            settings = ViewModelProvider(it)[SettingsViewModel::class.java]
            settings.setPlayerSelectionMode(PlayerSelectionMode.ASK_EVERY_TIME)
        }
        assertTrue("Setting saved", waitFor { settings.settings.value.playerSelectionMode == PlayerSelectionMode.ASK_EVERY_TIME })
        assumeTrue(!settings.settings.value.notificationsAsked)
        SystemClock.sleep(1_500)   // the screen decides with the settings it last drew
    }

    @After fun close() { if (::scenario.isInitialized) scenario.close() }

    @Test fun continueLeadsToAndroidsPromptAndShowsTheNotification() {
        playNetworkVideo()
        assertTrue("Question", waitFor { shows(question) })
        assertTrue("Continue", waitFor { tap(context.getString(R.string.notif_reason_continue)) })
        assertTrue("Android's prompt", waitFor { allowButton()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true })
        assertTrue("Streaming notification", waitFor { notifications.activeNotifications.any { it.id == Notifications.ID_STREAMING } })
    }

    @Test fun notNowStillPlaysAndIsNotAskedAgain() {
        playNetworkVideo()
        assertTrue("Question", waitFor { shows(question) })
        assertTrue("Not now", waitFor { tap(context.getString(R.string.notif_reason_skip)) })
        assertTrue("Player chooser opens", waitFor { chooserOpen() })
        SystemClock.sleep(1_000)
        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        assertTrue("Back in the app, question gone", waitFor { activity.hasWindowFocus() && !shows(question) })
        playNetworkVideo()
        assertTrue("Player chooser opens again", waitFor { chooserOpen() })
        assertTrue("No second question", !shows(question))
        assertEquals(false, allowed())
    }

    private fun root(): AccessibilityNodeInfo? = instrumentation.uiAutomation.rootInActiveWindow

    /** Walks the tree itself, as Compose doesn't answer Android's own search by text. */
    private fun find(text: String, node: AccessibilityNodeInfo? = root()): AccessibilityNodeInfo? {
        if (node == null || node.text?.toString() == text) return node
        return (0 until node.childCount).firstNotNullOfOrNull { i -> node.getChild(i)?.let { find(text, it) } }
    }

    private fun shows(text: String) = find(text) != null

    private fun tap(text: String): Boolean {
        var node = find(text)
        while (node != null && !node.isClickable) node = node.parent
        return node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun chooserOpen() = root()?.packageName?.toString().let { it != null && it != context.packageName }

    private fun allowButton(): AccessibilityNodeInfo? =
        root()?.findAccessibilityNodeInfosByViewId("com.android.permissioncontroller:id/permission_allow_button")?.firstOrNull()

    private fun allowed() = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun waitFor(condition: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return true
            SystemClock.sleep(200)
        }
        return false
    }

    /** Hands over a prepared video the way PlaybackManager does; the file itself is never opened. */
    private fun playNetworkVideo() {
        val source = VideoSourceEntity("test", "Test", SourceType.SMB, "127.0.0.1/none", null, true, true, 0, null, SyncStatus.IDLE, null)
        val video = VideoEntity("smb://127.0.0.1/none/clip.mp4", "test", "smb://127.0.0.1/none/clip.mp4", "clip.mp4", "", "mp4",
            1, null, null, false, false, 0, null, 0)
        instrumentation.runOnMainSync { activity.playbackManager.dispatch(PrepareResult.Ready(PlaybackSource.Smb(video, video.id, source))) }
    }
}
