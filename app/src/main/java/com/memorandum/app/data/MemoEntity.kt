package com.memorandum.app.data

/**
 * 一条待办事项。
 *
 * 本项目使用系统自带的 SQLiteOpenHelper 存储，不需要任何注解框架。
 *
 * 状态分四步，和电脑版保持一致：
 *
 * 1. 未完成：`done = false`
 * 2. 已完成但还在主界面：点圆点后 `done = true`、`archived = false` —— 划线变灰、留在原位
 * 3. 已回收（过往记录）：点右上角 ✓ 一键回收后 `archived = true` —— 从主界面移出
 * 4. 已删除（回收站）：点删除后 `deleted = true` —— 可在回收站里恢复或彻底删除
 *
 * @property timeAt 设定的执行时间（毫秒时间戳）；0 表示「暂不设定时间」。
 * @property doneAt 完成时间（点圆点那一刻）。
 * @property archived 是否已回收进「过往记录」。
 * @property deleted 是否已删除（在回收站里）。
 */
data class MemoEntity(
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val timeAt: Long = 0L,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val doneAt: Long = 0L,
    /** 手动排序时的位置，数值越小越靠前。 */
    val position: Int = 0,
    /** 已提醒过的提醒时间点，避免同一时间重复弹提醒。 */
    val notifiedFor: Long = 0L,
    /** 是否已回收进「过往记录」。 */
    val archived: Boolean = false,
    /** 是否已删除进「回收站」。 */
    val deleted: Boolean = false,
    /** 删除时间。 */
    val deletedAt: Long = 0L
) {
    val hasTime: Boolean get() = timeAt > 0L

    /** 还在主界面上（未回收、未删除）。 */
    val onMain: Boolean get() = !archived && !deleted

    /** 主界面上「已完成但还没回收」。 */
    val doneOnMain: Boolean get() = done && !archived && !deleted
}
