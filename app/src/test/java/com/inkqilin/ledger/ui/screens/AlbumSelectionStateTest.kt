package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.AlbumPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 相册多选回归测试（纯 JVM，无需设备、无需 Compose UI 测试依赖）。
 *
 * 用合成照片（不读磁盘、不碰数据库、不依赖当前时钟）驱动 AlbumScreen 既有的四个多选行为：
 * 1. 长按进入：非选择态长按某张 → 只选中该张；
 * 2. 追加选择：选择态点按另一张 → 追加；再点一次 → 移除；
 * 3. 全选 / 取消全选：全选选中当前全部照片；已全选时再点 → 清空但**仍停留在选择态**（工具条不消失）；
 * 4. 取消最后一项退出：移除最后一张已选照片 → 自动退出选择态。
 */
class AlbumSelectionStateTest {

    /** 合成照片：仅 id 参与多选，uri / 时间固定，避免任何环境依赖。 */
    private fun syntheticPhotos(count: Int): List<AlbumPhoto> =
        (1..count).map { index ->
            AlbumPhoto(
                id = index.toLong(),
                uri = "file:///synthetic/album/photo-$index.jpg",
                note = "",
                createdAt = 1_700_000_000_000L + index
            )
        }

    private fun idsOf(photos: List<AlbumPhoto>): List<Long> = photos.map { it.id }

    @Test
    fun initialState_isNotSelectingAndEmpty() {
        val state = AlbumSelectionState()
        assertFalse(state.isSelecting)
        assertTrue(state.selectedIds.isEmpty())
    }

    @Test
    fun longPress_entersSelectionWithOnlyPressedPhoto() {
        val photos = syntheticPhotos(4)
        val state = AlbumSelectionState().LongPress(photos[1].id)
        assertTrue("长按应进入选择态", state.isSelecting)
        assertEquals(setOf(photos[1].id), state.selectedIds)
    }

    @Test
    fun longPress_whileSelecting_keepsCurrentSelection() {
        val photos = syntheticPhotos(4)
        val state = AlbumSelectionState()
            .LongPress(photos[0].id)
            .LongPress(photos[2].id)
        assertTrue(state.isSelecting)
        assertEquals(setOf(photos[0].id), state.selectedIds)
    }

    @Test
    fun tapInSelection_appendsThenRemovesSinglePhoto() {
        val photos = syntheticPhotos(4)
        var state = AlbumSelectionState().LongPress(photos[0].id)

        state = state.Toggle(photos[2].id)
        assertEquals(setOf(photos[0].id, photos[2].id), state.selectedIds)

        state = state.Toggle(photos[0].id)
        assertEquals(setOf(photos[2].id), state.selectedIds)
        assertTrue("仍有选中项时应保持选择态", state.isSelecting)
    }

    @Test
    fun tapOutsideSelection_doesNotChangeSelectionState() {
        val photos = syntheticPhotos(2)
        val state = AlbumSelectionState().Toggle(photos[0].id)
        assertFalse("非选择态点按走查看器，不应进入多选", state.isSelecting)
        assertTrue(state.selectedIds.isEmpty())
    }

    @Test
    fun selectAll_selectsEveryVisiblePhoto() {
        val photos = syntheticPhotos(5)
        val state = AlbumSelectionState()
            .LongPress(photos[0].id)
            .ToggleSelectAll(idsOf(photos))
        assertTrue(state.isSelecting)
        assertEquals(idsOf(photos).toSet(), state.selectedIds)
    }

    @Test
    fun selectAllAgain_clearsSelectionButStaysInSelectionMode() {
        val photos = syntheticPhotos(5)
        val allSelected = AlbumSelectionState()
            .LongPress(photos[0].id)
            .ToggleSelectAll(idsOf(photos))

        val cleared = allSelected.ToggleSelectAll(idsOf(photos))
        assertTrue("取消全选沿用现有工具条行为：仍留在选择态", cleared.isSelecting)
        assertTrue(cleared.selectedIds.isEmpty())
    }

    @Test
    fun selectAllOutsideSelectionMode_isNoOp() {
        val photos = syntheticPhotos(3)
        val state = AlbumSelectionState().ToggleSelectAll(idsOf(photos))
        assertFalse(state.isSelecting)
        assertTrue(state.selectedIds.isEmpty())
    }

    @Test
    fun removingLastSelectedPhoto_exitsSelectionMode() {
        val photos = syntheticPhotos(3)
        var state = AlbumSelectionState().LongPress(photos[2].id)
        state = state.Toggle(photos[0].id)
        state = state.Toggle(photos[2].id)
        assertTrue(state.isSelecting)

        state = state.Toggle(photos[0].id)
        assertFalse("取消最后一项应退出多选", state.isSelecting)
        assertTrue(state.selectedIds.isEmpty())
    }

    @Test
    fun reset_exitsSelectionModeAndClearsSelection() {
        val photos = syntheticPhotos(3)
        val state = AlbumSelectionState()
            .LongPress(photos[0].id)
            .Toggle(photos[1].id)
            .Reset()
        assertFalse(state.isSelecting)
        assertTrue(state.selectedIds.isEmpty())
    }
}
