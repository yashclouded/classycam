package dev.classycam

import android.Manifest.permission.CAMERA
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Launch the real activity without requesting or changing camera/storage permissions. */
class MemoryEntryTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun waitFor(vararg labels: String, visibleText: Boolean = false): AccessibilityNodeInfo {
        val automation = instrumentation.uiAutomation
        val info = automation.serviceInfo
        if (info.flags and AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS == 0) {
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            automation.serviceInfo = info
        }
        val deadline = SystemClock.uptimeMillis() + 20_000
        do {
            val root = automation.rootInActiveWindow
            // On a fresh device Android's full-screen tutorial covers the app. Never
            // accept arbitrary dialogs (especially permission prompts) on its behalf.
            if (root?.packageName?.toString() == "android" &&
                root.findAccessibilityNodeInfosByViewId("android:id/immersive_cling_title").isNotEmpty()) {
                root.findAccessibilityNodeInfosByViewId("android:id/ok").singleOrNull()
                    ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                if (node == null) return null
                val value = if (visibleText) node.text else node.contentDescription
                val description = value?.toString()
                if (labels.any { description.equals(it, ignoreCase = true) }) return node
                for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
                return null
            }
            find(root)?.let { return it }
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Missing UI: ${labels.joinToString()}")
    }

    // Material buttons may expose their label on a child of the actual click target.
    private fun click(vararg labels: String) {
        var target: AccessibilityNodeInfo? = waitFor(*labels)
        while (target != null && !target.isClickable) target = target.parent
        assertTrue("No clickable control for " + labels.joinToString(),
            target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    @Test fun motionToggleReturnsToStillModeWithoutTakingAPhoto() {
        val context = instrumentation.targetContext
        assumeTrue(context.checkSelfPermission(CAMERA) == PackageManager.PERMISSION_GRANTED)
        assumeTrue(Build.VERSION.SDK_INT >= 29 ||
            context.checkSelfPermission(WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED)
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        try {
            click("Motion photo off")
            // Encoder warmup may end in either readiness or a supported still-only fallback.
            click("Motion photo ready", "Motion photo unavailable", "Motion photo warming")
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
            click("Open memory rolls")
            waitFor("Memory rolls", visibleText = true)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
