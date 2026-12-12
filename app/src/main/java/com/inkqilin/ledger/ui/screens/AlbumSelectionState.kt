package com.inkqilin.ledger.ui.screens

/**
 * 相册多选状态的纯逻辑层（无 Compose / Android 依赖，可 JVM 单测）。
 *
 * 只做「状态 → 状态」的转换，逐条对齐 AlbumScreen 既有行为，不改界面、不改删除与存储流程：
 * - [LongPress]：非选择态长按某张 → 进入选择态且仅选中该张；已处于选择态时长按不改变任何状态；
 * - [Toggle]：选择态点按 → 追加或移除该张；移除后为空则自动退出选择态（取消最后一项退出）；
 * - [ToggleSelectAll]：已选数量等于当前照片数 → 清空但仍停留在选择态（与工具条「全选 / 取消全选」一致），
 *   否则选中当前全部照片；
 * - [Reset]：工具条关闭按钮、批量删除完成后 → 清空并退出选择态。
 *
 * 非选择态时 [selectedIds] 为空；取消全选会清空但仍留在选择态，与原有实现一致。
 */
internal data class AlbumSelectionState(
    val isSelecting: Boolean = false,
    val selectedIds: Set<Long> = emptySet()
) {
    /** 长按进入多选：非选择态下长按只选中被长按的那张；选择态中的长按是空操作。 */
    fun LongPress(id: Long): AlbumSelectionState =
        if (isSelecting) this else AlbumSelectionState(isSelecting = true, selectedIds = setOf(id))

    /** 选择态点按：切换该张的选中状态；清空后退出选择态。非选择态点按交给查看器，多选状态不变。 */
    fun Toggle(id: Long): AlbumSelectionState {
        if (!isSelecting) return this
        val next = if (id in selectedIds) selectedIds - id else selectedIds + id
        return AlbumSelectionState(isSelecting = next.isNotEmpty(), selectedIds = next)
    }

    /** 全选 / 取消全选：仅在选择态内生效；已全选则清空（仍留在选择态），否则全选。 */
    fun ToggleSelectAll(allIds: List<Long>): AlbumSelectionState {
        if (!isSelecting) return this
        return if (selectedIds.size == allIds.size) {
            copy(selectedIds = emptySet())
        } else {
            AlbumSelectionState(isSelecting = true, selectedIds = allIds.toSet())
        }
    }

    /** 关闭工具条 / 批量删除完成后：清空并退出选择态。 */
    fun Reset(): AlbumSelectionState = AlbumSelectionState()
}
