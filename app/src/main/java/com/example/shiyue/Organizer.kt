package com.example.shiyue

import android.app.Application
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*

// Resolve only against the current authorized snapshot. Never infer identity from a month suffix.
internal fun resumeMonth(groups:Map<String,List<Media>>,done:Set<String>,marks:List<String>,last:String?):String? {
    if(marks.isEmpty()) return null
    val order=marks.withIndex().associate { it.value to it.index }
    var latest=-1
    var candidate:String?=null
    for((key,items) in groups) {
        if(key in done) continue
        for(item in items) {
            val rank=order[item.key] ?: continue
            if(key==last) return key
            if(rank>latest) {
                latest=rank
                candidate=key
            }
        }
    }
    return candidate
}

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
        if(key.isNotBlank() && key !in done) prefs.edit().putString("lastMonth",key).apply()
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
    var refreshing by mutableStateOf(false)
        private set
    var restoring by mutableStateOf(false)
        private set
    private var restoreTarget:Media?=null

    suspend fun loadTrash(expected:Int)=withContext(Dispatchers.IO) { library.scan(expected,trashOnly=true) }

    fun restore(item:Media, launch:(IntentSenderRequest)->Unit) {
        if(busy || pending.isNotEmpty() || page!="trash") return
        val expected=mask
        restoring=true
        busy=true
        viewModelScope.launch {
            try {
                val request=withContext(Dispatchers.IO) { library.prepareRestore(item,expected) }
                check(!deferredRefresh && getApplication<Application>().scopeMask()==expected)
                restoreTarget=item
                launch(request)
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) {
                restoreTarget=null
                restoring=false
                busy=false
                message="无法恢复，请在系统相册的回收站核对"
                refresh()
            }
        }
    }

    fun restoreResult(result:Receipt) {
        val target=restoreTarget
        restoreTarget=null
        if(target==null) { message="请在系统相册核对恢复结果"; return }
        restoring=false
        busy=false
        if(result==Receipt.OK) refresh(restored=target)
        else {
            message=if(result==Receipt.CANCEL) "已取消恢复" else "请在系统相册核对恢复结果"
            refresh()
        }
    }

    var dateStatus by mutableStateOf("首次读取拍摄时间可能需要几分钟")
        private set
    private var indexing:Job?=null

    private fun updateDates(items:List<Media>,expected:Int) {
        indexing=viewModelScope.launch {
            try {
                val changes=withContext(Dispatchers.IO) {
                    library.index.build(items,expected) { count ->
                        dateStatus="正在核对拍摄时间 · $count / ${items.size}"
                    }
                }
                dateStatus=if(changes>0) "已校正 $changes 项日期，点此刷新月份" else "已核对拍摄时间，点此刷新"
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { dateStatus="核对中断，点此重新加载" }
        }
    }

    var warmResume by mutableStateOf(false)
        private set

    fun refresh(manual:Boolean=false,restored:Media?=null,resuming:Boolean=false) {
        if (busy) { deferredRefresh = true; return }
        indexing?.cancel()
        deferredRefresh = false
        val app = getApplication<Application>()
        val previous=mask
        mask = app.scopeMask()
        // Partial grants may change their visible set without changing the permission bits.
        warmResume=resuming && previous==mask && completeScope(mask) && !failed && all.isNotEmpty()
        refreshing=warmResume || (manual && previous==mask && mask!=0)
        if (mask == 0) {
            all = emptyList(); groups = emptyMap(); page = "grid"; return
        }
        busy = true
        failed = false
        viewModelScope.launch {
            try {
                val oldJob=indexing
                all = withContext(Dispatchers.IO) {
                    oldJob?.join()
                    library.index.load(java.time.ZoneId.systemDefault())
                    library.scan(mask)
                }
                updateDates(all,mask)
                regroup()
                if (month !in groups && page == "settings") month=""
                if (month !in groups && page == "grid") {
                    val resume=resumeMonth(groups,done,marks,prefs.getString("lastMonth",null))
                    if(resume!=null) open(resume) else random()
                }
                if(restored!=null) message=if(all.any { restoredMatch(restored,it) }) "已恢复到本机相册" else "请在系统相册核对恢复结果"
                else if(manual) message="照片和视频已刷新"
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true; all = emptyList(); groups = emptyMap() }
            finally {
                busy = false
                refreshing=false
                warmResume=false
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
                library.confirmedTrash(items)
            } else emptySet()
            val outcome = reconcile(pending,result,ok,finishing)
            marks = marks.filterNot { it in outcome.verified }
            pending = outcome.unresolved
            save()
            message = when {
                result==Receipt.CANCEL -> "已取消删除，待删除清单已保留"
                result!=Receipt.OK -> result.label
                pending.isEmpty() -> "${ok.size} 项已移入本机回收站"
                else -> "已移入本机回收站 ${ok.size} 项，另有 ${pending.size} 项需要核对"
            }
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
