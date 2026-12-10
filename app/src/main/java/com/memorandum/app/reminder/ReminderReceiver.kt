package com.memorandum.app.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.memorandum.app.R
import com.memorandum.app.data.MemoRepository
import com.memorandum.app.data.MemoSort
import com.memorandum.app.data.UserPreferences
import com.memorandum.app.data.SortMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * 到点提醒的广播接收器。
 *
 * 支持的动作：
 * - 系统到点闹钟：弹出播放器式提醒卡片（锁屏可见、可交互）；
 * - ✓ 已完成：条目变灰 → 短暂停留 → 收起并自动弹出下一条；
 * - 取消完成：条目恢复未完成；
 * - 稍后提醒：5 分钟后再弹；
 * - 看下一条：直接切到下一条未完成事项；
 * - 开机 / 应用更新：恢复所有未来的提醒。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val repo = MemoRepository.get(appContext)
        val memoId = intent.getLongExtra(EXTRA_MEMO_ID, -1L)
        val action = intent.action ?: return

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    ACTION_ALARM -> onAlarm(appContext, repo, memoId)
                    ACTION_MARK_DONE -> markDone(appContext, repo, memoId)
                    ACTION_MARK_UNDONE -> markUndone(appContext, repo, memoId)
                    ACTION_SNOOZE -> snooze(appContext, repo, memoId)
                    ACTION_SHOW_NEXT -> showNext(appContext, repo, memoId)
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                        ReminderScheduler.rescheduleAll(appContext)
                }
            } catch (e: Exception) {
                android.util.Log.w("MemoReminder", "处理提醒动作失败: $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun onAlarm(context: Context, repo: MemoRepository, memoId: Long) {
        if (!UserPreferences.get(context).reminderEnabled.value) return
        // 这条可能刚被标记完成：takeDue 不会返回已完成事项，这里单独确认一次
        if (memoId > 0 && repo.get(memoId)?.done == true) {
            NotificationHelper.cancel(context, memoId)
            return
        }
        val due = repo.takeDue(System.currentTimeMillis())
        val target = when {
            memoId <= 0 -> due.firstOrNull()
            else -> repo.get(memoId) ?: due.firstOrNull { it.id == memoId }
        }
        if (target == null || target.done) {
            if (memoId > 0) NotificationHelper.cancel(context, memoId)
            return
        }
        val undone = repo.getAll().count { !it.done }
        NotificationHelper.notifyReminder(
            context = context,
            memo = target,
            upcomingCount = max(0, undone - 1),
            fullScreen = true
        )
    }

    private suspend fun markDone(context: Context, repo: MemoRepository, memoId: Long) {
        val memo = repo.get(memoId) ?: run {
            NotificationHelper.cancel(context, memoId)
            return
        }
        if (memo.done) {
            showNext(context, repo, memoId)
            return
        }
        repo.setDone(memo.id, true)
        repo.resetNotification(memo.id)
        ReminderScheduler.cancel(context, memo.id)
        com.memorandum.app.widget.RefreshBridge.requestUpdate(context)
        val remaining = repo.getAll().count { !it.done }
        // ① 先把这张卡片切成"变灰已完成"，用户一眼就能看到这一条被划掉了
        NotificationHelper.notifyDone(context, memo, remaining)
        // ② 停留片刻后收起并自动弹出下一条（播放器"切歌"的体验）
        delay(GRAY_DELAY_MS)
        NotificationHelper.cancel(context, memo.id)
        showNext(context, repo, memo.id)
    }

    private suspend fun markUndone(context: Context, repo: MemoRepository, memoId: Long) {
        val memo = repo.get(memoId) ?: return
        if (!memo.done) return
        repo.setDone(memo.id, false)
        repo.resetNotification(memo.id)
        NotificationHelper.notifyReminder(context, memo, repo.getAll().count { !it.done } - 1)
    }

    private suspend fun snooze(context: Context, repo: MemoRepository, memoId: Long) {
        val memo = repo.get(memoId) ?: return
        if (memo.done) return
        NotificationHelper.cancel(context, memo.id)
        ReminderScheduler.scheduleAt(context, memo.id, System.currentTimeMillis() + SNOOZE_MS)
        ReminderScheduler.toast(context, context.getString(R.string.snoozed_toast))
    }

    /** 切到下一条：最优先"时间已过但仍未完成"的，其次按时间排在最前面的。 */
    private suspend fun showNext(context: Context, repo: MemoRepository, currentId: Long) {
        NotificationHelper.cancel(context, currentId)
        val undone = MemoSort.sort(repo.getAll().filter { !it.done && it.onMain }, SortMode.BY_TIME)
        val now = System.currentTimeMillis()
        val next = undone.firstOrNull { it.timeAt in 1..now } ?: undone.firstOrNull() ?: return
        NotificationHelper.notifyReminder(context, next, max(0, undone.size - 1), fullScreen = false)
    }

    companion object {
        const val EXTRA_MEMO_ID = "extra_memo_id"
        const val ACTION_ALARM = "com.memorandum.app.action.ALARM"
        const val ACTION_MARK_DONE = "com.memorandum.app.action.MARK_DONE"
        const val ACTION_MARK_UNDONE = "com.memorandum.app.action.MARK_UNDONE"
        const val ACTION_SNOOZE = "com.memorandum.app.action.SNOOZE"
        const val ACTION_SHOW_NEXT = "com.memorandum.app.action.SHOW_NEXT"

        private const val SNOOZE_MS = 5 * 60 * 1000L
        private const val GRAY_DELAY_MS = 900L
    }
}

/** 提醒调度：把每条未完成事项的设定时间登记到系统精确闹钟。 */
object ReminderScheduler {

    /** 为一个事项在指定时刻登记提醒（已过去则不登记）。 */
    fun scheduleAt(context: Context, memoId: Long, triggerAt: Long) {
        if (triggerAt <= System.currentTimeMillis()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = alarmIntent(context, memoId)
        try {
            if (canScheduleExact(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                @Suppress("DEPRECATION")
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (e: SecurityException) {
            // 没有精确闹钟权限时退回普通闹钟（可能延迟几分钟）
            @Suppress("DEPRECATION")
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancel(context: Context, memoId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(alarmIntent(context, memoId))
    }

    /** 开机、应用更新、权限变化后重建全部提醒。 */
    fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val repo = MemoRepository.get(appContext)
                val enabled = UserPreferences.get(appContext).reminderEnabled.value
                val now = System.currentTimeMillis()
                repo.getAll().forEach { memo ->
                    if (enabled && !memo.done && memo.timeAt > now) {
                        scheduleAt(appContext, memo.id, memo.timeAt)
                    }
                }
            }
        }
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    private fun alarmIntent(context: Context, memoId: Long): android.app.PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_ALARM
            putExtra(ReminderReceiver.EXTRA_MEMO_ID, memoId)
        }
        return android.app.PendingIntent.getBroadcast(
            context,
            (memoId % 200_000).toInt(),
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 在主线程弹一个轻提示。 */
    fun toast(context: Context, message: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
