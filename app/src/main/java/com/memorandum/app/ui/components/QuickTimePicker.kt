package com.memorandum.app.ui.components

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.memorandum.app.R
import com.memorandum.app.ui.theme.MemoColors
import com.memorandum.app.util.TimeFormats
import java.util.Calendar

private const val DAY = 24L * 60L * 60L * 1000L

/** 常用时间点（小时, 分钟），覆盖上班、午饭、下班、睡前等高频场景。 */
private val QUICK_TIMES = listOf(
    0 to 0,
    7 to 30,
    8 to 0,
    9 to 0,
    12 to 0,
    13 to 0,
    17 to 30,
    18 to 0,
    20 to 0,
    22 to 0
)

private fun two(n: Int): String = if (n < 10) "0$n" else n.toString()

/** 把小时 / 分钟拼成展示文字：24 小时制 16:30，12 小时制 下午 4:30。 */
@Composable
fun clockText(hour: Int, minute: Int, use24Hour: Boolean): String {
    val context = LocalContext.current
    if (use24Hour) return "${two(hour)}:${two(minute)}"
    val period = context.getString(if (hour < 12) R.string.picker_am else R.string.picker_pm)
    val h12 = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return "$period $h12:${two(minute)}"
}

/**
 * 24 小时快捷时间选择器。
 *
 * - 第一行：今天 / 明天 / 后天 / 周几 / 选日期，一键切换日期；
 * - 中部大号实时显示当前选择；
 * - 常用时刻一屏点选，再加 00–23 整点完整网格；
 * - 底部分钟微调，可精确到任意分钟。
 *
 * @param initialTime 初始时间（毫秒时间戳，0 表示未设定）。
 * @param onConfirm 点击「确定」后回调新的时间（0 表示清除时间）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickTimePicker(
    initialTime: Long,
    use24Hour: Boolean,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val now = remember { System.currentTimeMillis() }
    val todayStart = remember { TimeFormats.startOfDay(now).timeInMillis }

    val base = remember(initialTime) {
        if (initialTime > 0L) {
            Calendar.getInstance().apply { timeInMillis = initialTime }
        } else {
            // 默认选中下一个整点
            Calendar.getInstance().apply {
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
            }
        }
    }

    var dayStart by remember { mutableLongStateOf(TimeFormats.startOfDay(base.timeInMillis).timeInMillis) }
    var hour by remember { mutableIntStateOf(base.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(base.get(Calendar.MINUTE)) }

    fun toMillis(): Long = Calendar.getInstance().apply {
        timeInMillis = dayStart
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val resultMillis = toMillis()

    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        Text(
            text = context.getString(R.string.picker_title),
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(12.dp))

        // ---------- 日期快选 ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DateChip(context.getString(R.string.picker_date_today), dayStart == todayStart) { dayStart = todayStart }
            DateChip(context.getString(R.string.picker_date_tomorrow), dayStart == todayStart + DAY) { dayStart = todayStart + DAY }
            DateChip(context.getString(R.string.picker_date_after_tomorrow), dayStart == todayStart + 2 * DAY) { dayStart = todayStart + 2 * DAY }
            DateChip(TimeFormats.weekdayLabel(context, todayStart + 3 * DAY), dayStart == todayStart + 3 * DAY) { dayStart = todayStart + 3 * DAY }
            DateChip(TimeFormats.weekdayLabel(context, todayStart + 4 * DAY), dayStart == todayStart + 4 * DAY) { dayStart = todayStart + 4 * DAY }
            DateChip(
                text = if (isQuickDay(dayStart, todayStart)) context.getString(R.string.picker_date_pick)
                else TimeFormats.dateLabel(context, dayStart),
                selected = !isQuickDay(dayStart, todayStart)
            ) {
                val cal = Calendar.getInstance().apply { timeInMillis = dayStart }
                DatePickerDialog(
                    context,
                    { _, year, month, dayOfMonth ->
                        dayStart = Calendar.getInstance().apply {
                            set(year, month, dayOfMonth, 0, 0, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                ).show()
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---------- 当前选择 ----------
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = clockText(hour, minute, use24Hour),
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = TimeFormats.dateLabel(context, resultMillis) + " · " + TimeFormats.weekdayLabel(context, resultMillis),
                fontSize = 14.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 7.dp)
            )
        }
        if (resultMillis < now) {
            Text(
                text = context.getString(R.string.picker_tip_past),
                fontSize = 12.sp,
                color = colors.error
            )
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = context.getString(R.string.picker_tip_quick),
                fontSize = 12.sp,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QUICK_TIMES.forEach { (h, m) ->
                    TimeCell(
                        label = clockText(h, m, use24Hour),
                        selected = h == hour && m == minute,
                        width = 88.dp
                    ) {
                        hour = h
                        minute = m
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(text = "00 – 23 点", fontSize = 12.sp, color = colors.textSecondary)
            Spacer(Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (0..23).forEach { h ->
                    TimeCell(
                        label = two(h),
                        selected = h == hour,
                        width = 46.dp
                    ) {
                        hour = h
                        minute = 0
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ---------- 分钟微调 ----------
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "分钟", fontSize = 14.sp, color = colors.textPrimary)
                Spacer(Modifier.width(12.dp))
                StepButton("−") { minute = (minute - 1 + 60) % 60 }
                Spacer(Modifier.width(8.dp))
                var minuteText by remember(minute) { mutableStateOf(two(minute)) }
                BasicTextField(
                    value = minuteText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(2)
                        minuteText = digits
                        digits.toIntOrNull()?.let { if (it in 0..59) minute = it }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colors.primary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier
                        .width(54.dp)
                        .background(colors.surfaceVariant, RoundedCornerShape(8.dp))
                        .padding(vertical = 8.dp)
                )
                Spacer(Modifier.width(8.dp))
                StepButton("+") { minute = (minute + 1) % 60 }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = context.getString(R.string.picker_minute_suffix),
                    fontSize = 14.sp,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // ---------- 底部操作 ----------
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = context.getString(R.string.picker_clear_time),
                fontSize = 14.sp,
                color = colors.textSecondary,
                modifier = Modifier
                    .clickable { onConfirm(0L) }
                    .padding(vertical = 10.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = context.getString(R.string.cancel),
                fontSize = 15.sp,
                color = colors.textSecondary,
                modifier = Modifier
                    .clickable { onDismiss() }
                    .padding(vertical = 10.dp, horizontal = 14.dp)
            )
            Box(
                modifier = Modifier
                    .background(colors.primary, RoundedCornerShape(14.dp))
                    .clickable { onConfirm(resultMillis) }
                    .padding(horizontal = 26.dp, vertical = 12.dp)
            ) {
                Text(
                    text = context.getString(R.string.picker_confirm),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun DateChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MemoColors.current
    Box(
        modifier = Modifier
            .background(if (selected) colors.primary else colors.surfaceVariant, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun TimeCell(label: String, selected: Boolean, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val colors = MemoColors.current
    Box(
        modifier = Modifier
            .width(width)
            .background(if (selected) colors.primary else colors.surfaceVariant, RoundedCornerShape(10.dp))
            .border(
                width = 1.dp,
                color = if (selected) colors.primary else colors.divider,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val colors = MemoColors.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(colors.surfaceVariant, RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, fontSize = 20.sp, color = colors.primary)
    }
}

/** 是否是「今天 / 明天 / 后天 / 周几」这五个快选日期之一。 */
private fun isQuickDay(dayStart: Long, todayStart: Long): Boolean =
    dayStart == todayStart || dayStart == todayStart + DAY || dayStart == todayStart + 2 * DAY ||
        dayStart == todayStart + 3 * DAY || dayStart == todayStart + 4 * DAY
