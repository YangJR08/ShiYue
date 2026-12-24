package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class BatchResultTest {
    private val ids=setOf("F","V")
    @Test fun partialCannotFinish() {
        val r=reconcile(ids,Receipt.OK,setOf("F","C"),true)
        assertEquals(setOf("V"),r.unresolved)
        assertEquals(setOf("F"),r.verified)
        assertFalse(r.complete)
    }
    @Test fun unknownRetainsAll() {
        assertEquals(BatchResult(emptySet(),ids,false),reconcile(ids,Receipt.UNKNOWN,ids,true))
    }
    @Test fun cancelledAndFailedDoNotRemoveMarks() {
        for (result in listOf(Receipt.CANCEL,Receipt.FAILED))
            assertEquals(BatchResult(emptySet(),emptySet(),false),reconcile(ids,result,ids,true))
    }
    @Test fun completionRequiresIntent() {
        assertTrue(reconcile(ids,Receipt.OK,ids,true).complete)
        assertFalse(reconcile(ids,Receipt.OK,ids,false).complete)
    }
    private val photo=Media(LocalRow(1,"primary",2,3,40,"image/jpeg",0,0),false,"2025-01-01","a","a",0,"v")
    @Test fun changedGrantOrReplacementInvalidatesReview() {
        val items=listOf(photo)
        assertTrue(unchanged(items,items,4,4))
        assertFalse(unchanged(items,items,4,0))
        assertFalse(unchanged(items,items,3,4))
        assertFalse(unchanged(items,listOf(photo.copy(version="new")),4,4))
    }
    @Test fun reopenOnlyChangedMonths() {
        val count=(0 until 30).count {
            val old=photo.copy(date="%04d-01-01".format(1990+it))
            val now=if(it<12) old.copy(version="new") else old
            hasNewItems(setOf(old.key),listOf(now))
        }
        assertEquals(12,count)
        assertFalse(hasNewItems(setOf(photo.key),emptyList()))
    }
}
