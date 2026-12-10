package com.memorandum.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.memorandum.app.R
import com.memorandum.app.data.MemoEntity
import com.memorandum.app.data.SortMode
import com.memorandum.app.ui.components.QuickTimePicker
import com.memorandum.app.ui.components.clockText
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import com.memorandum.app.ui.history.HistoryScreen
import com.memorandum.app.ui.recycle.RecycleScreen
import com.memorandum.app.ui.settings.SettingsScreen
import com.memorandum.app.ui.theme.MemoColors
import com.memorandum.app.util.TimeFormats
import java.util.Calendar
import kotlinx.coroutines.flow.collectLatest

/**
 * 备忘录主界面。
 *
 * 列表是**一条一条的横条**、不是卡片：
 *   白点  任务文字                         时间
 *
 * - 白点与字体一样大，未完成时亮着；
 * - 点白点即完成：白点熄灭，整行文字变灰并划一条横线，不抢眼；
 * - 是否排序完全交给用户（右上角排序菜单，可关闭）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoApp(viewModel: MemoViewModel) {

    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val colors = MemoColors.current

    var title by remember { mutableStateOf("") }
    var pendingTime by remember { mutableLongStateOf(0L) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showRecycle by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MemoEntity?>(null) }
    var lastDeleted by remember { mutableStateOf<MemoEntity?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    // 轻提示：系统 Toast，任何机型都稳定
    fun showToast(text: String) {
        runCatching {
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) { viewModel.syncSystemTimeFormat() }

    LaunchedEffect(lastDeleted?.id) {
        val memo = lastDeleted ?: return@LaunchedEffect
        showToast(context.getString(R.string.deleted_toast, memo.title))
        lastDeleted = null
    }

    // 完成事项后的轻提示（来自 ViewModel 事件）
    LaunchedEffect(Unit) {
        viewModel.event.collectLatest { text -> showToast(text) }
    }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        message = null
        showToast(text)
    }

    if (showTimePicker) {
        QuickTimePicker(
            initialTime = pendingTime,
            use24Hour = state.use24Hour,
            onConfirm = { picked ->
                pendingTime = picked
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false }
        )
    }

    if (showSettings) {
        SettingsScreen(state = state, viewModel = viewModel, onBack = { showSettings = false })
        return
    }

    if (showHistory) {
        HistoryScreen(viewModel = viewModel, onBack = { showHistory = false })
        return
    }

    if (showRecycle) {
        RecycleScreen(viewModel = viewModel, onBack = { showRecycle = false })
        return
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = context.getString(R.string.app_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = TimeFormats.dateLabel(context, System.currentTimeMillis()) + " · " +
                                context.getString(R.string.sidebar_counts, state.undoneCount, state.doneCount),
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }
                },
                actions = {
                    // 一键回收（有已完成未回收时高亮 + 角标）
                    IconButton(onClick = { viewModel.archiveDone() }) {
                        Box {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = context.getString(R.string.action_archive_done),
                                tint = if (state.doneCount > 0) colors.primary else colors.textSecondary
                            )
                            if (state.doneCount > 0) {
                                BadgeBox(count = state.doneCount, color = colors.primary)
                            }
                        }
                    }
                    // 过往记录
                    IconButton(onClick = { showHistory = true }) {
                        Box {
                            Icon(
                                Icons.Default.List,
                                contentDescription = context.getString(R.string.action_history),
                                tint = if (state.archivedCount > 0) colors.primary else colors.textSecondary
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                Icons.Default.Sort,
                                contentDescription = context.getString(R.string.menu_sort),
                                tint = if (state.sortMode == SortMode.NONE) colors.textSecondary else colors.primary
                            )
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            SortOption(
                                label = context.getString(R.string.sort_none),
                                selected = state.sortMode == SortMode.NONE
                            ) { viewModel.setSortMode(SortMode.NONE); showSortMenu = false }
                            SortOption(
                                label = context.getString(R.string.sort_by_time),
                                selected = state.sortMode == SortMode.BY_TIME
                            ) { viewModel.setSortMode(SortMode.BY_TIME); showSortMenu = false }
                            SortOption(
                                label = context.getString(R.string.sort_by_created),
                                selected = state.sortMode == SortMode.BY_CREATED
                            ) { viewModel.setSortMode(SortMode.BY_CREATED); showSortMenu = false }
                            SortOption(
                                label = context.getString(R.string.sort_manual),
                                selected = state.sortMode == SortMode.MANUAL
                            ) { viewModel.setSortMode(SortMode.MANUAL); showSortMenu = false }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        context.getString(
                                            if (state.showDone) R.string.menu_hide_done else R.string.menu_show_done
                                        )
                                    )
                                },
                                onClick = { viewModel.setShowDone(!state.showDone); showSortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text(context.getString(R.string.menu_clear_done)) },
                                onClick = {
                                    showSortMenu = false
                                    if (state.doneCount == 0) {
                                        message = context.getString(R.string.nothing_to_clear)
                                    } else {
                                        viewModel.clearDone()
                                        message = context.getString(R.string.cleared_toast, state.doneCount)
                                    }
                                }
                            )
                        }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = context.getString(R.string.menu_settings),
                            tint = colors.textPrimary
                        )
                    }
                    // 回收站（查找 / 恢复已删除的任务，以后继续在这里加功能）
                    IconButton(onClick = { showRecycle = true }) {
                        Box {
                            Icon(
                                Icons.Default.Menu,
                                contentDescription = context.getString(R.string.action_recycle),
                                tint = if (state.deletedCount > 0) colors.primary else colors.textSecondary
                            )
                            if (state.deletedCount > 0) {
                                BadgeBox(count = state.deletedCount, color = colors.error)
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )        },
        bottomBar = {
            AddBar(
                title = title,
                onTitleChange = { title = it },
                timeLabel = if (pendingTime > 0) {
                    TimeFormats.listLabel(context, pendingTime, state.use24Hour)
                } else {
                    context.getString(R.string.time_any)
                },
                hasTime = pendingTime > 0,
                onPickTime = { showTimePicker = true },
                onClearTime = { pendingTime = 0L },
                onAdd = {
                    if (title.isBlank()) {
                        message = context.getString(R.string.empty_input_toast)
                    } else {
                        viewModel.add(title, "", pendingTime)
                        title = ""
                        pendingTime = 0L
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // 常用时间一点即选
            QuickTimeStrip(use24Hour = state.use24Hour, selected = pendingTime) { hour, minute ->
                pendingTime = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis
            }

            val list = state.items
            if (list.isEmpty()) {
                EmptyState()
            } else {
                Text(
                    text = if (state.sortMode == SortMode.NONE) context.getString(R.string.list_hint_unsorted)
                    else context.getString(R.string.list_hint_sorted),
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(list, key = { _, item -> item.memo.id }) { index, item ->
                        MemoRow(
                            item = item,
                            showArrows = state.sortMode == SortMode.MANUAL && !item.memo.done,
                            canMoveUp = index > 0,
                            canMoveDown = index < list.size - 1,
                            onToggle = { viewModel.toggleDone(item.memo) },
                            onDelete = { lastDeleted = item.memo; viewModel.delete(item.memo) },
                            onEdit = { editing = item.memo },
                            onMoveUp = { list.getOrNull(index - 1)?.let { viewModel.swap(item.memo, it.memo) } },
                            onMoveDown = { list.getOrNull(index + 1)?.let { viewModel.swap(item.memo, it.memo) } }
                        )
                    }
                }
            }
        }
    }

    // ---------- 编辑对话框 ----------
    editing?.let { memo ->
        var editTitle by remember(memo.id) { mutableStateOf(memo.title) }
        var editNote by remember(memo.id) { mutableStateOf(memo.note) }
        var editTime by remember(memo.id) { mutableLongStateOf(memo.timeAt) }
        var showPicker by remember(memo.id) { mutableStateOf(false) }

        if (showPicker) {
            QuickTimePicker(
                initialTime = editTime,
                use24Hour = state.use24Hour,
                onConfirm = { picked -> editTime = picked; showPicker = false },
                onDismiss = { showPicker = false }
            )
        } else {
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(context.getString(R.string.edit_item)) },
                text = {
                    Column {
                        OutlinedTextField(
                            value = editTitle,
                            onValueChange = { editTitle = it },
                            label = { Text(context.getString(R.string.input_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editNote,
                            onValueChange = { editNote = it },
                            label = { Text(context.getString(R.string.note_hint)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(4.dp))
                        TextButton(onClick = { showPicker = true }) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (editTime > 0) {
                                    TimeFormats.listLabel(context, editTime, state.use24Hour)
                                } else {
                                    context.getString(R.string.time_any)
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.update(memo, editTitle, editNote, editTime)
                        editing = null
                    }) { Text(context.getString(R.string.save)) }
                },
                dismissButton = {
                    TextButton(onClick = { editing = null }) { Text(context.getString(R.string.cancel)) }
                }
            )
        }
    }
}

/** 常用时段快捷条。 */
@Composable
private fun QuickTimeStrip(use24Hour: Boolean, selected: Long, onPick: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val options = listOf(8 to 0, 9 to 0, 12 to 0, 14 to 0, 18 to 0, 20 to 0, 22 to 0)
    val selectedCalendar = remember(selected) {
        if (selected > 0) Calendar.getInstance().apply { timeInMillis = selected } else null
    }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(options) { pair ->
            val hour = pair.first
            val minute = pair.second
            val isSelected = selectedCalendar != null &&
                selectedCalendar.get(Calendar.HOUR_OF_DAY) == hour &&
                selectedCalendar.get(Calendar.MINUTE) == minute
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) colors.primary else colors.surfaceVariant)
                    .clickable { onPick(hour, minute) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = clockText(hour, minute, use24Hour),
                    fontSize = 13.sp,
                    color = if (isSelected) Color.White else colors.textPrimary
                )
            }
        }
    }
}

