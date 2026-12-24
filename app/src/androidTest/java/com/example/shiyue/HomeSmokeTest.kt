package com.example.shiyue

import android.os.Build
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class HomeSmokeTest {
    @Test fun launchAndRotateWithoutSubmitting() {
        assumeTrue(Build.MODEL.contains("sdk", ignoreCase=true) || Build.HARDWARE.startsWith("ranchu"))
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
            repeat(2) { i ->
                if (i==1) scenario.recreate()
                if (ctx.scopeMask()==0) probeNode("选择访问范围") else probeNode("换一月")
                assertMissing("返回复查")
            }
        }
    }
}
