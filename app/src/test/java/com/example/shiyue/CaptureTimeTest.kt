package com.example.shiyue

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId

class CaptureTimeTest {
    private val zone=ZoneId.of("Asia/Shanghai")
    private val item=Media(LocalRow(9,"external_primary",1,2,99,"image/jpeg",0,0),
        false,"2025-11-01","camera","camera",0,"v",sortMillis=1761955200000)
    @Test fun movesToOriginalMonthWithoutChangingLegacyIdentity() {
        val corrected=item.corrected(originalMillis("2022:06:02 09:01:02",zone),zone)
        assertEquals("2022-06",corrected.month)
        assertEquals(item.key,corrected.key)
        assertEquals("2022-06",resumeMonth(mapOf(corrected.month to listOf(corrected)),emptySet(),listOf(item.key),"2025-11"))
        assertFalse(unchanged(listOf(item),listOf(corrected),3,3))
    }
    @Test fun movieUtcAndExifTimezoneAgreeAcrossMidnight() {
        val movie=originalMillis("20221231T160001.123Z",zone,true)
        assertNotNull(movie)
        assertEquals("2023-01-01",item.corrected(movie,zone).date)
        assertEquals(movie,originalMillis("2022:12:31 17:00:01",zone,offset="+01:00",fraction="1234"))
    }
    @Test fun invalidMetadataAndOverflowFallBack() {
        for(raw in listOf(null,"","0000:00:00 00:00:00","2023:02:29 00:00:00"))
            assertSame(item,item.corrected(originalMillis(raw,zone),zone))
        assertEquals(9000L,mediaMillis(0,Long.MAX_VALUE,9))
    }
    @Test fun sameDayUsesClockThenStableId() {
        val newer=item.copy(row=item.row.copy(id=1),sortMillis=item.sortMillis+1)
        val tie=item.copy(row=item.row.copy(id=2))
        assertEquals(listOf(newer,item,tie),listOf(tie,item,newer).sortedWith(captureOrder))
    }
    @Test fun keepMillisWhenExifOnlyHasSeconds() {
        val precise=item.copy(sortMillis=item.sortMillis+678)
        assertEquals(precise,precise.corrected(item.sortMillis,zone))
    }
    @Test fun sameNamesAndCaptureTimeAcrossAlbumsRetainEveryRow() {
        val time=originalMillis("2020:08:27 19:07:07",zone)
        val rows=(1L..4L).map { id ->
            item.copy(row=item.row.copy(id=id),album=if(id<=2) "a" else "b")
        }
        val displayed=rows.map { it.corrected(time,zone) }.sortedWith(captureOrder)
        assertEquals(listOf(4L,3L,2L,1L),displayed.map { it.row.id })
        assertEquals(4,displayed.map { it.key }.distinct().size)
        assertEquals(4,displayed.groupBy { it.date }.getValue("2020-08-27").size)
        assertEquals(3,displayed.filterNot { it.key==rows.first().key }.size)
    }
}
