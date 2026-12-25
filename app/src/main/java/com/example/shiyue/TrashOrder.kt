package com.example.shiyue

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val DEFAULT_RETENTION=30L*86400
private val trashFormat=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

internal data class TrashTime(val seconds:Long,val estimated:Boolean) {
    fun label(zone:ZoneId=ZoneId.systemDefault()):String {
        val time=trashFormat.format(Instant.ofEpochSecond(seconds).atZone(zone))
        return if(estimated) "约 $time 移入" else "$time 移入"
    }
}

internal fun trashTime(recorded:Long,expires:Long,now:Long):TrashTime? {
    if(recorded in 1..now) return TrashTime(recorded,false)
    // Expiry is not a deletion timestamp. Reject estimates outside the past.
    if(expires<=DEFAULT_RETENTION || expires-DEFAULT_RETENTION>now) return null
    return TrashTime(expires-DEFAULT_RETENTION,true)
}

// Use the post-trash generation so a restore followed by another deletion cannot reuse an old time.
internal fun Media.trashToken(generation:Long=row.modified)=
    listOf(version,row.volume,row.id,row.added,generation,video).joinToString(":")

internal val recentTrashFirst=compareByDescending<Media> { it.trashTime?.seconds ?: 0L }
    .thenBy { it.row.volume }.thenByDescending { it.row.modified }.thenBy { it.key }
