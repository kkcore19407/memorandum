package com.memorandum.app.ui.settings

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.memorandum.app.BuildConfig
import com.memorandum.app.R
import com.memorandum.app.data.UserPreferences
import com.memorandum.app.data.ThemeMode
import com.memorandum.app.reminder.NotificationHelper
import com.memorandum.app.ui.MemoUiState
import com.memorandum.app.ui.MemoViewModel
import com.memorandum.app.ui.theme.MemoColors
import com.memorandum.app.widget.MemoGlanceWidget

/**
 * 设置页：外观、桌面小组件、提醒、关于。
 * 权限未开启时会直接给出「去开启」入口，跳转到系统对应的设置页。
 */
@Composable
fun SettingsScreen(
    state: MemoUiState,
    viewModel: MemoViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = MemoColors.current

    var canPost by remember { mutableStateOf(NotificationHelper.canPostNotifications(context, refresh = true)) }
    var canExact by remember { mutableStateOf(canScheduleExact(context)) }
    var canFullScreen by remember { mutableStateOf(canUseFullScreen(context)) }
    var showWidgetGuide by remember { mutableStateOf(false) }
    var widgetRows by remember { mutableIntStateOf(UserPreferences.get(context).widgetMaxRows.value) }

    // 从系统设置返回后重新读取权限状态
    LaunchedEffect(Unit) {
        canPost = NotificationHelper.canPostNotifications(context, refresh = true)
        canExact = canScheduleExact(context)
        canFullScreen = canUseFullScreen(context)
    }

    if (showWidgetGuide) {
        AlertDialog(
            onDismissRequest = { showWidgetGuide = false },
            title = { Text(context.getString(R.string.widget_guide_title)) },
            text = {
                Column {
                    Text(context.getString(R.string.widget_guide_step1))
                    Spacer(Modifier.height(6.dp))
                    Text(context.getString(R.string.widget_guide_step2))
                    Spacer(Modifier.height(6.dp))
                    Text(context.getString(R.string.widget_guide_step3))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = context.getString(R.string.widget_guide_extra),
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showWidgetGuide = false }) { Text(context.getString(R.string.ok)) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // 顶部导航
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = context.getString(R.string.close),
                    tint = colors.textPrimary
                )
            }
            Text(
                text = context.getString(R.string.settings_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---------- 外观 ----------
            SectionCard(title = context.getString(R.string.section_appearance)) {
                SettingLabel(context.getString(R.string.theme_mode))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SegmentedChip(
                        text = context.getString(R.string.theme_system),
                        selected = state.themeMode == ThemeMode.SYSTEM
                    ) { viewModel.setThemeMode(ThemeMode.SYSTEM) }
                    SegmentedChip(
                        text = context.getString(R.string.theme_light),
                        selected = state.themeMode == ThemeMode.LIGHT
                    ) { viewModel.setThemeMode(ThemeMode.LIGHT) }
                    SegmentedChip(
                        text = context.getString(R.string.theme_dark),
                        selected = state.themeMode == ThemeMode.DARK
                    ) { viewModel.setThemeMode(ThemeMode.DARK) }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = colors.divider)
                SwitchRow(
                    label = context.getString(R.string.settings_time_24),
                    desc = context.getString(R.string.settings_time_24_desc),
                    checked = state.use24Hour,
                    onChange = { viewModel.set24Hour(it) }
                )
            }

            // ---------- 小组件 ----------
            SectionCard(title = context.getString(R.string.section_widget)) {
                ClickRow(
                    label = context.getString(R.string.settings_widget_guide),
                    desc = context.getString(R.string.settings_widget_guide_desc)
                ) {
                    val manager = AppWidgetManager.getInstance(context)
                    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        manager.isRequestPinAppWidgetSupported
                    if (supported) {
                        val provider = ComponentName(context, MemoGlanceWidget::class.java)
                        runCatching { manager.requestPinAppWidget(provider, null, null) }
                            .onFailure { showWidgetGuide = true }
                    } else {
                        showWidgetGuide = true
                    }
                }
                HorizontalDivider(color = colors.divider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = context.getString(R.string.settings_widget_max),
                        fontSize = 14.sp,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Stepper(value = widgetRows, min = 2, max = 10) {
                        widgetRows = it
                        viewModel.setWidgetMaxRows(it)
                    }
                }
            }

            // ---------- 提醒 ----------
            SectionCard(title = context.getString(R.string.section_reminder)) {
                SwitchRow(
                    label = context.getString(R.string.settings_reminder),
                    desc = context.getString(R.string.settings_reminder_desc),
                    checked = state.reminderEnabled,
                    onChange = { viewModel.setReminderEnabled(it) }
                )
                HorizontalDivider(color = colors.divider)
                SwitchRow(
                    label = context.getString(R.string.settings_fullscreen),
                    desc = context.getString(R.string.settings_fullscreen_desc),
                    checked = state.fullScreenReminder,
                    onChange = { viewModel.setFullScreenReminder(it) }
                )
                HorizontalDivider(color = colors.divider)
                PermissionRow(
                    label = context.getString(R.string.settings_notification_perm),
                    granted = canPost,
                    grantedText = context.getString(R.string.settings_notification_perm_granted),
                    deniedText = context.getString(R.string.settings_notification_perm_denied)
                ) { openNotificationSettings(context) }
                HorizontalDivider(color = colors.divider)
                PermissionRow(
                    label = context.getString(R.string.settings_exact_alarm),
                    granted = canExact,
                    grantedText = context.getString(R.string.settings_exact_alarm_granted),
                    deniedText = context.getString(R.string.settings_exact_alarm_denied)
                ) { openExactAlarmSettings(context) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    HorizontalDivider(color = colors.divider)
                    PermissionRow(
                        label = context.getString(R.string.settings_fullscreen_perm),
                        granted = canFullScreen,
                        grantedText = context.getString(R.string.settings_fullscreen_perm_granted),
                        deniedText = context.getString(R.string.settings_fullscreen_perm_denied)
                    ) { openFullScreenIntentSettings(context) }
                }
                HorizontalDivider(color = colors.divider)
                Text(
                    text = context.getString(R.string.settings_battery_hint),
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
                HorizontalDivider(color = colors.divider)
                ClickRow(
                    label = context.getString(R.string.settings_test_reminder),
                    desc = context.getString(R.string.settings_test_toast)
                ) { viewModel.testReminder() }
            }

            // ---------- 关于 ----------
            SectionCard(title = context.getString(R.string.section_about)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = context.getString(R.string.settings_version),
                        fontSize = 14.sp,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(text = BuildConfig.VERSION_NAME, fontSize = 13.sp, color = colors.textSecondary)
                }
                HorizontalDivider(color = colors.divider)
                Text(
                    text = context.getString(R.string.settings_storage),
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val colors = MemoColors.current
    Column {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    val colors = MemoColors.current
    Text(
        text = text,
        fontSize = 14.sp,
        color = colors.textPrimary,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun SwitchRow(label: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MemoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontSize = 14.sp, color = colors.textPrimary)
            if (desc.isNotBlank()) {
                Text(text = desc, fontSize = 12.sp, color = colors.textSecondary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ClickRow(label: String, desc: String, onClick: () -> Unit) {
    val colors = MemoColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 12.dp)
    ) {
        Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.primary)
        if (desc.isNotBlank()) {
            Text(text = desc, fontSize = 12.sp, color = colors.textSecondary)
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    grantedText: String,
    deniedText: String,
    onOpen: () -> Unit
) {
    val colors = MemoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontSize = 14.sp, color = colors.textPrimary)
            Text(
                text = if (granted) grantedText else deniedText,
                fontSize = 12.sp,
                color = if (granted) colors.success else colors.error
            )
        }
        if (!granted) {
            TextButton(onClick = onOpen) { Text("去开启") }
        }
    }
}

@Composable
private fun SegmentedChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MemoColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.primary else colors.surfaceVariant)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            color = if (selected) Color.White else colors.textPrimary
        )
    }
}

@Composable
private fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    val colors = MemoColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepBox("−") { if (value > min) onChange(value - 1) }
        Text(
            text = "$value",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        StepBox("+") { if (value < max) onChange(value + 1) }
    }
}

@Composable
private fun StepBox(label: String, onClick: () -> Unit) {
    val colors = MemoColors.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surfaceVariant)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, fontSize = 18.sp, color = colors.primary)
    }
}

// ---------------- 系统权限检查与跳转 ----------------

private fun canScheduleExact(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return am.canScheduleExactAlarms()
}

private fun canUseFullScreen(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
    return NotificationManagerCompat.from(context).canUseFullScreenIntent()
}

private fun openNotificationSettings(context: Context) {
    val opened = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.onFailure { openNotificationSettings(context) }
}

private fun openFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.onFailure { openNotificationSettings(context) }
}
