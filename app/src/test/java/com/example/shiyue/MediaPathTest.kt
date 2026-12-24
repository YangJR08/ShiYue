package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class MediaPathTest {
    @Test fun directPaths() {
        assertNull(pathIssue(listOf("external", "images", "media", "1"), false))
        assertNull(pathIssue(listOf("external_primary", "file", "2"), true))
    }
    @Test fun neverTreatPickerAsLocal() {
        assertNotNull(pathIssue(listOf("picker", "images", "media", "1"), false))
        assertNotNull(pathIssue(listOf("picker_get_content", "file", "1"), false))
    }
    @Test fun rejectWrongOrIncompleteCollection() {
        assertNotNull(pathIssue(listOf("external", "images", "media", "1"), true))
        assertNotNull(pathIssue(emptyList(), false))
        assertNotNull(pathIssue(listOf("external", "images", "media"), false))
    }
}
