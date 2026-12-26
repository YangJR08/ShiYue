package com.example.shiyue

import org.junit.Assert.assertEquals
import org.junit.Test

class OverviewPositionTest {
    private val years = listOf(listOf("2026-12", "2026-01"), listOf("2025-11", "2025-08"))

    @Test fun countsYearHeadingsAndSkipsMissingMonths() {
        assertEquals(5, overviewStartIndex(years, "2025-08"))
        assertEquals(3, overviewStartIndex(years, "2025-11"))
        assertEquals(0, overviewStartIndex(years, "2026-12"))
    }

    @Test fun missingMonthFallsBackToTop() {
        assertEquals(0, overviewStartIndex(years, "2024-01"))
        assertEquals(0, overviewStartIndex(emptyList(), ""))
    }
}
