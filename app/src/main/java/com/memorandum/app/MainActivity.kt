package com.memorandum.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.memorandum.app.data.UserPreferences
import com.memorandum.app.reminder.NotificationHelper
import com.memorandum.app.ui.MemoApp
import com.memorandum.app.ui.MemoViewModel
import com.memorandum.app.ui.theme.MemorandumTheme

/**
 * 应用主界面。
 *
 * Android 13+ 启动时申请通知权限；每次回到前台都会重新同步系统的 24 小时制设置。
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MemoViewModel by viewModels()

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 结果会实时反映在设置页，无需额外处理 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.createChannels(this)
        requestNotificationPermissionIfNeeded()

        setContent {
            val state by viewModel.uiState.collectAsState()
            MemorandumTheme(themeMode = state.themeMode) {
                MemoApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.syncSystemTimeFormat()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted && !UserPreferences.get(this).notificationPermissionAsked()) {
            UserPreferences.get(this).markNotificationPermissionAsked()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_OPEN_MEMO_ID = "extra_open_memo_id"
        private const val EXTRA_NEW_MEMO = "extra_new_memo"

        /** 打开应用，直接开始记一条新事项（桌面小组件的「＋」）。 */
        fun intentForNew(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_NEW_MEMO, true)
            }

        /** 打开应用查看全部事项。 */
        fun intentForList(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
    }
}
