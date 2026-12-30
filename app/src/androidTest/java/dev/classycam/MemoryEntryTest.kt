package dev.classycam

import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

/** Launch the real activity without requesting or changing camera/storage permissions. */
class MemoryEntryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun waitFor(label: String, visibleText: Boolean = false): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 6_000
        do {
            val root = instrumentation.uiAutomation.rootInActiveWindow
            fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                if (node == null) return null
                val value = if (visibleText) node.text else node.contentDescription
                if (value?.toString().equals(label, ignoreCase = true)) return node
                for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
                return null
            }
            find(root)?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Missing UI: $label")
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
