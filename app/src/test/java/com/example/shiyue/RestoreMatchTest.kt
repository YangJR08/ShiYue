package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class RestoreMatchTest {
    private val original=Media(LocalRow(10,"external_primary",2,3,256,"image/jpeg",0,1),
        false,"2026-12-01","test","test",0,"volume1")
    private val restored=original.copy(row=original.row.copy(trashed=0,modified=4))
    @Test fun matchRequiresReturnToActiveLibrary() {
        assertTrue(restoredMatch(original,restored))
        assertFalse(restoredMatch(original,original))
        assertFalse(restoredMatch(original,restored.copy(row=restored.row.copy(pending=1))))
    }
    @Test fun differentIdentityCannotConfirmRestore() {
        assertFalse(restoredMatch(original,restored.copy(version="other")))
        assertFalse(restoredMatch(original,restored.copy(row=restored.row.copy(added=3))))
        assertFalse(restoredMatch(original,restored.copy(row=restored.row.copy(id=11))))
    }
}
