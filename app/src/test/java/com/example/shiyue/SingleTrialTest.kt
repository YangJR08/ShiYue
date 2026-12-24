package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test

class SingleTrialTest {
    private val f = LocalRow(4, "primary", 2, 3, 100, "image/jpeg", 0, 0)
    private val v = f.copy(id = 8, mime = "video/mp4")
    private val review = PhotoReview(f, v)
    private val outputs = mutableListOf<Long>()

    private fun submit(now: PhotoReview = review, access: Access = Access.SELECTED,
                       confirmed: Boolean = true) {
        singleRequest(review, now, access, confirmed) { outputs.add(it) }
    }

    @Test fun mixedPairOnlySubmitsPhoto() {
        submit()
        assertEquals(listOf(f.id), outputs)
        assertFalse(outputs.contains(v.id))
    }

    @Test fun twoPhotosOrSwappedTypesNeverSubmit() {
        for (invalid in listOf(PhotoReview(f, f.copy(id = 7)), PhotoReview(v, f),
            PhotoReview(v, v), PhotoReview(f, v.copy(trashed = 1)))) {
            assertThrows(IllegalStateException::class.java) {
                singleRequest(invalid, invalid, Access.SELECTED, true) { outputs.add(it) }
            }
        }
        assertTrue(outputs.isEmpty())
    }

    @Test fun changeOfEitherItemBlocksRequest() {
        for (now in listOf(PhotoReview(f.copy(modified = 9), v),
            PhotoReview(f, v.copy(id = 9)), PhotoReview(f.copy(id = 1), v))) {
            assertThrows(IllegalStateException::class.java) { submit(now) }
        }
        assertTrue(outputs.isEmpty())
    }

    @Test fun consentAndPartialAccessRequired() {
        assertThrows(IllegalStateException::class.java) { submit(confirmed = false) }
        for (mode in listOf(Access.NONE, Access.FULL))
            assertThrows(IllegalStateException::class.java) { submit(access = mode) }
        assertTrue(outputs.isEmpty())
    }
}
