package com.memorandum.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * 备忘录本地存储。
 *
 * 直接使用系统自带的 SQLiteOpenHelper：零第三方依赖、零注解处理，
 * 任何 Android Studio 版本打开都能立刻编译，数据全部保存在本机。
 * 数据变化会推送到 [memos] 数据流，界面与桌面小组件据此实时刷新。
 */
class MemoRepository private constructor(context: Context) {

    private val helper = DbHelper(context.applicationContext)

    private val changeSignal = MutableStateFlow(0L)

    /** 所有事项的实时数据流。 */
    val memos: Flow<List<MemoEntity>> = changeSignal
        .map { queryAll() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    val activeMemos: Flow<List<MemoEntity>> = memos.map { list -> list.filter { !it.done } }

    /** 最近一次写入的数据变更计数，供桌面小组件判断是否需要刷新。 */
    val version: Flow<Long> = changeSignal

    suspend fun get(id: Long): MemoEntity? = withContext(Dispatchers.IO) {
        helper.readableDatabase.query(
            TABLE, null, "id = ?", arrayOf(id.toString()), null, null, null
        ).use { c -> if (c.moveToFirst()) c.toMemo() else null }
    }

    suspend fun getAll(): List<MemoEntity> = withContext(Dispatchers.IO) { queryAll() }

    suspend fun add(
        title: String,
        note: String = "",
        timeAt: Long = 0L
    ): Long = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val position = (queryAll().maxOfOrNull { it.position } ?: -1) + 1
        val values = ContentValues().apply {
            put("title", title.trim())
            put("note", note.trim())
            put("time_at", timeAt)
            put("done", 0)
            put("created_at", System.currentTimeMillis())
            put("done_at", 0L)
            put("position", position)
            put("notified_for", 0L)
        }
        val id = db.insert(TABLE, null, values)
        bump()
        id
    }

    suspend fun update(memo: MemoEntity) = withContext(Dispatchers.IO) {
        helper.writableDatabase.update(
            TABLE,
            ContentValues().apply {
                put("title", memo.title.trim())
                put("note", memo.note.trim())
                put("time_at", memo.timeAt)
                put("notified_for", memo.notifiedFor)
            },
            "id = ?",
            arrayOf(memo.id.toString())
        )
        bump()
    }

    suspend fun setDone(id: Long, done: Boolean) = withContext(Dispatchers.IO) {
        helper.writableDatabase.update(
            TABLE,
            ContentValues().apply {
                put("done", if (done) 1 else 0)
                put("done_at", if (done) System.currentTimeMillis() else 0L)
            },
            "id = ?",
            arrayOf(id.toString())
        )
        bump()
    }

    suspend fun toggleDone(id: Long) = withContext(Dispatchers.IO) {
        val current = get(id) ?: return@withContext
        setDone(id, !current.done)
    }

    /** 删除：移入回收站（不是彻底删除，可在回收站恢复）。 */
    suspend fun delete(id: Long): Unit = withContext(Dispatchers.IO) {
        helper.writableDatabase.update(
            TABLE,
            ContentValues().apply {
                put("deleted", 1)
                put("deleted_at", System.currentTimeMillis())
                put("archived", 0)
            },
            "id = ?",
            arrayOf(id.toString())
        )
        bump()
    }

    /** 恢复一条刚被删除的事项（用于"撤销删除"）。 */
    suspend fun restore(memo: MemoEntity) = withContext(Dispatchers.IO) {
        helper.writableDatabase.update(
            TABLE,
            memoToValues(memo),
            "id = ?",
            arrayOf(memo.id.toString())
        )
        bump()
    }

