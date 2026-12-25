package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class ResumeMonthTest {
    private fun sample(id:Long,month:String)=Media(LocalRow(id,"external_primary",2,3,10,"image/jpeg",0,0),
        false,"$month-02","test","test",0,"v")
    private val a=sample(1,"2024-01")
    private val b=sample(2,"2025-02")
    private val groups=listOf(a,b).groupBy { it.month }
    private val both=listOf(a.key,b.key)

    @Test fun preferLastOpenEvenWhenAllItsItemsAreMarked() {
        assertEquals(a.month,resumeMonth(groups,emptySet(),both,a.month))
    }
    @Test fun olderInstallsAndUnmarkedMonthsUseMostRecentVisibleMark() {
        assertEquals(b.month,resumeMonth(groups,emptySet(),both,null))
        assertEquals(a.month,resumeMonth(groups,emptySet(),listOf(a.key),b.month))
    }
    @Test fun neverResumeCompletedHiddenOrReplacedMedia() {
        assertEquals(a.month,resumeMonth(groups,setOf(b.month),both,b.month))
        assertNull(resumeMonth(groups-b.month,emptySet(),listOf(b.key),b.month))
        assertNull(resumeMonth(groups,emptySet(),listOf(a.copy(version="changed").key),a.month))
    }
    @Test fun noMarksKeepsRandomSelection() {
        assertNull(resumeMonth(groups,emptySet(),emptyList(),a.month))
    }
}
