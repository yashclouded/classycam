package dev.classycam

import android.Manifest.permission.CAMERA
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Launch the real activity without requesting or changing camera/storage permissions. */
class MemoryEntryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun waitFor(label: String, visibleText: Boolean = false, prefix: Boolean = false): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 6_000
        do {
            val root = instrumentation.uiAutomation.rootInActiveWindow
            fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                if (node == null) return null
                val value = if (visibleText) node.text else node.contentDescription
                val description = value?.toString()
                if (if (prefix) description?.startsWith(label, ignoreCase = true) == true
                    else description.equals(label, ignoreCase = true)) return node
                for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
                return null
            }
            find(root)?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Missing UI: $label")
    }

    @Test fun motionToggleReturnsToStillModeWithoutTakingAPhoto() {
        val context = instrumentation.targetContext
        assumeTrue(context.checkSelfPermission(CAMERA) == PackageManager.PERMISSION_GRANTED)
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        try {
            assertTrue(waitFor("Motion photo off").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            // Encoder warmup may end in either readiness or a supported still-only fallback.
            val deadline = SystemClock.uptimeMillis() + 6_000
            var enabled: AccessibilityNodeInfo
            do {
                enabled = waitFor("Motion photo ", prefix = true)
                if (enabled.contentDescription?.toString() != "Motion photo off") break
                SystemClock.sleep(50)
            } while (SystemClock.uptimeMillis() < deadline)
            assertTrue(enabled.contentDescription?.toString() in setOf(
                "Motion photo ready", "Motion photo unavailable", "Motion photo warming"))
            assertTrue(enabled.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            waitFor("Motion photo off")
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test fun memoryRollsOpenFromTheLaunchScreenWithoutRequestingPermission() {
        val context = instrumentation.targetContext
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        try {
            assertTrue(waitFor("Open memory rolls").performAction(AccessibilityNodeInfo.ACTION_CLICK))
            waitFor("Memory rolls", visibleText = true)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
