package com.example.shiyue

import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

@SdkSuppress(minSdkVersion = 35)
class ReadOnlyPairDiagnostic {
    // Only run with an explicit opt-in on a device with dedicated samples.
    @Test fun checkGrantedPairOnly() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("probeSelectedPair") == "yes")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (context.currentAccess() != Access.SELECTED) error("DIAG_PERMISSION")
        val page = try {
            runBlocking { TrashProbe(context).review() }
        } catch (_: SecurityException) {
            error("DIAG_ACCESS")
        } catch (_: IllegalArgumentException) {
            error("DIAG_COUNT_OR_TYPE")
        } catch (_: IllegalStateException) {
            error("DIAG_IDENTITY")
        } catch (_: Exception) {
            error("DIAG_PREVIEW")
        }
        check(page.previews.size == 2 && page.previews[1].video) { "DIAG_PAIR" }
    }
}
