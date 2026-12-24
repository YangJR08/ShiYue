package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId

class MonthTest {
    @Test fun dates() {
        val zone = ZoneId.of("Asia/Shanghai")
        assertEquals("2024-01-01", dateKey(1704038400000,1,1,zone))
        assertEquals("2023-12-31", dateKey(0,1704038399,1,zone))
        assertEquals("1970-01-01", dateKey(0,0,1,zone))
        assertEquals("日期待核对", dateKey(0,0,0,zone))
    }
    @Test fun candidates() {
        val all=setOf("a","b","c")
        assertEquals(listOf("b"),eligibleMonths(all,setOf("c"),"a"))
        assertEquals(listOf("a"),eligibleMonths(all,setOf("c","b"),"a"))
        assertTrue(eligibleMonths(all,all,"a").isEmpty())
    }
    @Test fun modifiedItemsAreDistinct() {
        val a=Media(LocalRow(1,"x",2,3,100,"image/jpeg",0,0),false,"2024-01-02","x","a",0,"v")
        assertNotEquals(a.key,a.copy(row=a.row.copy(modified=4)).key)
        assertNotEquals(a.key,a.copy(version="new").key)
    }
}
