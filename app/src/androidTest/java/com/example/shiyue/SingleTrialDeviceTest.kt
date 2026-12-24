package com.example.shiyue

import android.content.Context
import android.content.ContextWrapper
import androidx.test.filters.SdkSuppress
import org.junit.Assert.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.UUID

@SdkSuppress(minSdkVersion = 35)
class SingleTrialDeviceTest {
    @Test fun enterAndCancelWithoutLaunchingPermissionsOrMedia() {
        ActivityScenario.launch(MainActivity::class.java).use {
            clickProbe("单张回收站测试 · 复查 F")
            probeNode("取消本轮")
            probeNode("只读核对照片 F 和视频 V")
            assertMissing("只读核对两张照片")
            assertMissing("仅将 F 一张交给系统确认")
            clickProbe("取消本轮")
            probeNode("已退出单张测试，未自动重试")
        }
    }

    @Test fun interruptedRequestStaysLockedAndDuplicateCallbackCannotChangeResult() {
        val name = "instrumented_" + UUID.randomUUID()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val isolated = object : ContextWrapper(app) {
            override fun getSharedPreferences(key: String, mode: Int) =
                app.getSharedPreferences(name, Context.MODE_PRIVATE)
        }
        try {
            val trial = OneTrial(isolated)
            assertTrue(trial.reserve())
            val reopened = OneTrial(isolated)
            assertEquals(Receipt.UNKNOWN, reopened.result())
            assertFalse(reopened.reserve())
            reopened.finish(Receipt.CANCEL)
            reopened.finish(Receipt.OK)
            assertEquals(Receipt.CANCEL, trial.result())
            assertFalse(trial.reserve())
        } finally {
            app.deleteSharedPreferences(name)
        }
    }
}