/**
 * 一条任务 = 一行横条（没有卡片、没有底色边框）。
 *
 * 结构：`● 任务文字 ······· 时间`，点圆点即完成。
 */
@Composable
private fun MemoRow(
    item: MemoItemUi,
    showArrows: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val memo = item.memo
    val done = memo.done
    val textColor = if (done) colors.textDone else colors.textPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .padding(start = 18.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 圆点：与字体一样大（15sp），未完成亮白、完成后熄灭
        TaskDot(checked = done, onToggle = onToggle)

        Spacer(Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = memo.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = textColor,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                maxLines = 2
            )
            if (!done && memo.note.isNotBlank()) {
                Text(
                    text = memo.note,
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
        }

        if (memo.timeAt > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = item.timeLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                color = when {
                    done -> colors.textDone
                    item.overdue -> colors.error
                    else -> colors.textSecondary
                }
            )
        }

        if (showArrows) {
            IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.ArrowUpward,
                    contentDescription = context.getString(R.string.move_up),
                    modifier = Modifier.size(18.dp),
                    tint = colors.textSecondary
                )
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.ArrowDownward,
                    contentDescription = context.getString(R.string.move_down),
                    modifier = Modifier.size(18.dp),
                    tint = colors.textSecondary
                )
            }
        }

        // 删除：点整行是编辑，这里留一个小号删除按钮
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(32.dp)
        ) {
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = context.getString(R.string.delete),
                    modifier = Modifier.size(16.dp),
                    tint = colors.textSecondary.copy(alpha = 0.7f)
                )
            }
        }
    }
    // 分隔线让一条一条更清楚，也不抢眼
    HorizontalDivider(color = colors.divider.copy(alpha = 0.6f), modifier = Modifier.padding(start = 47.dp))
}

