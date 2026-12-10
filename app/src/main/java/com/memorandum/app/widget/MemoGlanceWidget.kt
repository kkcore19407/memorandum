package com.memorandum.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.memorandum.app.MainActivity
import com.memorandum.app.R
import com.memorandum.app.data.MemoEntity
import com.memorandum.app.data.MemoRepository
import com.memorandum.app.data.MemoSort
import com.memorandum.app.data.UserPreferences
import com.memorandum.app.reminder.NotificationHelper
import com.memorandum.app.reminder.ReminderScheduler
import com.memorandum.app.util.TimeFormats
import kotlinx.coroutines.flow.first

/** 小组件动作参数：事项 id。 */
val MemoIdParam = ActionParameters.Key<Long>("memo_id")

/**
 * 备忘录桌面小组件。
 *
 * - 竖向按顺序列出待办，每条显示设定好的时间；
 * - 点前面的圆圈：立刻标记完成，条目从列表消失并自动刷新；
 * - 点右上角「＋ 记一笔」或底部「全部」：打开备忘录；
 * - 可自由拉伸，最多显示设置里指定的条数。
 */
class MemoGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = MemoRepository.get(context)
        val settings = UserPreferences.get(context)
        val all = MemoSort.sort(repo.getAll().filter { !it.done && it.onMain }, settings.sortMode.first())
        val maxRows = settings.widgetMaxRows.first()
        val visible = all.take(maxRows)
        val hidden = (all.size - visible.size).coerceAtLeast(0)
        val use24 = settings.use24Hour.first()
        val header = context.getString(R.string.widget_header)

        provideContent {
            WidgetContent(
                items = visible,
                total = all.size,
                hidden = hidden,
                use24Hour = use24,
                header = header
            )
        }
    }
}

@Composable
private fun WidgetContent(
    items: List<MemoEntity>,
    total: Int,
    hidden: Int,
    use24Hour: Boolean,
    header: String
) {
    val bg = colorResource(R.color.widget_background)
    val textPrimary = colorResource(R.color.widget_text_primary)
    val textSecondary = colorResource(R.color.widget_text_secondary)
    val accent = colorResource(R.color.widget_time_badge)
    val divider = colorResource(R.color.widget_divider)
    val dotOn = colorResource(R.color.widget_dot_on)
    val dotOff = colorResource(R.color.widget_dot_off)
    val overdueColor = Color(0xFFE05A50)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bg))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // ---------- 顶部 ----------
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = header,
                style = TextStyle(
                    color = ColorProvider(textPrimary),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            if (total > 0) {
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    text = "· $total",
                    style = TextStyle(color = ColorProvider(textSecondary), fontSize = 12.sp)
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "＋ 记一笔",
                modifier = GlanceModifier.clickable(actionRunCallback<AddNewAction>()),
                style = TextStyle(
                    color = ColorProvider(accent),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        Spacer(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ColorProvider(divider))
        )

        if (items.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionRunCallback<OpenAppAction>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.widget_all_done),
                    style = TextStyle(color = ColorProvider(textSecondary), fontSize = 13.sp)
                )
            }
            return@Column
        }

        // ---------- 竖向列表 ----------
        LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            items(items, itemId = { it.id }) { memo ->
                WidgetRow(
                    memo = memo,
                    use24Hour = use24Hour,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    dotOn = dotOn,
                    dotOff = dotOff,
                    overdueColor = overdueColor
                )
            }
        }

        // ---------- 底部 ----------
        Spacer(GlanceModifier.height(2.dp))
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (hidden > 0) stringResource(R.string.widget_more, hidden)
                else stringResource(R.string.widget_done_total, total),
                style = TextStyle(color = ColorProvider(textSecondary), fontSize = 11.sp)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = stringResource(R.string.widget_open_all),
                modifier = GlanceModifier.clickable(actionRunCallback<OpenAppAction>()),
                style = TextStyle(
                    color = ColorProvider(accent),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

@Composable
private fun WidgetRow(
    memo: MemoEntity,
    use24Hour: Boolean,
    textPrimary: Color,
    textSecondary: Color,
    dotOn: Color,
    dotOff: Color,
    overdueColor: Color
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val timeText = if (memo.timeAt > 0) {
        TimeFormats.widgetLabel(context, memo.timeAt, use24Hour)
    } else {
        stringResource(R.string.widget_time_none)
    }
    val overdue = memo.timeAt > 0 && memo.timeAt < System.currentTimeMillis()

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 与字体等大的圆点：点一下即完成（条目熄灭、从列表消失）
        Box(
            modifier = GlanceModifier
                .padding(end = 10.dp)
                .clickable(actionRunCallback<ToggleDoneAction>(actionParametersOf(MemoIdParam to memo.id))),
            contentAlignment = Alignment.Center
        ) {
            // Glance 的 Box 必须提供 content；这里用一个方块做圆点
            Box(
                modifier = GlanceModifier
                    .width(9.dp)
                    .height(9.dp)
                    .background(ColorProvider(dotOn)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = " ", style = TextStyle(fontSize = 1.sp))
            }
        }
        // 标题
        Text(
            text = memo.title,
            maxLines = 1,
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionRunCallback<OpenAppAction>()),
            style = TextStyle(
                color = ColorProvider(textPrimary),
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal
            )
        )

        Spacer(GlanceModifier.width(6.dp))

        // 设定时间（已过期的显示为红色）
        Text(
            text = timeText,
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(if (overdue) overdueColor else textSecondary),
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal
            )
        )
    }
}
/** 点圆圈：标记完成，小组件立刻刷新。 */
class ToggleDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val memoId = parameters[MemoIdParam] ?: return
        val repo = MemoRepository.get(context)
        repo.setDone(memoId, true)
        repo.resetNotification(memoId)
        ReminderScheduler.cancel(context, memoId)
        NotificationHelper.cancel(context, memoId)
        MemoGlanceWidget().updateAll(context)
    }
}

/** 打开应用快速记一条。 */
class AddNewAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.startActivity(MainActivity.intentForNew(context))
    }
}

/** 打开应用查看全部事项。 */
class OpenAppAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.startActivity(MainActivity.intentForList(context))
    }
}
