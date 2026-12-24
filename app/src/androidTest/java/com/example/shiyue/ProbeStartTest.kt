package com.example.shiyue

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

// Only act on our own debug page. Never send clicks to a system dialog.
private fun AccessibilityNodeInfo.findLabel(label: String): AccessibilityNodeInfo? {
    if (text?.toString() == label && isVisibleToUser) return this
    for (i in 0 until childCount) getChild(i)?.findLabel(label)?.let { return it }
    return null
}

internal fun probeNode(label: String): AccessibilityNodeInfo {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val deadline = SystemClock.elapsedRealtime() + 6000
    do {
        instrumentation.waitForIdleSync()
        val root = instrumentation.uiAutomation.rootInActiveWindow
        if (root?.packageName == instrumentation.targetContext.packageName) {
            root.findLabel(label)?.let { return it }
        }
        SystemClock.sleep(80)
    } while (SystemClock.elapsedRealtime() < deadline)
    throw AssertionError("找不到应用控件 $label")
}

internal fun assertMissing(label: String) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val root = checkNotNull(instrumentation.uiAutomation.rootInActiveWindow)
    assertEquals(instrumentation.targetContext.packageName, root.packageName)
    assertNull(root.findLabel(label))
}

internal fun clickProbe(label: String) {
    require(label == "单张回收站测试 · 复查 F" || label == "取消本轮")
    var node = probeNode(label)
    while (!node.isClickable) node = checkNotNull(node.parent)
    assertTrue(node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
}

class ProbeStartTest {
    @Test fun emptyBatchCannotSubmitAfterRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            checkInitialState()
            scenario.recreate()
            checkInitialState()
        }
    }

    private fun checkInitialState() {
        probeNode("P0 · 小米同步验证")
        assertTrue(probeNode("选择照片 F").isEnabled)
        assertMissing("选择视频 V")
        assertMissing("仅将 F 一张交给系统确认")
    }
}
