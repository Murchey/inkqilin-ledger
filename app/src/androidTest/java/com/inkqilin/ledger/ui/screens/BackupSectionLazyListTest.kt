package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.util.CosConfig
import com.inkqilin.ledger.util.CosObjectMeta
import com.inkqilin.ledger.util.WebDavConfig
import com.inkqilin.ledger.util.WebDavObjectMeta
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * 备份页列表视口回归：
 * - 设置卡与标题是普通 item，长列表底部时已经滚出组合；
 * - 记录是真正的 lazy items：300 条记录时末尾条目初始并不存在（不是仅仅不可见），
 *   滚动到它后才被组合并显示；
 * - 本地记录的导出 / 恢复 / 删除在 working 时全部禁用，空闲时保持原回调。
 *
 * 这些用例直接驱动 LocalBackupSection / CloudBackupSection / WebDavBackupSection
 * 这三个 LazyListScope 分区函数，与 CloudBackupScreen 中唯一的页面级 LazyColumn
 * 使用同一套 item / items 组合方式（测试里用小高度视口模拟小屏）。
 */
class BackupSectionLazyListTest {
    @get:Rule
    val rule = createComposeRule()

    private val pageTag = "backup-page"

    // 比常见手机更矮的视口，确保用例真的覆盖“小屏 + 长列表”。
    private val smallViewportHeight = 360.dp

