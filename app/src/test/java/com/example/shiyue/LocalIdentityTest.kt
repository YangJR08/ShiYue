package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class LocalIdentityTest {
    private val row = LocalRow(1, "external_primary", 4, 5, 120, "image/jpeg", 0, 0)

    @Test fun requiresMatchingIdAndType() {
        assertTrue(row.matches(1, false))
        assertFalse(row.matches(2, false))
        assertFalse(row.matches(1, true))
        assertTrue(row.copy(mime = "video/mp4").matches(1, true))
    }

    @Test fun blocksIncompleteOrUnavailableRecords() {
        listOf(row.copy(volume = ""), row.copy(size = 0), row.copy(added = 0),
            row.copy(modified = 3), row.copy(pending = 1), row.copy(trashed = 1)
        ).forEach { assertFalse(it.matches(1, false)) }
    }

    @Test fun requiresTwoIdenticalReads() {
        assertEquals("两次读取一致", compareRows(row, row.copy()))
        listOf(null, row.copy(volume = "other"), row.copy(modified = 6),
            row.copy(added = 3), row.copy(size = 121), row.copy(id = 2)
        ).forEach { assertNotEquals("两次读取一致", compareRows(row, it)) }
        assertNotEquals("两次读取一致", compareRows(null, null))
    }
}
