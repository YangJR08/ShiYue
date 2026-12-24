package com.example.shiyue

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class SelectionReviewTest {
    private val f = LocalRow(1, "primary", 2, 3, 123, "image/jpeg", 0, 0)
    private val v = f.copy(id = 2, mime = "video/mp4")
    private var reads = 0
    private var previews = 0
    private var permission = Access.SELECTED

    private fun review(after: List<LocalRow?> = listOf(f, v), revoke: Boolean = false) =
        runBlocking {
            reviewSelection(
                permission = { permission },
                read = { if (++reads == 1) listOf(f, v) else after },
                identity = { it },
                preview = {
                    previews++
                    if (revoke) permission = Access.NONE
                    it
                }
            )
        }

    @Test fun stablePairRequiresTwoReads() {
        assertEquals(listOf(f, v), review())
        assertEquals(2, reads)
        assertEquals(2, previews)
    }

    @Test fun noReadWithoutPartialAccess() {
        for (mode in listOf(Access.NONE, Access.FULL)) {
            permission = mode
            assertThrows(SecurityException::class.java) { review() }
        }
        assertEquals(0, reads)
        assertEquals(0, previews)
    }

    @Test fun revokedBetweenPreviewsStopsImmediately() {
        assertThrows(SecurityException::class.java) { review(revoke = true) }
        assertEquals(1, previews)
        assertEquals(1, reads)
    }

    @Test fun changedSelectionNeverReturnsPreviewsOrRetries() {
        for (after in listOf(listOf(f), listOf(f, null), listOf(f, v, f),
            listOf(f.copy(modified = 4), v), listOf(f, v.copy(id = 7)), listOf(v, f))) {
            reads = 0
            assertThrows(IllegalStateException::class.java) { review(after) }
            assertEquals(2, reads)
        }
    }

    @Test fun cancellationDuringFirstPreviewSkipsVideoAndRecheck() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                reviewSelection(
                    permission = { Access.SELECTED },
                    read = { reads++; listOf(f, v) },
                    identity = { it },
                    preview = {
                        previews++
                        cancel()
                        it
                    }
                )
            }
        }
        assertEquals(1, previews)
        assertEquals(1, reads)
    }

    @Test fun lossOfPermissionDuringFinalReadDiscardsBothPreviews() {
        assertThrows(SecurityException::class.java) {
            runBlocking {
                reviewSelection(
                    permission = { permission },
                    read = {
                        if (++reads == 2) permission = Access.NONE
                        listOf(f, v)
                    },
                    identity = { it },
                    preview = { previews++; it }
                )
            }
        }
        assertEquals(2, reads)
        assertEquals(2, previews)
    }

    @Test fun invalidInitialBatchNeverDecodesAnything() {
        for (items in listOf(listOf(f), listOf(f, v, f), listOf(v, f), listOf(f, v.copy(pending = 1)))) {
            assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    reviewSelection(
                        permission = { Access.SELECTED },
                        read = { items },
                        identity = { it },
                        preview = { previews++; it }
                    )
                }
            }
        }
        assertEquals(0, previews)
    }
}
