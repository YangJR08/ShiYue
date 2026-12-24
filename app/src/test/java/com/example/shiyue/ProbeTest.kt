package com.example.shiyue

import org.junit.Assert.assertEquals
import org.junit.Test

class ProbeTest {
    @Test fun launchFailureOverridesCancellation() = assertEquals(Receipt.FAILED, receipt(0, true))
    @Test fun cancel() = assertEquals(Receipt.CANCEL, receipt(0, false))
    @Test fun unknown() = assertEquals(Receipt.UNKNOWN, receipt(5, false))
    @Test fun systemOnly() = assertEquals(Receipt.OK, receipt(-1, false))
}