/**
 * 任务前的圆点：尺寸与字体一致（15sp）。
 *
 * - 未完成：亮着的白点 + 一圈很淡的外环，像一盏亮着的灯，一眼就能看到还有没做的事；
 * - 已完成：熄灭成与灰字同色的实心小点，不抢眼。
 *
 * 点击区域放大到 31dp，手指好点。用 Canvas 直接绘制，避免系统按钮风格（无边框按钮）
 * 把圆点压缩成椭圆或套上背景。
 */
@Composable
private fun TaskDot(checked: Boolean, onToggle: () -> Unit) {
    val colors = MemoColors.current
    val dotColor = if (checked) colors.dotOff else colors.dotOn
    val ringColor = if (checked) colors.dotOff.copy(alpha = 0.20f) else colors.textPrimary.copy(alpha = 0.30f)

    Canvas(
        modifier = Modifier
            .size(31.dp)
            .clickable(onClick = onToggle)
    ) {
        val unit = 15.dp.toPx() // 与字体一样大
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        if (checked) {
            drawCircle(color = dotColor, radius = unit * 0.38f, center = center)
        } else {
            drawCircle(color = ringColor, radius = unit * 0.58f, center = center)
            drawCircle(color = dotColor, radius = unit * 0.46f, center = center)
        }
    }
}

@Composable
private fun EmptyState() {
    val context = LocalContext.current
    val colors = MemoColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(colors.dotOn),
            contentAlignment = Alignment.Center
        ) {}
        Spacer(Modifier.height(16.dp))
        Text(
            text = context.getString(R.string.empty_title),
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = context.getString(R.string.empty_subtitle),
            fontSize = 12.sp,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun AddBar(
    title: String,
    onTitleChange: (String) -> Unit,
    timeLabel: String,
    hasTime: Boolean,
    onPickTime: () -> Unit,
    onClearTime: () -> Unit,
    onAdd: () -> Unit
) {
    val context = LocalContext.current
    val colors = MemoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            placeholder = { Text(context.getString(R.string.input_hint), fontSize = 14.sp) },
            singleLine = true,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (hasTime) colors.primaryContainer else colors.surfaceVariant)
                    .clickable { onPickTime() }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = timeLabel,
                    fontSize = 12.sp,
                    color = if (hasTime) colors.primary else colors.textSecondary
                )
            }
            if (hasTime) {
                Text(
                    text = context.getString(R.string.picker_clear_time),
                    fontSize = 10.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.clickable { onClearTime() }
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.primary)
                .clickable { onAdd() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Add, contentDescription = context.getString(R.string.add), tint = Color.White)
        }
    }
}

@Composable
private fun SortOption(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = { RadioButton(selected = selected, onClick = onClick) },
        onClick = onClick
    )
}

/** 右上角图标上的小数字角标。 */
@Composable
private fun BadgeBox(count: Int, color: Color) {
    Box(
        modifier = Modifier
            .padding(start = 14.dp)
            .size(15.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 9) "9+" else count.toString(),
            fontSize = 9.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}
