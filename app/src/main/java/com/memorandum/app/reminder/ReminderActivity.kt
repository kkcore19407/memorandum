package com.memorandum.app.reminder

import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import com.memorandum.app.R
import com.memorandum.app.data.MemoRepository
import com.memorandum.app.data.MemoSort
import com.memorandum.app.data.SortMode
import com.memorandum.app.util.TimeFormats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 全屏提醒页（可选的强提醒方式）。
 *
 * 以音乐播放器 / 来电页面的形态出现在锁屏之上：
 * 大号标题、时间、封面，底部两个大按钮「稍后提醒」和「✓ 已完成」。
 * 点「✓ 已完成」后标题立刻变灰划掉，页面自动关闭，然后下一条待办再弹出。
 *
 * 是否使用本页由通知的全屏 Intent 决定（见 [NotificationHelper]）。
 */
class ReminderActivity : ComponentActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var handled = false
    private var progressAnim: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_reminder)
        load(intent.getLongExtra(EXTRA_MEMO_ID, -1L))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handled = false
        load(intent.getLongExtra(EXTRA_MEMO_ID, -1L))
    }

    /** 读取事项并渲染；取不到（已完成 / 已删除）时自动切到下一条或关闭。 */
    private fun load(memoId: Long) {
        scope.launch {
            val repo = MemoRepository.get(this@ReminderActivity)
            val memo = repo.get(memoId)
            if (memo == null || memo.done) {
                val next = MemoSort.sort(repo.getAll().filter { !it.done && it.onMain }, SortMode.BY_TIME).firstOrNull()
                if (next != null) load(next.id) else finishQuietly()
                return@launch
            }
            val remaining = repo.getAll().count { !it.done } - 1
            runOnUiThread { bind(memo.id, memo.title, memo.note, memo.timeAt, remaining) }
        }
    }

    private fun bind(memoId: Long, title: String, note: String, timeAt: Long, remaining: Int) {
        val titleView = findViewById<TextView>(R.id.reminder_title)
        val timeView = findViewById<TextView>(R.id.reminder_time)
        val noteView = findViewById<TextView>(R.id.reminder_note)
        val countView = findViewById<TextView>(R.id.reminder_remaining)
        val coverView = findViewById<TextView>(R.id.reminder_cover)
        val progress = findViewById<ProgressBar>(R.id.reminder_progress)
        val doneButton = findViewById<Button>(R.id.reminder_done)
        val snoozeButton = findViewById<Button>(R.id.reminder_snooze)

        titleView.text = title
        titleView.paintFlags = titleView.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        titleView.setTextColor(getColorSafe(R.color.reminder_text_primary))
        coverView.text = title.trim().take(1).ifEmpty { "记" }
        timeView.text = if (timeAt > 0) {
            TimeFormats.listLabel(this, timeAt, true)
        } else {
            getString(R.string.time_any)
        }
        noteView.text = note
        noteView.visibility = if (note.isBlank()) TextView.GONE else TextView.VISIBLE
        countView.text = if (remaining > 0) getString(R.string.reminder_count_more, remaining) else ""
        countView.visibility = if (remaining > 0) TextView.VISIBLE else TextView.GONE
        doneButton.text = getString(R.string.reminder_toggle_done)
        doneButton.isEnabled = true
        snoozeButton.isEnabled = true
        handled = false

        // 30 秒倒计时，走完自动收起（不会标记完成）
        progress.max = AUTO_DISMISS_MS.toInt()
        progress.progress = AUTO_DISMISS_MS.toInt()
        progressAnim?.cancel()
        progressAnim = ObjectAnimator.ofInt(progress, "progress", AUTO_DISMISS_MS.toInt(), 0).apply {
            duration = AUTO_DISMISS_MS
            start()
        }
        progress.postDelayed({
            if (!handled) finishQuietly()
        }, AUTO_DISMISS_MS)

        doneButton.setOnClickListener {
            if (handled) return@setOnClickListener
            handled = true
            progressAnim?.cancel()
            // ① 立刻变灰划掉
            titleView.paintFlags = titleView.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            val gray = Color.parseColor("#8A949B")
            titleView.setTextColor(gray)
            noteView.setTextColor(gray)
            timeView.setTextColor(gray)
            coverView.setBackgroundColor(gray)
            doneButton.text = getString(R.string.reminder_state_done)
            doneButton.isEnabled = false
            snoozeButton.isEnabled = false

            // ② 落库 → 短暂停留 → 切到下一条
            scope.launch {
                val repo = MemoRepository.get(this@ReminderActivity)
                repo.setDone(memoId, true)
                repo.resetNotification(memoId)
                ReminderScheduler.cancel(this@ReminderActivity, memoId)
                NotificationHelper.cancel(this@ReminderActivity, memoId)
                delay(GRAY_DELAY_MS)
                val next = MemoSort.sort(repo.getAll().filter { !it.done && it.onMain }, SortMode.BY_TIME).firstOrNull()
                runOnUiThread {
                    if (next != null) load(next.id) else finishQuietly()
                }
            }
        }

        snoozeButton.setOnClickListener {
            if (handled) return@setOnClickListener
            handled = true
            NotificationHelper.cancel(this, memoId)
            scope.launch {
                ReminderScheduler.scheduleAt(this@ReminderActivity, memoId, System.currentTimeMillis() + SNOOZE_MS)
            }
            finishQuietly()
        }
    }

    /** 按音量键 = 关闭提醒页（不会被误判成完成）。 */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            finishQuietly()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        progressAnim?.cancel()
        super.onDestroy()
    }

    private fun getColorSafe(resId: Int): Int =
        androidx.core.content.ContextCompat.getColor(this, resId)

    private fun finishQuietly() {
        if (!isFinishing) finish()
    }

    companion object {
        const val EXTRA_MEMO_ID = "extra_memo_id"
        private const val SNOOZE_MS = 5 * 60 * 1000L
        private const val GRAY_DELAY_MS = 900L
        private const val AUTO_DISMISS_MS = 30_000L

        /** 打开提醒页。 */
        fun intent(context: Context, memoId: Long): Intent =
            Intent(context, ReminderActivity::class.java).apply {
                putExtra(EXTRA_MEMO_ID, memoId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
    }
}
