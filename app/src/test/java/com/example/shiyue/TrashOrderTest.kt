package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class TrashOrderTest {
    private val now=1800000000L
    private val old=Media(LocalRow(4,"external_primary",3,99,10,"image/jpeg",0,1),
        false,"2000-01-01","test","test",0,"v",trashTime(0,now+2592000,now))
    private val newer=old.copy(date="2025-12-24",row=old.row.copy(id=7,modified=87),
        trashTime=trashTime(0,now+2591900,now))
    @Test fun recentRemovalBeatsNewerCapture() {
        assertEquals(old,listOf(newer,old).sortedWith(recentTrashFirst).first())
        assertTrue(old.trashTime!!.estimated)
    }
    @Test fun recordedTimeWinsAndGenerationSeparatesRepeatRemoval() {
        assertEquals(TrashTime(now-7,false),trashTime(now-7,now+100,now))
        assertNotEquals(old.trashToken(),old.trashToken(100))
    }
    @Test fun unknownUsesGenerationNeverCaptureDate() {
        assertNull(trashTime(0,0,now))
        assertNull(trashTime(0,now+2592001,now))
        val a=old.copy(trashTime=null)
        val b=newer.copy(trashTime=null)
        assertEquals(listOf(old,a,b),listOf(b,a,old).sortedWith(recentTrashFirst))
    }
}
