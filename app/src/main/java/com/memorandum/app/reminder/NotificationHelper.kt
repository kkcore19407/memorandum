package com.memorandum.app.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.memorandum.app.MainActivity
import com.memorandum.app.R
import com.memorandum.app.data.MemoEntity
import com.memorandum.app.data.UserPreferences
import com.memorandum.app.util.TimeFormats

/**
 * 到点提醒通知：音乐播放器风格的紧凑卡片。
 *
 * 锁屏 / 通知栏上显示为一张带封面的卡片：
 *   封面  事项标题            （点卡片任意处 = 看下一条）
 *         时间 / 备注
 *   ────────────────────────────
 *   [✕ 稍后]  [✓ 已完成]  [▸ 打开]
 *
 * 点「已完成」：当前条目变灰（标题加删除线、封面变灰、按钮全部禁用），
 * 800 毫秒后通知消失，并自动弹出下一条待办，与播放器"切歌"的体验一致。
 */
object NotificationHelper {

    const val CHANNEL_REMINDER = "reminder"
    const val CHANNEL_REMINDER_ALARM = "reminder_alarm"

    const val ACCENT = 0xFF2F7A8C.toInt()
    const val INK = 0xFF16212A.toInt()
    const val MUTED = 0xFF6B7780.toInt()
    const val GRAY = 0xFF9EA7AD.toInt()
    const val STRIKE_RED = 0xFFB3261E.toInt()

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDER,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.reminder_channel_desc)
                enableVibration(true)
                setShowBadge(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDER_ALARM,
                context.getString(R.string.reminder_channel_alarm_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.reminder_channel_alarm_desc)
                enableVibration(true)
                setShowBadge(true)
            }
        )
    }

    fun canPostNotifications(context: Context, refresh: Boolean = false): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** Android 14+ 是否允许全屏 Intent。 */
    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.canUseFullScreenIntent()
    }

    /**
     * 构建提醒卡片。
     *
     * @param done 已完成后变灰的版本。
     * @param fullScreen 是否附带全屏 Intent（锁屏直接弹到提醒页）。
     * @param upcomingCount 后面还有几条待办。
     * @param countdownText 回退到系统样式的次要说明。
     */
    fun buildReminder(
        context: Context,
        memo: MemoEntity,
        upcomingCount: Int,
        done: Boolean = false,
        fullScreen: Boolean = false,
        countdownText: String? = null
    ): Notification {
        createChannels(context)

        val timeText = timeText(context, memo)
        val secondaryText = when {
            memo.note.isNotBlank() -> memo.note
            countdownText != null -> countdownText
            else -> timeText
        }
        val title = memo.title
        val displayTitle = if (done) context.getString(R.string.reminder_done_title) + title else title

        // ---------- 点击目标 ----------
        val showNext = nextPendingIntent(context, memo.id)
        val markDone = broadcast(context, memo.id, ReminderReceiver.ACTION_MARK_DONE, requestCode(memo.id, 1))
        val snooze = broadcast(context, memo.id, ReminderReceiver.ACTION_SNOOZE, requestCode(memo.id, 2))
        val openApp = openAppIntent(context, memo.id)
        val fullScreenIntent = PendingIntent.getActivity(
            context,
            requestCode(memo.id, 5),
            ReminderActivity.intent(context, memo.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // ---------- 展开视图（播放器式卡片） ----------
        val bigView = RemoteViews(context.packageName, R.layout.notification_reminder_player).apply {
            setImageViewBitmap(R.id.notif_cover, coverBitmap(title, done))
            setTextViewText(R.id.notif_title, displayTitle)
            setTextViewText(R.id.notif_subtitle, secondaryText)
            setTextViewText(R.id.notif_meta, timeText)
            if (done) {
                setTextColor(R.id.notif_title, GRAY)
                setTextColor(R.id.notif_subtitle, GRAY)
                setTextColor(R.id.notif_meta, GRAY)
                setTextViewText(R.id.notif_toggle, context.getString(R.string.reminder_state_done))
                setTextColor(R.id.notif_toggle, GRAY)
            } else {
                setTextColor(R.id.notif_title, INK)
                setTextColor(R.id.notif_subtitle, MUTED)
                setTextColor(R.id.notif_meta, MUTED)
                setTextViewText(R.id.notif_toggle, context.getString(R.string.reminder_toggle_done))
                setTextColor(R.id.notif_toggle, ACCENT)
            }
            setTextViewText(
                R.id.notif_badge,
                if (upcomingCount > 0) context.getString(R.string.reminder_pending_count, upcomingCount)
                else context.getString(R.string.reminder_badge_now)
            )
            // 点击：卡片主体 = 看下一条；按钮区 = 对应动作
            setOnClickPendingIntent(R.id.notif_body, showNext)
            setOnClickPendingIntent(R.id.notif_cover, showNext)
            setOnClickPendingIntent(R.id.notif_btn_snooze, if (done) showNext else snooze)
            setOnClickPendingIntent(R.id.notif_toggle, if (done) showNext else markDone)
            setOnClickPendingIntent(R.id.notif_btn_open, openApp)
            if (done) {
                setTextColor(R.id.notif_btn_snooze, GRAY)
                setTextColor(R.id.notif_btn_open, GRAY)
            } else {
                setTextColor(R.id.notif_btn_snooze, MUTED)
                setTextColor(R.id.notif_btn_open, MUTED)
            }
        }

        val builder = NotificationCompat.Builder(context, if (fullScreen) CHANNEL_REMINDER_ALARM else CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(displayTitle)
            .setContentText(secondaryText)
            .setSubText(timeText)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(true)
            .setWhen(if (memo.timeAt > 0) memo.timeAt else System.currentTimeMillis())
            .setAutoCancel(true)
            .setContentIntent(if (fullScreen) fullScreenIntent else showNext)
            .setCustomBigContentView(bigView)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())

        if (!done) {
            builder.addAction(0, context.getString(R.string.reminder_action_snooze), snooze)
            builder.addAction(0, context.getString(R.string.reminder_action_done), markDone)
            builder.addAction(0, context.getString(R.string.reminder_action_open), openApp)
        }
        if (fullScreen && !done) {
            // 开启「锁屏全屏提醒」时，锁屏直接弹到提醒页
            builder.setFullScreenIntent(fullScreenIntent, true)
        }
        return builder.build()
    }

    /**
     * 弹出一条到点提醒。
     *
     * @param fullScreen 是否同时弹出全屏提醒页（受设置里的「锁屏全屏提醒」开关控制）。
     */
    fun notifyReminder(
        context: Context,
        memo: MemoEntity,
        upcomingCount: Int,
        countdown: String? = null,
        fullScreen: Boolean = false
    ) {
        if (!canPostNotifications(context)) return
        val useFullScreen = fullScreen &&
            canUseFullScreenIntent(context) &&
            UserPreferences.get(context).fullScreenReminder.value
        manager(context).notify(
            notificationId(memo.id),
            buildReminder(
                context = context,
                memo = memo,
                upcomingCount = upcomingCount,
                done = false,
                fullScreen = useFullScreen,
                countdownText = countdown
            )
        )
    }

    fun notifyDone(context: Context, memo: MemoEntity, upcomingCount: Int) {
        if (!canPostNotifications(context)) return
        manager(context).notify(notificationId(memo.id), buildReminder(context, memo, upcomingCount, done = true))
    }

    fun cancel(context: Context, memoId: Long) {
        manager(context).cancel(notificationId(memoId))
    }

    fun notificationId(memoId: Long): Int = (memoId % 100_000).toInt() + 1000

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun requestCode(memoId: Long, kind: Int): Int = (memoId % 200_000).toInt() * 8 + kind

    fun timeText(context: Context, memo: MemoEntity): String =
        if (memo.timeAt > 0) TimeFormats.listLabel(context, memo.timeAt, true)
        else context.getString(R.string.widget_time_none)

    private fun nextPendingIntent(context: Context, memoId: Long): PendingIntent =
        broadcast(context, memoId, ReminderReceiver.ACTION_SHOW_NEXT, requestCode(memoId, 3))

    private fun openAppIntent(context: Context, memoId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_MEMO_ID, memoId)
        }
        return PendingIntent.getActivity(
            context, requestCode(memoId, 4), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun broadcast(context: Context, memoId: Long, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderReceiver.EXTRA_MEMO_ID, memoId)
        }
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * 生成通知封面的位图：事项首字 + 柔和圆角方块，不依赖任何图片资源，
     * 各家 ROM 渲染结果一致。核心数据（文字）仍由系统样式承担，封面只是点缀。
     */
    fun coverBitmap(title: String, done: Boolean): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.color = if (done) GRAY else ACCENT
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 32f, 32f, fill)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x40FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawCircle(size / 2f, size / 2f, size * 0.36f, ring)

        val text = title.trim().take(1).ifEmpty { "记" }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.DEFAULT_BOLD
            textSize = size * 0.44f
            textAlign = Paint.Align.CENTER
        }
        val metrics = textPaint.fontMetrics
        val baseline = size / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, size / 2f, baseline, textPaint)
        return bitmap
    }
}
