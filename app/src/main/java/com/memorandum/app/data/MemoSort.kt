package com.memorandum.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 排序方式（用户可在界面里自由选择，默认关闭自动排序）。 */
enum class SortMode {
    /** 不排序：按记录先后平铺显示，用户自己按顺序记即可。 */
    NONE,

    /** 按设定时间自动排序：最早要做的排最前，未定时间的排最后。 */
    BY_TIME,

    /** 按添加顺序：最新添加的排最前。 */
    BY_CREATED,

    /** 手动排序：用户通过上下箭头自行调整。 */
    MANUAL
}

/**
 * 界面展示用的排序逻辑，纯函数、可单测。
 *
 * 统一规则：已完成的一律排在未完成之后（这样完成一条时它会平滑地下移，不会让整列跳动）。
 *
 * - [SortMode.NONE]：不打乱用户记下的先后顺序；
 * - [SortMode.BY_TIME]：未完成组按时间从早到晚，未定时间的排最后；
 * - [SortMode.BY_CREATED]：最新添加的在前；
 * - [SortMode.MANUAL]：按用户上调下移后保存的位置。
 */
object MemoSort {
    /**
     * 主界面排序。
     *
     * 已完成的任务**不再排到后面**：它完成时就停在原来的位置（划线变灰），
     * 只有未完成项之间会按用户选择的规则重新排序。已回收/已删除的不参与。
     */
    fun sort(items: List<MemoEntity>, mode: SortMode): List<MemoEntity> {
        val onMain = items.filter { it.onMain }
        return when (mode) {
            SortMode.NONE -> onMain.sortedBy { it.id }

            SortMode.BY_TIME, SortMode.BY_CREATED, SortMode.MANUAL -> {
                val base = onMain.sortedBy { it.id }
                val undone = base.filterNot { it.done }
                val ordered = when (mode) {
                    SortMode.BY_TIME -> undone.sortedWith(
                        compareBy<MemoEntity> { if (it.hasTime) it.timeAt else Long.MAX_VALUE }
                            .thenBy { it.createdAt }
                            .thenBy { it.id }
                    )
                    SortMode.BY_CREATED -> undone.sortedWith(
                        compareByDescending<MemoEntity> { it.createdAt }.thenByDescending { it.id }
                    )
                    else -> undone.sortedWith(
                        compareBy<MemoEntity> { it.position }.thenBy { it.createdAt }
                    )
                }
                // 把排好的未完成项依次放回它们原本占据的位置，已完成项原地不动
                val queue = ArrayDeque(ordered)
                base.map { if (it.done) it else queue.removeFirst() }
            }
        }
    }

    /** 「过往记录」里的任务：按完成时间从新到旧。 */
    fun archived(items: List<MemoEntity>): List<MemoEntity> =
        items.filter { it.archived && !it.deleted }
            .sortedWith(compareByDescending<MemoEntity> { it.doneAt }.thenByDescending { it.id })

    /** 「回收站」里的任务：按删除时间从新到旧。 */
    fun deleted(items: List<MemoEntity>): List<MemoEntity> =
        items.filter { it.deleted }
            .sortedWith(compareByDescending<MemoEntity> { it.deletedAt }.thenByDescending { it.id })

    /** 下次手动排序的初始位置（追加到末尾）。 */
    fun nextPosition(items: List<MemoEntity>): Int =
        (items.maxOfOrNull { it.position } ?: -1) + 1
}

fun Flow<List<MemoEntity>>.sortedBy(mode: SortMode): Flow<List<MemoEntity>> =
    map { MemoSort.sort(it, mode) }
