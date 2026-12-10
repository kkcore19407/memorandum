package com.memorandum.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.memorandum.app.R
import com.memorandum.app.data.MemoEntity
import com.memorandum.app.data.MemoRepository
import com.memorandum.app.data.MemoSort
import com.memorandum.app.data.UserPreferences
import com.memorandum.app.data.SortMode
import com.memorandum.app.data.ThemeMode
import com.memorandum.app.reminder.NotificationHelper
import com.memorandum.app.reminder.ReminderScheduler
import com.memorandum.app.util.TimeFormats
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 一条事项的展示状态。 */
data class MemoItemUi(
    val memo: MemoEntity,
    val timeLabel: String,
    val overdue: Boolean
)

/** 主界面状态。 */
data class MemoUiState(
    /** 主界面列表：未完成的 + 已完成但还没回收的 */
    val items: List<MemoItemUi> = emptyList(),
    /** 主界面上未完成的条数 */
    val undoneCount: Int = 0,
    /** 主界面上已完成但还没回收的条数（右上角 ✓ 的角标） */
    val doneCount: Int = 0,
    /** 过往记录条数（右上角 ▤ 的角标） */
    val archivedCount: Int = 0,
    /** 回收站条数（右上角 ⋯ 的角标） */
    val deletedCount: Int = 0,
    val sortMode: SortMode = SortMode.NONE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val use24Hour: Boolean = true,
    val showDone: Boolean = false,
    val reminderEnabled: Boolean = true,
    val fullScreenReminder: Boolean = true,
    val loaded: Boolean = false
)


/**
 * 主界面 ViewModel：负责列表数据、排序、增删改，并与提醒调度联动。
 * 构造函数只有 [Application] 一个参数，进程重建后可自动恢复，无需额外工厂。
 */
class MemoViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MemoRepository.get(application)
    private val settings = UserPreferences.get(application)
    private val app = application

    val uiState: StateFlow<MemoUiState> = combine(
        repo.memos,
        settings.sortMode,
        settings.themeMode,
        settings.use24Hour,
        settings.showDone,
        settings.reminderEnabled,
        settings.fullScreenReminder
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val raw = values[0] as List<MemoEntity>
        val sortMode = values[1] as SortMode
        val themeMode = values[2] as ThemeMode
        val use24 = values[3] as Boolean
        val showDone = values[4] as Boolean
        val reminder = values[5] as Boolean
        val fullScreen = values[6] as Boolean
        val now = System.currentTimeMillis()
        // 主界面：未完成的 + 已完成但还没回收的（已回收、已删除的不在这里）
        val sorted = MemoSort.sort(raw, sortMode)
        MemoUiState(
            items = sorted.map { memo ->
                MemoItemUi(
                    memo = memo,
                    timeLabel = TimeFormats.listLabel(app, memo.timeAt, use24),
                    overdue = !memo.done && memo.timeAt in 1..now
                )
            },
            undoneCount = raw.count { it.onMain && !it.done },
            doneCount = raw.count { it.doneOnMain },
            archivedCount = raw.count { it.archived && !it.deleted },
            deletedCount = raw.count { it.deleted },
            sortMode = sortMode,
            themeMode = themeMode,
            use24Hour = use24,
            showDone = showDone,
            reminderEnabled = reminder,
            fullScreenReminder = fullScreen,
            loaded = true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MemoUiState())

    // ---------- 过往记录 / 回收站 ----------

    /** 全部任务（含已回收、已删除），供统计与日期表使用。 */
    val allMemos: StateFlow<List<MemoEntity>> = repo.memos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 「过往记录」列表：按完成时间从新到旧。 */
    val archivedMemos: StateFlow<List<MemoEntity>> = repo.memos
        .map { MemoSort.archived(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 「回收站」列表：按删除时间从新到旧。 */
    val deletedMemos: StateFlow<List<MemoEntity>> = repo.memos
        .map { MemoSort.deleted(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 一键回收：把主界面上划线完成的任务收进过往记录。 */
    fun archiveDone() {
        viewModelScope.launch {
            val n = repo.archiveDone()
            _event.tryEmit(
                if (n > 0) app.getString(R.string.archived_toast, n)
                else app.getString(R.string.archive_none)
            )
        }
    }

    /** 从过往记录放回主界面。 */
    fun unarchive(memo: MemoEntity) {
        viewModelScope.launch { repo.unarchive(memo.id) }
    }

    /** 从回收站恢复。 */
    fun undelete(memo: MemoEntity) {
        viewModelScope.launch {
            repo.undelete(memo.id)
            if (!memo.done && memo.timeAt > System.currentTimeMillis() && settings.reminderEnabled.value) {
                ReminderScheduler.scheduleAt(app, memo.id, memo.timeAt)
            }
        }
    }

    /** 彻底删除（不可恢复）。 */
    fun purge(memo: MemoEntity) {
        viewModelScope.launch {
            ReminderScheduler.cancel(app, memo.id)
            NotificationHelper.cancel(app, memo.id)
            repo.purge(memo.id)
        }
    }

    /** 清空过往记录（只清已回收的）。 */
    fun clearArchived() {
        viewModelScope.launch { repo.clearArchived() }
    }

    /** 清空回收站。 */
    fun clearDeleted() {
        viewModelScope.launch { repo.clearDeleted() }
    }


    fun add(title: String, note: String, timeAt: Long) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = repo.add(title = clean, note = note.trim(), timeAt = timeAt)
            if (timeAt > 0 && settings.reminderEnabled.value) {
                ReminderScheduler.scheduleAt(app, id, timeAt)
            }
        }
    }

    fun update(memo: MemoEntity, title: String, note: String, timeAt: Long) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            ReminderScheduler.cancel(app, memo.id)
            repo.update(memo.copy(title = clean, note = note.trim(), timeAt = timeAt, notifiedFor = 0L))
            if (timeAt > 0 && !memo.done && settings.reminderEnabled.value) {
                ReminderScheduler.scheduleAt(app, memo.id, timeAt)
            }
        }
    }

    /** 完成 / 取消完成后的轻提示文案（界面消费后显示为 Snackbar）。 */
    private val _event = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val event: SharedFlow<String> = _event

    fun toggleDone(memo: MemoEntity) {
        viewModelScope.launch {
            val target = !memo.done
            repo.setDone(memo.id, target)
            repo.resetNotification(memo.id)
            if (target) {
                NotificationHelper.cancel(app, memo.id)
                ReminderScheduler.cancel(app, memo.id)
                _event.tryEmit(app.getString(R.string.done_toast, memo.title))
            } else if (memo.timeAt > System.currentTimeMillis() && settings.reminderEnabled.value) {
                ReminderScheduler.scheduleAt(app, memo.id, memo.timeAt)
            }
        }
    }

    fun delete(memo: MemoEntity) {
        viewModelScope.launch {
            ReminderScheduler.cancel(app, memo.id)
            NotificationHelper.cancel(app, memo.id)
            repo.delete(memo.id)
        }
    }

    /** 撤销删除：恢复数据并重新登记提醒。 */
    fun restore(memo: MemoEntity) {
        viewModelScope.launch {
            repo.restore(memo)
            if (!memo.done && memo.timeAt > System.currentTimeMillis() && settings.reminderEnabled.value) {
                ReminderScheduler.scheduleAt(app, memo.id, memo.timeAt)
            }
        }
    }

    /** 清空过往记录。 */
    fun clearDone() {
        viewModelScope.launch { repo.clearArchived() }
    }

    /** 手动排序：互换两条事项的位置。 */
    fun swap(memoA: MemoEntity, memoB: MemoEntity) {
        viewModelScope.launch { repo.swapPositions(memoA, memoB) }
    }

    fun setSortMode(mode: SortMode) = settings.setSortMode(mode)
    fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)
    fun set24Hour(enabled: Boolean) = settings.set24Hour(enabled)
    fun setShowDone(show: Boolean) = settings.setShowDone(show)
    fun setWidgetMaxRows(rows: Int) = settings.setWidgetMaxRows(rows)
    fun setFullScreenReminder(enabled: Boolean) = settings.setFullScreenReminder(enabled)

    fun setReminderEnabled(enabled: Boolean) {
        settings.setReminderEnabled(enabled)
        viewModelScope.launch {
            if (!enabled) {
                repo.getAll().forEach { ReminderScheduler.cancel(app, it.id) }
            } else {
                ReminderScheduler.rescheduleAll(app)
            }
        }
    }

    /** 测试提醒：5 秒后安排一次真实提醒，用来验证锁屏卡片是否正常。 */
    fun testReminder() {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val id = repo.add(
                title = "提醒测试",
                note = "锁屏上能看到这张卡片，就说明提醒功能正常",
                timeAt = now + 5_000L
            )
            ReminderScheduler.scheduleAt(app, id, now + 5_000L)
        }
    }

    fun syncSystemTimeFormat() = settings.syncSystemTimeFormat()
}
