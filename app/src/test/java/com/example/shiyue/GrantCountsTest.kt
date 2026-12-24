package com.example.shiyue

import org.junit.Assert.assertEquals
import org.junit.Test

class GrantCountsTest {
    @Test fun existingPairSurvivesEmptyOrPartialReselection() {
        for (recent in listOf(null, Counts(0,0), Counts(1,0), Counts(0,1), Counts(1,1)))
            assertEquals(PairScope.CURRENT, chooseScope(Counts(1,1), recent))
    }
    @Test fun extraItemsRequireUniqueRecentPair() {
        assertEquals(PairScope.LATEST, chooseScope(Counts(2,3), Counts(1,1)))
        for (recent in listOf(null, Counts(0,0), Counts(1,2), Counts(2,1), Counts(1,0)))
            assertEquals(PairScope.STOP, chooseScope(Counts(2,3), recent))
    }
    @Test fun missingTypeStopsEvenIfRecentCountIsStale() {
        assertEquals(PairScope.STOP, chooseScope(Counts(0,1), Counts(1,1)))
        assertEquals(PairScope.STOP, chooseScope(Counts(1,0), Counts(1,1)))
    }
}
