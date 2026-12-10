package com.memorandum.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.memorandum.app.R
import com.memorandum.app.data.MemoEntity
import com.memorandum.app.ui.MemoViewModel
import com.memorandum.app.ui.theme.MemoColors
import com.memorandum.app.util.TimeFormats
import java.util.Calendar

private const val DAY_MS = 24L * 60L * 60L * 1000L

/**
 * 视图 2：日期表。
 *
 * 按月翻页，格子里的小数字表示当天完成了几条；点某一天查看当天完成的任务，
 * 以及当天新建、到现在还没完成的任务。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryCalendarView(archived: List<MemoEntity>) {
    // 需要全量数据才能算"当天新建"，这里通过 ViewModel 已加载的 archived 不够，
    // 调用方传入的是全部已完成；"新建未完成"由主数据源提供
    val context = LocalContext.current
    val colors = MemoColors.current
    val now = Calendar.getInstance()
    var year by remember { mutableIntStateOf(now.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableLongStateOf(0L) }

    // 统计每天完成了多少条
    val perDay = remember(archived, year, month) {
        val map = HashMap<Int, Int>()
        archived.forEach { m ->
            val c = Calendar.getInstance().apply { timeInMillis = m.doneAt }
            if (c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == month) {
                val d = c.get(Calendar.DAY_OF_MONTH)
                map[d] = (map[d] ?: 0) + 1
            }
        }
        map
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // 月份切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant)
                    .clickable {
                        if (month == 0) { month = 11; year -= 1 } else month -= 1
                        selectedDay = 0
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) { Text(context.getString(R.string.calendar_prev), fontSize = 13.sp, color = colors.textPrimary) }

            Spacer(Modifier.weight(1f))
            Text(
                text = "${year}年${month + 1}月",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant)
                    .clickable {
                        if (month == 11) { month = 0; year += 1 } else month += 1
                        selectedDay = 0
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) { Text(context.getString(R.string.calendar_next), fontSize = 13.sp, color = colors.textPrimary) }
        }

        Text(
            text = context.getString(R.string.calendar_hint),
            fontSize = 11.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(8.dp))

        // 星期表头
        val weekdays = listOf("日", "一", "二", "三", "四", "五", "六")
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            weekdays.forEach { w ->
                Text(
                    text = w,
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
            }
        }

        // 日格：7 列网格，逐行画
        val first = Calendar.getInstance().apply {
            set(year, month, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOffset = first.get(Calendar.DAY_OF_WEEK) - 1  // 周日=0
        val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val todayStart = TimeFormats.startOfDayMs(System.currentTimeMillis())

        // 组装成连续的格子序列：前面补空位，后面补齐到整周
        val cells = ArrayList<Long?>(42)
        repeat(startOffset) { cells.add(null) }
        for (d in 1..daysInMonth) {
            cells.add(
                Calendar.getInstance().apply {
                    set(year, month, d, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            )
        }
        while (cells.size % 7 != 0) cells.add(null)

        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { ts ->
                        if (ts == null) {
                            Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val cal = Calendar.getInstance().apply { timeInMillis = ts }
                            val thisDay = cal.get(Calendar.DAY_OF_MONTH)
                            val n = perDay[thisDay] ?: 0
                            val isToday = ts == todayStart
                            val isSelected = selectedDay == ts
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) colors.primary else Color.Transparent)
                                    .clickable { selectedDay = ts },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$thisDay",
                                        fontSize = 13.sp,
                                        color = when {
                                            isSelected -> Color.White
                                            isToday -> colors.primary
                                            else -> colors.textPrimary
                                        },
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (n > 0) {
                                        Text(
                                            text = "$n",
                                            fontSize = 9.sp,
                                            color = if (isSelected) Color.White else colors.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = colors.divider)

        // 当天详情
        if (selectedDay == 0L) {
            Text(
                text = context.getString(R.string.calendar_pick_day),
                fontSize = 12.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            val dayEnd = selectedDay + DAY_MS
            val doneThatDay = archived
                .filter { it.doneAt in selectedDay until dayEnd }
                .sortedBy { it.doneAt }
            val cal = Calendar.getInstance().apply { timeInMillis = selectedDay }
            Text(
                text = "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 · " +
                    context.getString(R.string.calendar_day_done, doneThatDay.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp)
            )
            doneThatDay.forEach { m ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = m.title, fontSize = 14.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Text(
                        text = TimeFormats.clock(m.doneAt, context, true),
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
            }
            if (doneThatDay.isEmpty()) {
                Text(
                    text = context.getString(R.string.calendar_day_empty),
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 视图 3：完成总结。
 *
 * 今日 / 本周 / 本月 三选一，只统计所选周期：
 * 已完成、延期完成（以前建、这期才完成）、新建、未完成。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistorySummary(viewModel: MemoViewModel) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val all by viewModel.allMemos.collectAsState()
    var mode by remember { mutableIntStateOf(0) } // 0=今日 1=本周 2=本月

    val labels = listOf(
        context.getString(R.string.summary_day),
        context.getString(R.string.summary_week),
        context.getString(R.string.summary_month)
    )

    val nowMs = System.currentTimeMillis()
    val todayStart = TimeFormats.startOfDayMs(nowMs)
    val (start, end) = when (mode) {
        0 -> todayStart to (todayStart + DAY_MS)
        1 -> {
            val monday = todayStart - TimeFormats.mondayIndex(Calendar.getInstance().apply { timeInMillis = nowMs }) * DAY_MS
            monday to (monday + 7 * DAY_MS)
        }
        else -> {
            val c = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val s = c.timeInMillis
            c.add(Calendar.MONTH, 1)
            s to c.timeInMillis
        }
    }

    val finished = all.filter { it.done && it.doneAt in start until end }
    val delayed = finished.filter { it.createdAt < start }
    val created = all.filter { it.createdAt in start until end }
    val pending = created.filter { !it.done }
    val period = labels[mode]

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // 三个切换按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            labels.forEachIndexed { index, label ->
                val on = mode == index
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (on) colors.primary else colors.surfaceVariant)
                        .clickable { mode = index }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        color = if (on) Color.White else colors.textPrimary,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        // 四张统计卡
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                value = finished.size,
                label = context.getString(R.string.summary_done, period),
                modifier = Modifier.fillMaxWidth(0.48f)
            )
            StatCard(
                value = delayed.size,
                label = context.getString(R.string.summary_delayed),
                modifier = Modifier.fillMaxWidth(0.48f)
            )
            StatCard(
                value = created.size,
                label = context.getString(R.string.summary_created, period),
                modifier = Modifier.fillMaxWidth(0.48f)
            )
            StatCard(
                value = pending.size,
                label = context.getString(R.string.summary_pending),
                modifier = Modifier.fillMaxWidth(0.48f)
            )
        }

        Spacer(Modifier.height(16.dp))

        if (finished.isEmpty()) {
            Text(
                text = context.getString(R.string.summary_none, period),
                fontSize = 12.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        } else {
            Text(
                text = context.getString(R.string.summary_list_title, period, finished.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            finished.sortedBy { it.doneAt }.forEach { m ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = m.title, fontSize = 14.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    Text(
                        text = TimeFormats.shortDate(m.doneAt) + " " + TimeFormats.clock(m.doneAt, context, true),
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StatCard(value: Int, label: String, modifier: Modifier = Modifier) {
    val colors = MemoColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant)
            .padding(14.dp)
    ) {
        Text(
            text = "$value",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = colors.primary
        )
        Text(text = label, fontSize = 12.sp, color = colors.textSecondary)
    }
}
