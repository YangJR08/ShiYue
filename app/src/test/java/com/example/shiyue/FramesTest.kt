package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class FramesTest {
    @Test fun onlyPreloadNearbyItems() {
        assertEquals(listOf(3,1,4,0),adjacent(2,100))
        assertEquals(listOf(1,2),adjacent(0,3))
        assertEquals(listOf(1,0),adjacent(2,3))
        assertTrue(adjacent(0,1).isEmpty())
    }
    @Test fun limitDecodedSize() {
        for (edge in listOf(32,2560,2561,4096,9000)) {
            val sample=decodeSample(edge,2560)
            assertTrue(sample>=1 && edge/sample<=2560)
        }
    }
}