    @Composable
    private fun LocalPage(
        backups: List<File>,
        working: Boolean = false,
        onRestore: (File) -> Unit = {},
        onDelete: (File) -> Unit = {},
        onExport: (File) -> Unit = {}
    ) {
        MaterialTheme {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(smallViewportHeight)
                    .testTag(pageTag)
            ) {
                LocalBackupSection(
                    lastInfo = null,
                    backups = backups,
                    working = working,
                    hasSafetyCopy = true,
                    onBackupNow = {},
                    onRefresh = {},
                    onRestore = onRestore,
                    onDelete = onDelete,
                    onExport = onExport,
                    onRestoreSafety = {},
                    onShowFileInfo = {},
                    onImport = {}
                )
            }
        }
    }

    @Composable
    private fun CosPage(
        backups: List<CosObjectMeta>,
        working: Boolean = false,
        onRestore: (CosObjectMeta) -> Unit = {},
        onDelete: (CosObjectMeta) -> Unit = {}
    ) {
        MaterialTheme {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(smallViewportHeight)
                    .testTag(pageTag)
            ) {
                CloudBackupSection(
                    cosConfig = CosConfig(
                        secretId = "test-id",
                        secretKey = "test-key",
                        bucketUrl = "https://ledger-1250000000.cos.ap-guangzhou.myqcloud.com"
                    ),
                    lastInfo = null,
                    backups = backups,
                    isLoadingList = false,
                    working = working,
                    onBackupNow = {},
                    onRefresh = {},
                    onRestore = onRestore,
                    onDelete = onDelete,
                    onConfigure = {}
                )
            }
        }
    }

    @Composable
    private fun WebDavPage(backups: List<WebDavObjectMeta>, working: Boolean = false) {
        MaterialTheme {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(smallViewportHeight)
                    .testTag(pageTag)
            ) {
                WebDavBackupSection(
                    config = WebDavConfig(
                        endpoint = "https://dav.example.com",
                        username = "tester",
                        password = "secret"
                    ),
                    lastInfo = null,
                    backups = backups,
                    loading = false,
                    working = working,
                    onBackup = {},
                    onRefresh = {},
                    onRestore = {},
                    onDelete = {},
                    onConfigure = {}
                )
            }
        }
    }

    private fun localBackups(count: Int): List<File> = (1..count).map { index ->
        File("/tmp/backups/ledger-backup-${index.toString().padStart(3, '0')}.zip")
    }

    private fun cosBackups(count: Int): List<CosObjectMeta> = (1..count).map { index ->
        CosObjectMeta(
            key = "backups/v1/ledger-${index.toString().padStart(3, '0')}.zip",
            size = 4096L + index,
            lastModified = "2026-01-01T10:00:00.000Z"
        )
    }

    private fun webDavBackups(count: Int): List<WebDavObjectMeta> = (1..count).map { index ->
        WebDavObjectMeta(
            path = "backups/v1/ledger-${index.toString().padStart(3, '0')}.zip",
            size = 4096L + index,
            lastModified = "2026-01-01 10:00"
        )
    }

    @Test
    fun longLocalListIsLazyAndLastRecordIsReachableOnSmallViewport() {
        rule.setContent { LocalPage(backups = localBackups(300)) }

        // 300 条记录远多于 360dp 视口：末尾记录在初始组合中根本不存在，而不是仅仅“不可见”。
        rule.onNodeWithText("ledger-backup-300.zip").assertDoesNotExist()

        // 小屏首屏只露出设置卡与历史标题；滚动后第一条记录才进入组合并显示。
        rule.onNodeWithTag(pageTag).performScrollToNode(hasText("ledger-backup-001.zip"))
        rule.onNodeWithText("ledger-backup-001.zip").assertIsDisplayed()
        rule.onNodeWithText("ledger-backup-300.zip").assertDoesNotExist()

        rule.onNodeWithTag(pageTag).performScrollToNode(hasText("ledger-backup-300.zip"))

        rule.onNodeWithText("ledger-backup-300.zip").assertIsDisplayed()
        // 设置卡与标题是随页面滚动的普通 item：滚到长列表底部后已离开组合与视口。
        rule.onNodeWithText("本地备份历史").assertDoesNotExist()
        rule.onNodeWithText("本地备份").assertDoesNotExist()
    }

    @Test
    fun longCosListIsLazyAndLastRecordIsReachableOnSmallViewport() {
        rule.setContent { CosPage(backups = cosBackups(300)) }

        rule.onNodeWithText("云端备份历史").assertExists()
        rule.onNodeWithText("ledger-001.zip").assertExists()
        rule.onNodeWithText("ledger-300.zip").assertDoesNotExist()

        rule.onNodeWithTag(pageTag).performScrollToNode(hasText("ledger-300.zip"))

        rule.onNodeWithText("ledger-300.zip").assertIsDisplayed()
        rule.onNodeWithText("云端备份历史").assertDoesNotExist()
    }

    @Test
    fun longWebDavListIsLazyAndLastRecordIsReachableOnSmallViewport() {
        rule.setContent { WebDavPage(backups = webDavBackups(300)) }

        rule.onNodeWithText("云端备份历史").assertExists()
        rule.onNodeWithText("ledger-001.zip").assertExists()
        rule.onNodeWithText("ledger-300.zip").assertDoesNotExist()

        rule.onNodeWithTag(pageTag).performScrollToNode(hasText("ledger-300.zip"))

        rule.onNodeWithText("ledger-300.zip").assertIsDisplayed()
        rule.onNodeWithText("云端备份历史").assertDoesNotExist()
    }

    @Test
    fun localRecordActionsAreDisabledWhileWorkingAndWorkAgainWhenIdle() {
        val file = localBackups(1).single()
        var exportClicks = 0
        var restoreClicks = 0
        var deleteClicks = 0
        val working = mutableStateOf(false)
        rule.setContent {
            LocalPage(
                backups = listOf(file),
                working = working.value,
                onRestore = { restoreClicks++ },
                onDelete = { deleteClicks++ },
                onExport = { exportClicks++ }
            )
        }

        // 小屏里设置卡较高，先把唯一的记录滚入视口，再断言它的操作按钮。
        rule.onNodeWithTag(pageTag).performScrollToNode(hasText(file.name))
        rule.onNodeWithText("导出").assertIsEnabled()
        rule.onNodeWithText("恢复").assertIsEnabled()
        rule.onNodeWithContentDescription("删除").assertIsEnabled()

        rule.runOnIdle { working.value = true }

        rule.onNodeWithText("导出").assertIsNotEnabled()
        rule.onNodeWithText("恢复").assertIsNotEnabled()
        rule.onNodeWithContentDescription("删除").assertIsNotEnabled()
        rule.runOnIdle {
            assertEquals(0, exportClicks)
            assertEquals(0, restoreClicks)
            assertEquals(0, deleteClicks)
        }

        // working 结束后按钮恢复可点，原有回调没有被替换。
        rule.runOnIdle { working.value = false }
        rule.onNodeWithText("导出").performClick()
        rule.onNodeWithText("恢复").performClick()
        rule.onNodeWithContentDescription("删除").performClick()
        rule.runOnIdle {
            assertEquals(1, exportClicks)
            assertEquals(1, restoreClicks)
            assertEquals(1, deleteClicks)
        }
    }
}
