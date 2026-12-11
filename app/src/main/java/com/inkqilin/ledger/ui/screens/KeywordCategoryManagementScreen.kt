@file:Suppress("AssignedValueIsNeverRead")

package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.KeywordCategory
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeywordCategoryManagementScreen(
    viewModel: TransactionViewModel,
    @Suppress("UNUSED_PARAMETER") onBack: () -> Unit
) {
    val allKeywordCategories by viewModel.allKeywordCategories.collectAsState(initial = emptyList())
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    var showAddDialog by remember { mutableStateOf(false) }
    var editingKeywordCategory by remember { mutableStateOf<KeywordCategory?>(null) }

    if (showAddDialog) {
        KeywordCategoryEditDialog(
            keywordCategory = null,
            allCategories = allCategories.map { it.name }.distinct(),
            onDismiss = { showAddDialog = false },
            onConfirm = { keyword, categoryName ->
                viewModel.addKeywordCategory(keyword, categoryName)
                showAddDialog = false
            }
        )
    }

    editingKeywordCategory?.let { kc ->
        KeywordCategoryEditDialog(
            keywordCategory = kc,
            allCategories = allCategories.map { it.name }.distinct(),
            onDismiss = { editingKeywordCategory = null },
            onConfirm = { keyword, categoryName ->
                viewModel.updateKeywordCategory(kc.copy(keyword = keyword, categoryName = categoryName))
                editingKeywordCategory = null
            }
        )
    }

    // Liquid Ink 视觉层：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只做内容层；
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    // 业务回调和数据源完全不动。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Box(modifier = Modifier.fillMaxSize()) {
        if (allKeywordCategories.isEmpty()) {
            // 空态：与设置页 / 币种页同一套模板（38dp 品牌图标容器 + 两行文案）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = LiquidSpace.PagePadding),
                contentAlignment = Alignment.Center
            ) {
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SettingsLeadingIcon(Icons.Default.Search)
                        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                        Text(
                            text = "暂无关键词配置",
                            style = LiquidType.CardTitle,
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "点击右下角按钮添加关键词",
                            style = LiquidType.Caption,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = LiquidSpace.PagePadding,
                    end = LiquidSpace.PagePadding,
                    top = 12.dp,
                    // 底部预留悬浮按钮高度 + 16dp 间隔，最后一条不会被 FAB 压住
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
            ) {
                item {
                    Text(
                        text = "当备注中包含以下关键词时，将自动选择对应分类",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant
                    )
                }
                items(allKeywordCategories, key = { it.id }) { kc ->
                    KeywordCategoryItem(
                        keywordCategory = kc,
                        onEdit = { editingKeywordCategory = kc },
                        onDelete = { viewModel.deleteKeywordCategory(kc) }
                    )
                }
            }
        }
        // 主操作：品牌实色 FAB（保留原生按压与无障碍角色，仅换配色）
        FloatingActionButton(
            onClick = { showAddDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
            containerColor = palette.brand,
            contentColor = palette.onBrand
        ) {
            Icon(Icons.Default.Add, contentDescription = "添加关键词")
        }
    }
}

@Composable
private fun KeywordCategoryItem(
    keywordCategory: KeywordCategory,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    // Liquid Ink 视觉层：只决定绘制，删除确认弹窗与回调保持原样
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    if (showDeleteConfirm) {
        AppleAlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = "确认删除",
            message = "确定要删除关键词「${keywordCategory.keyword}」吗？",
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showDeleteConfirm = false },
                AppleDialogButton("删除", AppleDialogButtonStyle.DESTRUCTIVE) { onDelete(); showDeleteConfirm = false }
            )
        )
    }

    // 圆角 / 内边距 / 实色底 / 细边交给 LiquidCard；行内交互仍是两个 48dp IconButton。
    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 38dp 圆形容器 + 品牌色 14% 底（与设置页同一规格）
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = palette.brand
                )
            }
            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = keywordCategory.keyword,
                    style = LiquidType.ListTitle,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "→ ${keywordCategory.categoryName}",
                    style = LiquidType.Caption,
                    color = palette.brand,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "编辑",
                    tint = scheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { showDeleteConfirm = true }) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    tint = scheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeywordCategoryEditDialog(
    keywordCategory: KeywordCategory?,
    allCategories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (keyword: String, categoryName: String) -> Unit
) {
    var keyword by remember { mutableStateOf(keywordCategory?.keyword ?: "") }
    var categoryName by remember { mutableStateOf(keywordCategory?.categoryName ?: "") }
    var expanded by remember { mutableStateOf(false) }

    // Liquid Ink 视觉层：输入框方角（LiquidRadius.Xs）+ 品牌焦点色；
    // 两个输入框各自的 onValueChange / 下拉选择 / 确认回调完全保持原样。
    val dialogIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dialogPalette = LiquidColors.of(dialogIsDark)
    val xsShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = dialogPalette.brand,
        cursorColor = dialogPalette.brand,
        focusedLabelColor = dialogPalette.brand
    )

    AppleAlertDialog(
        onDismissRequest = onDismiss,
        title = if (keywordCategory == null) "添加关键词" else "编辑关键词",
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text("关键词", style = LiquidType.Caption) },
                    placeholder = { Text("例如：外卖、打车", style = LiquidType.Caption) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = xsShape,
                    textStyle = LiquidType.Body,
                    colors = fieldColors
                )
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = categoryName,
                        onValueChange = { categoryName = it },
                        label = { Text("对应分类", style = LiquidType.Caption) },
                        placeholder = { Text("选择或输入分类名称", style = LiquidType.Caption) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(),
                        shape = xsShape,
                        textStyle = LiquidType.Body,
                        colors = fieldColors,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) }
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        allCategories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat, style = LiquidType.ListTitle) },
                                onClick = {
                                    categoryName = cat
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        buttons = listOf(
            AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { onDismiss() },
            AppleDialogButton("确定", AppleDialogButtonStyle.DEFAULT) {
                onConfirm(keyword.trim(), categoryName.trim())
            }
        )
    )
}
