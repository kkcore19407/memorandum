package com.memorandum.app

import android.app.Application
import com.memorandum.app.data.MemoRepository
import com.memorandum.app.data.UserPreferences
import com.memorandum.app.reminder.NotificationHelper
import com.memorandum.app.reminder.ReminderScheduler
import com.memorandum.app.widget.RefreshBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 应用入口：
 * 1. 创建通知渠道；
 * 2. 启动桌面小组件的数据监听；
 * 3. 同步系统的 24 小时制设置；
 * 4. 补登所有未来的提醒（防止重启后丢失）。
 */
class MemorandumApplication : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        UserPreferences.get(this).syncSystemTimeFormat()
        RefreshBridge.start(this)

        scope.launch {
            runCatching {
                val repo = MemoRepository.get(this@MemorandumApplication)
                val enabled = UserPreferences.get(this@MemorandumApplication).reminderEnabled.value
                val now = System.currentTimeMillis()
                if (enabled) {
                    repo.getAll().forEach { memo ->
                        if (!memo.done && memo.timeAt > now) {
                            ReminderScheduler.scheduleAt(this@MemorandumApplication, memo.id, memo.timeAt)
                        }
                    }
                }
            }
        }
    }
}
