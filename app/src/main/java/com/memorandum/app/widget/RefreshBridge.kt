package com.memorandum.app.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.memorandum.app.data.MemoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 桌面小组件刷新桥。
 *
 * - 数据一变（新增、完成、删除、改时间、改排序）立刻刷新所有小组件实例；
 * - 另外每分钟刷新一次，让「今天 / 明天」这类相对日期文案在跨天时自动更正；
 * - 没有小组件放在桌面上时什么都不做，几乎零开销。
 */
object RefreshBridge {

    private const val TAG = "MemoWidget"
    private const val TICK_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    /** 启动数据监听（在 Application 中调用一次）。 */
    fun start(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            if (started) return
            started = true
        }
        val repo = MemoRepository.get(appContext)
        scope.launch {
            runCatching {
                repo.memos.distinctUntilChanged().collect {
                    update(appContext)
                }
            }.onFailure { Log.w(TAG, "监听事项变化失败", it) }
        }
        scope.launch {
            while (true) {
                delay(TICK_MS)
                update(appContext)
            }
        }
    }

    /** 主动请求刷新（写操作后调用）。 */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch { update(appContext) }
    }

    /** 立即刷新所有小组件实例。 */
    suspend fun update(context: Context) {
        runCatching {
            val ids = GlanceAppWidgetManager(context).getGlanceIds(MemoGlanceWidget::class.java)
            if (ids.isNotEmpty()) {
                MemoGlanceWidget().updateAll(context)
            }
        }.onFailure { Log.w(TAG, "刷新小组件失败", it) }
    }
}
