package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class PreviewReaderTest {
    @Test fun acceptsMatchingTypes() {
        assertTrue(acceptsType("image/heic", false))
        assertTrue(acceptsType("video/mp4", true))
    }

    @Test fun rejectsMissingOrMismatchedTypes() {
        assertFalse(acceptsType(null, false))
        assertFalse(acceptsType("video/mp4", false))
        assertFalse(acceptsType("image/jpeg", true))
    }
}
