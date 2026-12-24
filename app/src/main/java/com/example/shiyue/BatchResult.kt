package com.example.shiyue

internal data class BatchResult(val verified:Set<String>,val unresolved:Set<String>,val complete:Boolean)

internal fun reconcile(targets:Set<String>, result:Receipt, proof:Set<String>, finish:Boolean):BatchResult {
    val verified = if (result==Receipt.OK) targets.intersect(proof) else emptySet()
    val unresolved = when(result) {
        Receipt.CANCEL, Receipt.FAILED -> emptySet()
        else -> targets - verified
    }
    return BatchResult(verified, unresolved, finish && targets.isNotEmpty() && verified==targets)
}

internal fun unchanged(before:List<Media>,current:List<Media>,originalMask:Int,currentMask:Int) =
    originalMask != 0 && originalMask == currentMask && before == current

internal fun hasNewItems(snapshot:Set<String>,current:List<Media>) =
    current.any { it.key !in snapshot }
