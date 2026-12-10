package com.memorandum.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.memorandum.app.R
import com.memorandum.app.data.MemoEntity
import com.memorandum.app.ui.MemoViewModel
import com.memorandum.app.ui.theme.MemoColors
import com.memorandum.app.util.TimeFormats

/** 过往记录的三个视图。 */
private enum class HistoryTab { VIEW, CALENDAR, SUMMARY }

/**
 * 过往记录页。
 *
 * 三个标签：查看（今日完成的，可手动删除进回收站）/ 日期表 / 完成总结（今日·本周·本月切换）。
 */
@Composable
fun HistoryScreen(viewModel: MemoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val archived by viewModel.archivedMemos.collectAsState()
    var tab by remember { mutableStateOf(HistoryTab.VIEW) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // 标题栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = colors.textPrimary
                )
            }
            Column {
                Text(
                    text = context.getString(R.string.history_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = context.getString(R.string.history_count_hint, archived.size),
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
        }

        // 三个标签
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TabButton(
                text = context.getString(R.string.history_tab_view),
                selected = tab == HistoryTab.VIEW,
                modifier = Modifier.weight(1f)
            ) { tab = HistoryTab.VIEW }
            TabButton(
                text = context.getString(R.string.history_tab_calendar),
                selected = tab == HistoryTab.CALENDAR,
                modifier = Modifier.weight(1f)
            ) { tab = HistoryTab.CALENDAR }
            TabButton(
                text = context.getString(R.string.history_tab_summary),
                selected = tab == HistoryTab.SUMMARY,
                modifier = Modifier.weight(1f)
            ) { tab = HistoryTab.SUMMARY }
        }

        when (tab) {
            HistoryTab.VIEW -> HistoryTodayView(viewModel = viewModel, archived = archived)
            HistoryTab.CALENDAR -> HistoryCalendarView(archived = archived)
            HistoryTab.SUMMARY -> HistorySummary(viewModel = viewModel)
        }
    }
}

@Composable
private fun TabButton(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MemoColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) colors.surface else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.textPrimary else colors.textSecondary
        )
    }
}

/** 视图 1：查看 —— 只列今天完成的任务，可手动删除（进回收站）。 */
@Composable
private fun HistoryTodayView(viewModel: MemoViewModel, archived: List<MemoEntity>) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val now = System.currentTimeMillis()
    val dayStart = remember(now) { TimeFormats.startOfDayMs(now) }
    val todayItems = archived.filter { it.doneAt in dayStart until (dayStart + DAY_MS) }
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingDelete by remember { mutableStateOf<List<MemoEntity>>(emptyList()) }

    Column(modifier = Modifier.fillMaxSize()) {
        // 操作条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = context.getString(R.string.history_today_done, todayItems.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(Modifier.weight(1f))
            if (todayItems.isNotEmpty()) {
                if (selecting) {
                    Text(
                        text = context.getString(
                            if (selected.value.size == todayItems.size) R.string.history_select_none
                            else R.string.history_select_all
                        ),
                        fontSize = 12.sp,
                        color = colors.primary,
                        modifier = Modifier
                            .clickable {
                                selected.value = if (selected.value.size == todayItems.size) emptySet()
                                else todayItems.map { it.id }.toSet()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = context.getString(R.string.history_delete_selected),
                        fontSize = 12.sp,
                        color = colors.error,
                        modifier = Modifier
                            .clickable {
                                val targets = todayItems.filter { selected.value.contains(it.id) }
                                if (targets.isNotEmpty()) pendingDelete = targets
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = context.getString(
                        if (selecting) R.string.history_select_exit else R.string.history_select
                    ),
                    fontSize = 12.sp,
                    color = colors.primary,
                    modifier = Modifier
                        .clickable {
                            selecting = !selecting
                            selected.value = emptySet()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (todayItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = context.getString(R.string.history_today_empty),
                    fontSize = 15.sp,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = context.getString(R.string.history_today_hint),
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(todayItems, key = { it.id }) { memo ->
                    HistoryRow(
                        memo = memo,
                        selecting = selecting,
                        checked = selected.value.contains(memo.id),
                        onToggleSelect = {
                            selected.value = if (selected.value.contains(memo.id)) {
                                selected.value - memo.id
                            } else {
                                selected.value + memo.id
                            }
                        },
                        onRestore = { viewModel.unarchive(memo) },
                        onDelete = { pendingDelete = listOf(memo) }
                    )
                }
            }
        }
    }

    if (pendingDelete.isNotEmpty()) {
        val count = pendingDelete.size
        AlertDialog(
            onDismissRequest = { pendingDelete = emptyList() },
            title = { Text(context.getString(R.string.move_to_recycle_title)) },
            text = {
                Text(
                    if (count == 1) context.getString(R.string.move_to_recycle_one, pendingDelete.first().title)
                    else context.getString(R.string.move_to_recycle_many, count)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete.forEach { viewModel.delete(it) }
                    pendingDelete = emptyList()
                    selected.value = emptySet()
                    selecting = false
                }) { Text(context.getString(R.string.confirm), color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = emptyList() }) {
                    Text(context.getString(R.string.cancel))
                }
            }
        )
    }
}

/** 过往记录里的一条：圆点可放回主界面，右侧删除。 */
@Composable
private fun HistoryRow(
    memo: MemoEntity,
    selecting: Boolean,
    checked: Boolean,
    onToggleSelect: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val finished = memo.doneAt
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (selecting) onToggleSelect() }
            .padding(start = 16.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (checked) colors.primary else Color.Transparent)
                    .clickable { onToggleSelect() },
                contentAlignment = Alignment.Center
            ) {
                if (checked) Text("✓", color = Color.White, fontSize = 12.sp)
            }
        } else {
            // 熄灭的圆点：点一下放回主界面
            Box(
                modifier = Modifier
                    .size(31.dp)
                    .clickable { onRestore() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(colors.dotOff)
                )
            }
        }

        Spacer(Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = memo.title,
                fontSize = 15.sp,
                color = colors.textDone,
                textDecoration = TextDecoration.LineThrough
            )
            if (memo.note.isNotBlank()) {
                Text(text = memo.note, fontSize = 12.sp, color = colors.textSecondary, maxLines = 1)
            }
        }

        if (finished > 0) {
            Text(
                text = TimeFormats.shortDate(finished),
                fontSize = 12.sp,
                color = colors.textSecondary
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = TimeFormats.clock(finished, context, true),
                fontSize = 12.sp,
                color = colors.textSecondary
            )
        }

        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Default.Delete,
                contentDescription = context.getString(R.string.delete),
                modifier = Modifier.size(16.dp),
                tint = colors.textSecondary.copy(alpha = 0.7f)
            )
        }
    }
    HorizontalDivider(color = colors.divider.copy(alpha = 0.6f), modifier = Modifier.padding(start = 58.dp))
}

private const val DAY_MS = 24L * 60L * 60L * 1000L
