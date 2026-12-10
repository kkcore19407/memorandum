package com.memorandum.app.ui.recycle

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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

/**
 * 回收站。
 *
 * 删除的任务先放在这里：可以搜索查找、恢复，或者彻底删除 / 清空。
 */
@Composable
fun RecycleScreen(viewModel: MemoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = MemoColors.current
    val deleted by viewModel.deletedMemos.collectAsState()
    var query by remember { mutableStateOf("") }
    var pendingPurge by remember { mutableStateOf<MemoEntity?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }

    val list = if (query.isBlank()) deleted else deleted.filter {
        it.title.contains(query, ignoreCase = true) || it.note.contains(query, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = context.getString(R.string.recycle_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = if (deleted.isEmpty()) context.getString(R.string.recycle_empty)
                    else if (query.isBlank()) context.getString(R.string.recycle_count, deleted.size)
                    else context.getString(R.string.recycle_found, list.size, deleted.size),
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
            if (deleted.isNotEmpty()) {
                Text(
                    text = context.getString(R.string.recycle_empty_all),
                    fontSize = 12.sp,
                    color = colors.error,
                    modifier = Modifier
                        .clickable { confirmEmpty = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(context.getString(R.string.recycle_search_hint), fontSize = 13.sp) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(Modifier.height(8.dp))

        if (list.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = context.getString(
                        if (query.isBlank()) R.string.recycle_empty else R.string.recycle_search_none
                    ),
                    fontSize = 15.sp,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = context.getString(R.string.recycle_empty_hint),
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { memo ->
                    RecycleRow(
                        memo = memo,
                        onRestore = { viewModel.undelete(memo) },
                        onPurge = { pendingPurge = memo }
                    )
                }
            }
        }
    }

    pendingPurge?.let { memo ->
        AlertDialog(
            onDismissRequest = { pendingPurge = null },
            title = { Text(context.getString(R.string.recycle_purge)) },
            text = { Text(context.getString(R.string.recycle_purge_confirm, memo.title)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.purge(memo)
                    pendingPurge = null
                }) { Text(context.getString(R.string.confirm), color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPurge = null }) { Text(context.getString(R.string.cancel)) }
            }
        )
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text(context.getString(R.string.recycle_empty_all)) },
            text = { Text(context.getString(R.string.recycle_clear_confirm, deleted.size)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearDeleted()
                    confirmEmpty = false
                }) { Text(context.getString(R.string.confirm), color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text(context.getString(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun RecycleRow(memo: MemoEntity, onRestore: () -> Unit, onPurge: () -> Unit) {
    val colors = MemoColors.current
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
        if (memo.deletedAt > 0) {
            Text(
                text = TimeFormats.shortDate(memo.deletedAt),
                fontSize = 11.sp,
                color = colors.textSecondary
            )
            Spacer(Modifier.width(10.dp))
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceVariant)
                .clickable { onRestore() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(text = context.getString(R.string.recycle_restore), fontSize = 12.sp, color = colors.primary)
        }
        IconButton(onClick = onPurge, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.textSecondary
            )
        }
    }
    HorizontalDivider(color = colors.divider.copy(alpha = 0.6f), modifier = Modifier.padding(start = 16.dp))
}
