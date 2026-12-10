package com.memorandum.app.data

import android.content.Context
import android.text.format.DateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 主题模式。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 用户的个性化设置，使用系统 SharedPreferences 保存。 */
class UserPreferences private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _sortMode = MutableStateFlow(readSortMode())
    val sortMode: StateFlow<SortMode> = _sortMode.asStateFlow()

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _use24Hour = MutableStateFlow(read24Hour())
    val use24Hour: StateFlow<Boolean> = _use24Hour.asStateFlow()

    private val _showDone = MutableStateFlow(prefs.getBoolean(KEY_SHOW_DONE, true))
    val showDone: StateFlow<Boolean> = _showDone.asStateFlow()

    private val _reminderEnabled = MutableStateFlow(prefs.getBoolean(KEY_REMINDER, true))
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled.asStateFlow()

    private val _fullScreenReminder = MutableStateFlow(prefs.getBoolean(KEY_FULLSCREEN, true))
    val fullScreenReminder: StateFlow<Boolean> = _fullScreenReminder.asStateFlow()

    private val _widgetMaxRows = MutableStateFlow(prefs.getInt(KEY_WIDGET_ROWS, 6))
    val widgetMaxRows: StateFlow<Int> = _widgetMaxRows.asStateFlow()

    fun setSortMode(mode: SortMode) {
        prefs.edit().putString(KEY_SORT, mode.name).apply()
        _sortMode.value = mode
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun set24Hour(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_24H, enabled).apply()
        _use24Hour.value = enabled
    }

    fun setShowDone(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_DONE, show).apply()
        _showDone.value = show
    }

    fun setReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMINDER, enabled).apply()
        _reminderEnabled.value = enabled
    }

    fun setFullScreenReminder(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FULLSCREEN, enabled).apply()
        _fullScreenReminder.value = enabled
    }

    fun setWidgetMaxRows(rows: Int) {
        val safe = rows.coerceIn(2, 10)
        prefs.edit().putInt(KEY_WIDGET_ROWS, safe).apply()
        _widgetMaxRows.value = safe
    }

    /** 是否已经问过通知权限（避免每次打开都弹）。 */
    fun notificationPermissionAsked(): Boolean = prefs.getBoolean(KEY_ASKED_NOTIF, false)

    fun markNotificationPermissionAsked() {
        prefs.edit().putBoolean(KEY_ASKED_NOTIF, true).apply()
    }
    /** 用户是否显式设置过 24 小时制。 */
    fun has24HourPreference(): Boolean = prefs.contains(KEY_24H)

    /** 是否使用 24 小时制显示时间。 */
    fun is24Hour(): Boolean = _use24Hour.value

    /** 系统设置变化后同步"跟随系统"的时间格式。 */
    fun syncSystemTimeFormat() {
        if (!has24HourPreference()) {
            _use24Hour.value = DateFormat.is24HourFormat(appContext)
        }
    }

    private fun readSortMode(): SortMode =
        prefs.getString(KEY_SORT, null)?.let { name ->
            SortMode.entries.firstOrNull { it.name == name }
        } ?: SortMode.NONE

    private fun readThemeMode(): ThemeMode =
        prefs.getString(KEY_THEME, null)?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.SYSTEM

    /** 未设置时跟随系统的 24 小时制开关。 */
    private fun read24Hour(): Boolean = if (prefs.contains(KEY_24H)) {
        prefs.getBoolean(KEY_24H, true)
    } else {
        DateFormat.is24HourFormat(appContext)
    }

    companion object {
        private const val KEY_SORT = "sort_mode"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_24H = "use_24h"
        private const val KEY_SHOW_DONE = "show_done"
        private const val KEY_REMINDER = "reminder_enabled"
        private const val KEY_FULLSCREEN = "fullscreen_reminder"
        private const val KEY_WIDGET_ROWS = "widget_rows"
        private const val KEY_ASKED_NOTIF = "asked_notification"

        @Volatile
        private var instance: UserPreferences? = null

        fun get(context: Context): UserPreferences =
            instance ?: synchronized(this) {
                instance ?: UserPreferences(context).also { instance = it }
            }
    }
}
