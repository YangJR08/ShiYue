package com.example.shiyue

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    @Test fun upAdvancesAndDownGoesBack() {
        assertEquals(4, swipeIndex(3, 7, -220f))
        assertEquals(2, swipeIndex(3, 7, 220f))
        assertEquals(3, swipeIndex(3, 7, 0f))
    }
    @Test fun boundariesDoNotWrap() {
        assertEquals(0, swipeIndex(0, 7, 200f))
        assertEquals(6, swipeIndex(6, 7, -200f))
        assertEquals(0, swipeIndex(0, 1, -200f))
    }
    @Test fun gridRestoresHeaderAndFallsBackNearRemovedRow() {
        val keys=listOf("day","a","b","c","d","e","f")
        assertEquals(0, gridIndex(keys,"day",5))
        assertEquals(5, gridIndex(keys,"e",1))
        assertEquals(5, gridIndex(keys,"removed",5))
        assertEquals(6, gridIndex(keys,"removed",20))
    }

    @Test fun pixelRoundTrip() {
        val map=RowMap(listOf(5,1,8),40,100,2)
        assertEquals(42,map.offset(1,0))
        assertEquals(143,map.offset(1,101))
        assertEquals(144,map.offset(5,0))
        assertEquals(246,map.offset(6,0))
        for(pixel in 0 until map.height) {
            val (index,within)=map.target(pixel)
            assertEquals(pixel,map.offset(index,within))
        }
    }
}
