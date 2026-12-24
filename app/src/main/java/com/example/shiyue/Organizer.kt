package com.example.shiyue

import android.app.Application
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*

internal class Organizer(app: Application): AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("months_v1",0)
    private val library = Library(app)
    var mask by mutableIntStateOf(0)
    var all by mutableStateOf(emptyList<Media>())
    var groups by mutableStateOf(emptyMap<String,List<Media>>())
    var month by mutableStateOf("")
    var marks by mutableStateOf(prefs.getString("marks","").orEmpty().split('|').filter { it.isNotEmpty() })
    var excluded by mutableStateOf(prefs.getStringSet("excluded",emptySet()).orEmpty().toSet())
    var videos by mutableStateOf(prefs.getBoolean("videos",true))
    var done by mutableStateOf(prefs.getStringSet("done",emptySet()).orEmpty().toSet())
    var fresh by mutableStateOf(prefs.getStringSet("fresh",emptySet()).orEmpty().toSet())
    var started by mutableStateOf(prefs.getStringSet("started",emptySet()).orEmpty().toSet())
    var pending by mutableStateOf(prefs.getStringSet("pending",emptySet()).orEmpty().toSet())
    var busy by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var message by mutableStateOf("")
    var page by mutableStateOf("grid")
    var focus by mutableStateOf("")
    var gridKey = ""
        private set
    var gridPosition = 0
        private set
    var offset = 0
        private set
    var batch: List<Media> = emptyList()
    private var finishing = false

    private var deferredRefresh = false
    private fun save() {
        prefs.edit().putString("marks",marks.joinToString("|")).putStringSet("excluded",excluded)
            .putBoolean("videos",videos).putStringSet("done",done).putStringSet("fresh",fresh)
            .putStringSet("started",started).putStringSet("pending",pending).apply()
    }
    fun saveGrid(id: String, index: Int, dy: Int) {
        if (month.isEmpty()) return
        gridKey = id
        gridPosition = index
        offset = dy
        prefs.edit().putString("anchor$month",id).putInt("gridIndex$month",index).putInt("offset$month",dy).apply()
    }
    fun open(key: String) {
        month = key
        focus = ""
        gridPosition = prefs.getInt("gridIndex$key",0)
        gridKey = prefs.getString("anchor$key","").orEmpty()
        offset = prefs.getInt("offset$key",0)
        page = "grid"
        if (key.isNotEmpty() && key !in done) started = started + key
        save()
    }
    fun random() {
        val next = eligibleMonths(groups.keys,done,month).randomOrNull().orEmpty()
        if (month == next && next.isNotEmpty()) message = "仅剩这一个未完成月份"
        open(next)
    }
    fun reopen() {
        done = done - month
        fresh = fresh - month
        open(month)
    }
    private fun regroup() {
        groups = all.filter { it.album !in excluded && (videos || !it.video) }.groupBy { it.month }
        val existing = if (completeScope(mask)) all.mapTo(hashSetOf()) { it.key } else null
        for (m in done) {
            val old = prefs.getStringSet("base$m",emptySet()).orEmpty()
            if (hasNewItems(old, groups[m].orEmpty())) {
                done = done - m
                fresh = fresh + m
            } else if (existing != null) {
                val base = old.intersect(existing)
                if (base.size != old.size) prefs.edit().putStringSet("base$m",base).apply()
            }
        }
        save()
    }
    fun configure(hidden: Set<String>, includeVideo: Boolean) {
        val lost = all.filter { it.album in hidden || (!includeVideo && it.video) }.mapTo(hashSetOf()){it.key}
        val n = marks.size
        marks = marks.filterNot { it in lost }
        excluded = hidden
        videos = includeVideo
        regroup()
        for (m in done) {
            val old = prefs.getStringSet("base$m",emptySet()).orEmpty()
            prefs.edit().putStringSet("base$m",old - lost).apply()
        }
        message = "范围已更新，取消了 ${n-marks.size} 个标记"
        if (month !in groups) month = ""
    }
    fun refresh() {
        if (busy) { deferredRefresh = true; return }
        deferredRefresh = false
        val app = getApplication<Application>()
        mask = app.scopeMask()
        if (mask == 0) {
            all = emptyList(); groups = emptyMap(); page = "grid"; return
        }
        busy = true
        failed = false
        viewModelScope.launch {
            try {
                all = withContext(Dispatchers.IO) { library.scan(mask) }
                regroup()
                if (month !in groups && page == "grid") random()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true; all = emptyList(); groups = emptyMap() }
            finally {
                busy = false
                if (deferredRefresh) refresh()
            }
        }
    }
    fun mark(items: List<Media>) {
        if (busy || month in done || pending.isNotEmpty()) return
        val allowed = groups[month].orEmpty().toHashSet()
        if (items.any { it !in allowed }) return
        marks = (marks + items.map { it.key }).distinct()
        fresh = fresh - month
        save()
    }
    fun unmark(id: String) { marks = marks - id; save() }
    fun undo() {
        val ids = groups[month].orEmpty().mapTo(hashSetOf()) { it.key }
        marks.lastOrNull { it in ids }?.let { unmark(it); focus = it }
    }
    private fun complete(items: List<Media>) {
        done = done + month
        fresh = fresh - month
        prefs.edit().putStringSet("base$month",items.mapTo(hashSetOf()){it.key})
            .putStringSet("done",done).putStringSet("fresh",fresh).apply()
        random()
    }
    fun submit(targets: List<Media>, finish: Boolean, launch: (IntentSenderRequest)->Unit) {
        if (busy || pending.isNotEmpty() || month in done || month.isBlank()) return
        val original = groups[month].orEmpty()
        if (original.isEmpty()) { message = "月份内容已变化，请重新选择"; return }
        val marked = marks.toHashSet()
        if (original.filter { it.key in marked } != targets) { message = "清单有变化，请重新复查"; return }
        busy = true
        val expected = mask
        viewModelScope.launch {
            try {
                val request = withContext(Dispatchers.IO) {
                    val current = library.scan(expected).filter { it.month==month && it.album !in excluded && (videos || !it.video) }
                    check(unchanged(original,current,expected,getApplication<Application>().scopeMask()))
                    if (targets.isEmpty()) null else library.prepare(targets,expected)
                }
                check(!deferredRefresh && getApplication<Application>().scopeMask()==expected)
                if (request == null) {
                    if (finish) complete(original)
                    busy = false
                } else {
                    batch = targets
                    finishing = finish
                    pending = targets.mapTo(hashSetOf()){it.key}
                    check(withContext(Dispatchers.IO) { prefs.edit().putStringSet("pending",pending).commit() })
                    check(!deferredRefresh && getApplication<Application>().scopeMask()==expected)
                    launch(request)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                batch = emptyList()
                busy = false
                message = if (pending.isEmpty()) "范围、权限或内容变化，请刷新后复查" else "请求状态未知，请人工核对"
                refresh()
            }
        }
    }
    fun settle(result: Receipt) {
        val items = batch
        batch = emptyList()
        if (items.isEmpty()) { message = "请人工核对上次请求"; return }
        viewModelScope.launch {
            val ok = if (result==Receipt.OK) withContext(Dispatchers.IO) {
                items.filter { library.trashed(it) }.mapTo(hashSetOf()){it.key}
            } else emptySet()
            val outcome = reconcile(pending,result,ok,finishing)
            marks = marks.filterNot { it in outcome.verified }
            pending = outcome.unresolved
            save()
            message = if (result==Receipt.OK) "本机已核实 ${ok.size} 项，待核对 ${pending.size} 项" else result.label
            if (ok.size==items.size) {
                page = "grid"
                if (outcome.complete) complete(groups[month].orEmpty().filterNot { it.key in ok })
            }
            busy = false
            refresh()
        }
    }
    fun acknowledge() {
        if (busy) return
        marks = marks.filterNot { it in pending }
        pending = emptySet()
        save()
        refresh()
    }
}
