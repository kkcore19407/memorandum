package com.memorandum.app.util

import android.content.Context
import com.memorandum.app.R
import java.util.Calendar

/**
 * 时间显示工具。所有面向用户的文案都按 24 小时制或 12 小时制友好展示，
 * 支持「今天 08:30」「明天 09:00」「12月05日 18:00」这类更直观的表达。
 */
object TimeFormats {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private fun zero(n: Int): String = if (n < 10) "0$n" else n.toString()

    /** 24 小时制：08:30 */
    fun clock24(calendar: Calendar): String =
        "${zero(calendar.get(Calendar.HOUR_OF_DAY))}:${zero(calendar.get(Calendar.MINUTE))}"

    /** 12 小时制：上午 8:30 / 下午 6:05 */
    fun clock12(calendar: Calendar, context: Context): String {
        val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val period = periodLabel(hour24, context)
        return "$period $hour12:${zero(calendar.get(Calendar.MINUTE))}"
    }

    fun clock(calendar: Calendar, context: Context, use24Hour: Boolean): String =
        if (use24Hour) clock24(calendar) else clock12(calendar, context)

    /** 按时间戳直接取时钟文字（24 小时制或 12 小时制）。 */
    fun clock(time: Long, context: Context, use24Hour: Boolean): String =
        clock(Calendar.getInstance().apply { timeInMillis = time }, context, use24Hour)
    /** 12 小时制的时段文字：上午 / 下午 */
    fun periodLabel(hour24: Int, context: Context): String =
        if (hour24 < 12) context.getString(R.string.picker_am) else context.getString(R.string.picker_pm)

    fun startOfDay(time: Long): Calendar = (Calendar.getInstance().apply { timeInMillis = time }).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    /** 当天 0 点的时间戳。 */
    fun startOfDayMs(time: Long): Long = startOfDay(time).timeInMillis

    /** 只写日期的短格式：12/05 */
    fun shortDate(time: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        return "${zero(cal.get(Calendar.MONTH) + 1)}/${zero(cal.get(Calendar.DAY_OF_MONTH))}"
    }

    /** 星期几（周一 = 0），用于计算「本周」起始。 */
    fun mondayIndex(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    /** 某一天的 0 点（加/减若干天）。 */
    fun dayStartPlus(days: Int): Long =
        (Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, days)
        }).timeInMillis

    private fun dayDiff(from: Long, to: Long): Int {
        val a = startOfDay(from)
        val b = startOfDay(to)
        return ((b.timeInMillis - a.timeInMillis) / DAY_MS).toInt()
    }

    /** 日期短标签：今天 / 明天 / 后天 / 昨天 / 12月05日 / 2026年12月05日 */
    fun dateLabel(context: Context, time: Long, now: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        val diff = dayDiff(now, time)
        val sameYear = Calendar.getInstance().apply { timeInMillis = now }
            .get(Calendar.YEAR) == cal.get(Calendar.YEAR)
        return when (diff) {
            0 -> context.getString(R.string.picker_today_label)
            1 -> context.getString(R.string.picker_tomorrow_label)
            2 -> context.getString(R.string.picker_date_after_tomorrow)
            -1 -> context.getString(R.string.picker_yesterday_label)
            else -> {
                val month = cal.get(Calendar.MONTH) + 1
                val day = cal.get(Calendar.DAY_OF_MONTH)
                if (sameYear) "${month}月${zero(day)}日" else "${cal.get(Calendar.YEAR)}年${month}月${zero(day)}日"
            }
        }
    }

    /** 星期文字：周一 … 周日 */
    fun weekdayLabel(context: Context, time: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        val res = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> R.string.picker_sunday
            Calendar.MONDAY -> R.string.picker_monday
            Calendar.TUESDAY -> R.string.picker_tuesday
            Calendar.WEDNESDAY -> R.string.picker_wednesday
            Calendar.THURSDAY -> R.string.picker_thursday
            Calendar.FRIDAY -> R.string.picker_friday
            else -> R.string.picker_saturday
        }
        return context.getString(res)
    }

    /** 列表中展示的时间：今天 08:30 / 明天 09:00 / 12月05日 18:00 */
    fun listLabel(context: Context, time: Long, use24Hour: Boolean): String {
        if (time <= 0L) return ""
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        return "${dateLabel(context, time)} ${clock(cal, context, use24Hour)}"
    }

    /** 小组件里展示的紧凑时间：今天 08:30 / 明天 09:00 / 12/05 18:00 */
    fun widgetLabel(context: Context, time: Long, use24Hour: Boolean): String {
        if (time <= 0L) return ""
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        val diff = dayDiff(System.currentTimeMillis(), time)
        val clockText = clock(cal, context, use24Hour)
        val today = context.getString(R.string.picker_today_label)
        val tomorrow = context.getString(R.string.picker_tomorrow_label)
        val after = context.getString(R.string.picker_date_after_tomorrow)
        val yesterday = context.getString(R.string.picker_yesterday_label)
        return when (diff) {
            0 -> "$today $clockText"
            1 -> "$tomorrow $clockText"
            2 -> "$after $clockText"
            -1 -> "$yesterday $clockText"
            else -> {
                val month = cal.get(Calendar.MONTH) + 1
                val day = cal.get(Calendar.DAY_OF_MONTH)
                "${zero(month)}/${zero(day)} $clockText"
            }
        }
    }

    /** 相对时间描述：现在 / 3 分钟后 / 5 分钟前 */
    fun relative(context: Context, time: Long, now: Long = System.currentTimeMillis()): String {
        val delta = time - now
        val minutes = (delta / 60_000L).toInt()
        val unit = context.getString(R.string.widget_minute)
        return when {
            delta in -60_000L..60_000L -> "现在"
            minutes in 1..59 -> "$minutes ${unit}后"
            minutes in -59..-1 -> "${-minutes} ${unit}前"
            else -> listLabel(context, time, true)
        }
    }
}