    /** 一键回收：把主界面上已完成（划线）的事项收进「过往记录」。 */
    suspend fun archiveDone(): Int = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("archived", 1) }
        val count = helper.writableDatabase.update(
            TABLE, values, "done = 1 AND archived = 0 AND deleted = 0", null
        )
        bump()
        count
    }

    /** 从「过往记录」恢复（放回主界面，仍是已完成划线状态）。 */
    suspend fun unarchive(id: Long): Unit = withContext(Dispatchers.IO) {
        helper.writableDatabase.update(
            TABLE, ContentValues().apply { put("archived", 0) }, "id = ?", arrayOf(id.toString())
        )
        bump()
    }

    /** 从回收站恢复。 */
    suspend fun undelete(id: Long): Unit = withContext(Dispatchers.IO) {
        helper.writableDatabase.update(
            TABLE,
            ContentValues().apply { put("deleted", 0); put("deleted_at", 0L) },
            "id = ?",
            arrayOf(id.toString())
        )
        bump()
    }

    /** 彻底删除某条（回收站里点彻底删除时使用）。 */
    suspend fun purge(id: Long): Unit = withContext(Dispatchers.IO) {
        helper.writableDatabase.delete(TABLE, "id = ?", arrayOf(id.toString()))
        bump()
    }

    /** 清空「过往记录」（只清已回收的，主界面上的不动）。 */
    suspend fun clearArchived(): Unit = withContext(Dispatchers.IO) {
        helper.writableDatabase.delete(TABLE, "archived = 1", null)
        bump()
    }

    /** 清空回收站。 */
    suspend fun clearDeleted(): Unit = withContext(Dispatchers.IO) {
        helper.writableDatabase.delete(TABLE, "deleted = 1", null)
        bump()
    }

    /** 调整两两相邻的元素顺序，用于手动排序。 */
    suspend fun swapPositions(a: MemoEntity, b: MemoEntity) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.update(TABLE, ContentValues().apply { put("position", b.position) }, "id = ?", arrayOf(a.id.toString()))
            db.update(TABLE, ContentValues().apply { put("position", a.position) }, "id = ?", arrayOf(b.id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        bump()
    }

    /** 把列表重排为新的顺序（从 0 开始依次编号）。 */
    suspend fun reorder(ordered: List<MemoEntity>) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            ordered.forEachIndexed { index, memo ->
                db.update(
                    TABLE,
                    ContentValues().apply { put("position", index) },
                    "id = ?",
                    arrayOf(memo.id.toString())
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        bump()
    }

    /**
     * 取出"时间已到、尚未标记已提醒"的未完成事项，并写入已提醒标记，
     * 保证同一时间点不会重复提醒。
     */
    suspend fun takeDue(now: Long, windowMs: Long = 30_000L): List<MemoEntity> =
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val due = db.query(
                TABLE,
                null,
                "done = 0 AND deleted = 0 AND time_at > 0 AND time_at <= ? AND notified_for <> time_at",
                arrayOf((now + windowMs).toString()),
                null,
                null,
                "time_at ASC"
            ).use { c ->
                buildList { while (c.moveToNext()) add(c.toMemo()) }
            }
            due.forEach { memo ->
                db.update(
                    TABLE,
                    ContentValues().apply { put("notified_for", memo.timeAt) },
                    "id = ?",
                    arrayOf(memo.id.toString())
                )
            }
            if (due.isNotEmpty()) bump()
            due
        }

    /** 修改提醒时间后，把"已提醒"状态重置，让新时间点可以再次提醒。 */
    suspend fun resetNotification(id: Long) = withContext(Dispatchers.IO) {
        helper.writableDatabase.update(
            TABLE,
            ContentValues().apply { put("notified_for", 0L) },
            "id = ?",
            arrayOf(id.toString())
        )
        bump()
    }

    private fun bump() {
        changeSignal.value = System.currentTimeMillis() * 1000 + (changeSignal.value % 1000 + 1)
    }

    private fun queryAll(): List<MemoEntity> {
        helper.readableDatabase.query(
            TABLE, null, null, null, null, null, "id ASC"
        ).use { c ->
            return buildList { while (c.moveToNext()) add(c.toMemo()) }
        }
    }

    private fun Cursor.toMemo(): MemoEntity = MemoEntity(
        id = getLong(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        note = getString(getColumnIndexOrThrow("note")) ?: "",
        timeAt = getLong(getColumnIndexOrThrow("time_at")),
        done = getInt(getColumnIndexOrThrow("done")) == 1,
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
        doneAt = getLong(getColumnIndexOrThrow("done_at")),
        position = getInt(getColumnIndexOrThrow("position")),
        notifiedFor = getLong(getColumnIndexOrThrow("notified_for")),
        archived = getInt(getColumnIndexOrThrow("archived")) == 1,
        deleted = getInt(getColumnIndexOrThrow("deleted")) == 1,
        deletedAt = getLong(getColumnIndexOrThrow("deleted_at"))
    )

    private fun memoToValues(memo: MemoEntity): ContentValues = ContentValues().apply {
        put("title", memo.title)
        put("note", memo.note)
        put("time_at", memo.timeAt)
        put("done", if (memo.done) 1 else 0)
        put("created_at", memo.createdAt)
        put("done_at", memo.doneAt)
        put("position", memo.position)
        put("notified_for", memo.notifiedFor)
        put("archived", if (memo.archived) 1 else 0)
        put("deleted", if (memo.deleted) 1 else 0)
        put("deleted_at", memo.deletedAt)
    }

    private class DbHelper(context: Context) :
        SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    note TEXT NOT NULL DEFAULT '',
                    time_at INTEGER NOT NULL DEFAULT 0,
                    done INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL DEFAULT 0,
                    done_at INTEGER NOT NULL DEFAULT 0,
                    position INTEGER NOT NULL DEFAULT 0,
                    notified_for INTEGER NOT NULL DEFAULT 0,
                    archived INTEGER NOT NULL DEFAULT 0,
                    deleted INTEGER NOT NULL DEFAULT 0,
                    deleted_at INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_memo_done ON $TABLE(done)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_memo_time ON $TABLE(time_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_memo_archived ON $TABLE(archived)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_memo_deleted ON $TABLE(deleted)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 1) onCreate(db)
            if (oldVersion < 2) {
                // 第 2 版：新增「已回收 / 已删除」状态；旧数据里的已完成一律视为已回收
                db.execSQL("ALTER TABLE $TABLE ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE $TABLE ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE $TABLE ADD COLUMN deleted_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE $TABLE SET archived = 1 WHERE done = 1")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_memo_archived ON $TABLE(archived)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_memo_deleted ON $TABLE(deleted)")
            }
        }
    }

    companion object {
        private const val DB_NAME = "memorandum.db"
        private const val DB_VERSION = 2
        private const val TABLE = "memos"

        @Volatile
        private var instance: MemoRepository? = null

        fun get(context: Context): MemoRepository =
            instance ?: synchronized(this) {
                instance ?: MemoRepository(context).also { instance = it }
            }
    }
}
