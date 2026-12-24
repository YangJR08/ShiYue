package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class SelectedPairTest {
    @Test fun fullPermissionAlwaysBlocks() {
        for (mask in 0..7) {
            val result = access(mask and 1 != 0, mask and 2 != 0, mask and 4 != 0)
            assertEquals(when (mask) {
                0 -> Access.NONE
                4 -> Access.SELECTED
                else -> Access.FULL
            }, result)
        }
    }

    @Test fun onlyDistinctPhotoAndVideo() {
        val f = LocalRow(1, "external_primary", 2, 3, 123, "image/jpeg", 0, 0)
        val v = f.copy(id = 2, mime = "video/mp4")
        assertTrue(validPair(f, v))
        assertFalse(validPair(f, v.copy(id = 1)))
        assertFalse(validPair(v, f))
        assertFalse(validPair(f, null))
        assertFalse(validPair(null, v))
        assertFalse(validPair(f, v.copy(trashed = 1)))
    }
}
