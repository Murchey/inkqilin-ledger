@file:Suppress("AssignedValueIsNeverRead")

package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.ui.RenQingViewModel
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.*
import androidx.compose.foundation.interaction.MutableInteractionSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagementScreen(
    viewModel: TransactionViewModel,
    renQingViewModel: RenQingViewModel
) {
    val categories by viewModel.allCategories.collectAsState(initial = emptyList())
    val expenseCategories = categories.filter { it.type == TransactionType.EXPENSE }
    val incomeCategories = categories.filter { it.type == TransactionType.INCOME }
    val renQingTags by renQingViewModel.allTags.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<RenQingTag?>(null) }

    if (showAddDialog) {
        CategoryEditDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { viewModel.addCategory(it.name, it.icon, it.type, it.color); showAddDialog = false }
        )
    }

    editingCategory?.let { category ->
        CategoryEditDialog(
            category = category,
            onDismiss = { editingCategory = null },
            onConfirm = { viewModel.updateCategory(it); editingCategory = null }
        )
    }

    if (showAddTagDialog) {
        RenQingTagEditDialog(
            onDismiss = { showAddTagDialog = false },
            onConfirm = { renQingViewModel.addTag(it); showAddTagDialog = false }
        )
    }

    editingTag?.let { tag ->
        RenQingTagEditDialog(
            tag = tag,
            onDismiss = { editingTag = null },
            onConfirm = { renQingViewModel.updateTag(it); editingTag = null }
        )
    }

    // Liquid Ink 视觉层：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只做内容层玻璃化。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，不参与任何业务数据。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LiquidSpace.PagePadding, vertical = LiquidSpace.PagePadding),
        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "支出类别",
                    style = LiquidType.BarTitle,
                    color = scheme.onSurface
                )
                // 与设置页一致：文字按钮只换配色/字阶，点击回调保持原样
                TextButton(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.brand)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加", style = LiquidType.CardTitle)
                }
            }
        }
        items(expenseCategories) { category ->
            CategoryItem(
                category = category,
                onEdit = { editingCategory = it },
                onDelete = { viewModel.deleteCategory(it) }
            )
        }
        item { Spacer(modifier = Modifier.height(LiquidSpace.CardGap)) }
        item {
            Text(
                text = "收入类别",
                style = LiquidType.BarTitle,
                color = scheme.onSurface
            )
        }
        items(incomeCategories) { category ->
            CategoryItem(
                category = category,
                onEdit = { editingCategory = it },
                onDelete = { viewModel.deleteCategory(it) }
            )
        }
        item { Spacer(modifier = Modifier.height(LiquidSpace.CardGap)) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "人情标签",
                    style = LiquidType.BarTitle,
                    color = scheme.onSurface
                )
                TextButton(
                    onClick = { showAddTagDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.brand)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加", style = LiquidType.CardTitle)
                }
            }
        }
        items(renQingTags) { tag ->
            RenQingTagItem(
                tag = tag,
                onEdit = { editingTag = it },
                onDelete = { renQingViewModel.deleteTag(it) }
            )
        }
    }
}

@Composable
private fun CategoryItem(
    category: Category,
    onEdit: (Category) -> Unit,
    onDelete: (Category) -> Unit
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    // Liquid Ink 视觉层：只决定绘制，删除弹窗与回调保持原样
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    if (showDeleteDialog) {
        AppleAlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = "确认删除",
            message = "确定要删除「${category.name}」类别吗？",
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showDeleteDialog = false },
                AppleDialogButton("删除", AppleDialogButtonStyle.DESTRUCTIVE) { onDelete(category); showDeleteDialog = false }
            )
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    // 圆角 / 内边距 / 实色底 / 细边交给 LiquidCard；
    // pressScale 与 LiquidCard 必须共用同一个 interactionSource，按压动画才收得到事件。
    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        onClick = {},
        interactionSource = interactionSource,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 38dp 圆形容器 + 品牌色 14% 底（与设置页 SettingsLeadingIcon 同一规格）
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                // emoji 字形尺寸（非文本字阶），保持图标视觉大小
                Text(category.icon, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
            Text(
                text = category.name,
                style = LiquidType.ListTitle,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onEdit(category) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "编辑",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { showDeleteDialog = true }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.error
                )
            }
        }
    }
}

@Composable
private fun RenQingTagItem(
    tag: RenQingTag,
    onEdit: (RenQingTag) -> Unit,
    onDelete: (RenQingTag) -> Unit
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    // Liquid Ink 视觉层：只决定绘制，删除弹窗与回调保持原样
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    if (showDeleteDialog) {
        AppleAlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = "确认删除",
            message = "确定要删除「${tag.name}」标签吗？",
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showDeleteDialog = false },
                AppleDialogButton("删除", AppleDialogButtonStyle.DESTRUCTIVE) { onDelete(tag); showDeleteDialog = false }
            )
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    // 与 CategoryItem 同一套：LiquidCard(Glass, Sm) + 共用 interactionSource 的按压缩放
    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        onClick = {},
        interactionSource = interactionSource,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 38dp 圆形容器 + 品牌色 14% 底 + 品牌色 tint（设置页图标容器规格）
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    RenQingIcons.iconForTagIconValue(tag.icon),
                    contentDescription = null,
                    tint = palette.brand,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
            Text(
                text = tag.name,
                style = LiquidType.ListTitle,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onEdit(tag) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "编辑",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { showDeleteDialog = true }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    modifier = Modifier.size(18.dp),
                    tint = scheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryEditDialog(
    category: Category? = null,
    onDismiss: () -> Unit,
    onConfirm: (Category) -> Unit
) {
    val isEdit = category != null
    var name by remember { mutableStateOf(category?.name ?: "") }
    var icon by remember { mutableStateOf(category?.icon ?: "") }
    var type by remember { mutableStateOf(category?.type ?: TransactionType.EXPENSE) }
    var color by remember { mutableStateOf(category?.color ?: "#715CFF") }
    val emojiList = listOf(
        "\uD83D\uDCE6", "\uD83C\uDF7D\uFE0F", "\uD83D\uDE97", "\uD83D\uDCBB", "\uD83C\uDF93",
        "\uD83C\uDFE0", "\uD83D\uDC8D", "\uD83D\uDC57", "\uD83D\uDED2", "\u2764\uFE0F",
        "\uD83C\uDF81", "\uD83C\uDF89", "\uD83C\uDFA8", "\uD83C\uDFB5", "\uD83D\uDCDA",
        "\uD83C\uDFB8", "\u2B50", "\uD83C\uDF1F", "\uD83C\uDFC6", "\uD83D\uDC8E",
        "\uD83D\uDCB0", "\uD83D\uDCB3", "\uD83D\uDCA1", "\u2708\uFE0F", "\uD83C\uDFAB",
        "\uD83C\uDF88", "\uD83C\uDF70", "\uD83C\uDF7A", "\uD83D\uDCDA", "\u2615",
        "\uD83C\uDF54", "\uD83C\uDF55", "\uD83C\uDF63", "\uD83C\uDF66", "\u26BD",
        "\uD83C\uDFC0", "\uD83C\uDFBF", "\uD83E\uDD3E", "\uD83D\uDCF7", "\uD83D\uDCAC",
        "\u2702\uFE0F", "\uD83D\uDD27", "\uD83D\uDCBA", "\uD83D\uDCF1", "\u2328\uFE0F",
        "\uD83D\uDCE6", "\uD83C\uDFD4\uFE0F", "\uD83D\uDEEB", "\uD83D\uDEE9\uFE0F", "\u2693",
        "\uD83C\uDFA4", "\uD83C\uDFA7", "\uD83C\uDFB6", "\uD83C\uDFBC"
    )
    val colorOptions = listOf("#715CFF", "#E91E63", "#F44336", "#FF9800", "#FFC107", "#4CAF50", "#00BCD4", "#2196F3", "#9C27B0", "#607D8B", "#795548", "#FF5722")

    // Liquid Ink 视觉层：选择类按钮一律方形（LiquidRadius.Xs），选中态走品牌色；
    // 只改外观，selected / onClick 与确认逻辑完全不动。
    val dialogIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dialogPalette = LiquidColors.of(dialogIsDark)
    val dialogScheme = MaterialTheme.colorScheme
    val choiceShape = RoundedCornerShape(LiquidRadius.Xs)
    val choiceColors = FilterChipDefaults.filterChipColors(
        containerColor = Color.Transparent,
        labelColor = dialogScheme.onSurfaceVariant,
        selectedContainerColor = dialogPalette.brand.copy(alpha = 0.14f),
        selectedLabelColor = dialogPalette.brand
    )

    AppleAlertDialog(
        onDismissRequest = onDismiss,
        title = if (isEdit) "编辑类别" else "添加类别",
        content = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("类别名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    // 玻璃弹窗内输入框透明，聚焦态走品牌色
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = dialogPalette.brand,
                        unfocusedBorderColor = dialogScheme.outlineVariant,
                        cursorColor = dialogPalette.brand
                    )
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "类型",
                    style = LiquidType.Caption,
                    color = dialogScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 分类管理只维护普通收支两类；信用卡还款使用内置分类，不在此编辑
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = {
                                Text(
                                    text = if (t == TransactionType.EXPENSE) "支出" else "收入",
                                    style = LiquidType.Chip
                                )
                            },
                            shape = choiceShape,
                            colors = choiceColors
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "图标",
                    style = LiquidType.Caption,
                    color = dialogScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = icon,
                    onValueChange = { icon = it },
                    label = { Text("自定义emoji") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = dialogPalette.brand,
                        unfocusedBorderColor = dialogScheme.outlineVariant,
                        cursorColor = dialogPalette.brand
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(emojiList) { emoji ->
                        FilterChip(
                            selected = icon == emoji,
                            onClick = { icon = emoji },
                            label = { Text(emoji, fontSize = 20.sp) },
                            shape = choiceShape,
                            colors = choiceColors
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "颜色",
                    style = LiquidType.Caption,
                    color = dialogScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(colorOptions) { c ->
                        val cColor = try { Color(android.graphics.Color.parseColor(c)) } catch (_: Exception) { MaterialTheme.colorScheme.primary }
                        FilterChip(
                            selected = color == c,
                            onClick = { color = c },
                            label = {
                                // 色块与选择按钮同一套方形圆角（LiquidRadius.Xs）
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                                        .background(cColor)
                                )
                            },
                            shape = choiceShape,
                            colors = choiceColors
                        )
                    }
                }
            }
        },
        buttons = listOf(
            AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { onDismiss() },
            AppleDialogButton(if (isEdit) "确定" else "添加", AppleDialogButtonStyle.DEFAULT) {
                if (name.isNotBlank() && icon.isNotBlank()) {
                    onConfirm(
                        Category(
                            id = category?.id ?: 0,
                            name = name.trim(),
                            icon = icon.trim(),
                            type = type,
                            color = color
                        )
                    )
                }
            }
        )
    )
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun CategoryManagementPreview() {
    InkQilinLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            val cats = listOf(
                Category(1, "餐饮", "🍜", TransactionType.EXPENSE, "#F44336"),
                Category(2, "交通", "🚌", TransactionType.EXPENSE, "#FF9800"),
                Category(3, "购物", "🛒", TransactionType.EXPENSE, "#E91E63"),
                Category(4, "工资", "💰", TransactionType.INCOME, "#4CAF50"),
                Category(5, "奖金", "🎁", TransactionType.INCOME, "#00BCD4")
            )
            val expenseCats = cats.filter { it.type == TransactionType.EXPENSE }
            val incomeCats = cats.filter { it.type == TransactionType.INCOME }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = LiquidSpace.PagePadding, vertical = LiquidSpace.PagePadding),
                verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
            ) {
                item {
                    Text(
                        text = "支出类别",
                        style = LiquidType.BarTitle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items(expenseCats) { category -> CategoryPreviewItem(category) }
                item { Spacer(modifier = Modifier.height(LiquidSpace.CardGap)) }
                item {
                    Text(
                        text = "收入类别",
                        style = LiquidType.BarTitle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items(incomeCats) { category -> CategoryPreviewItem(category) }
            }
        }
    }
}

@Composable
private fun CategoryPreviewItem(category: Category) {
    val previewIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val previewPalette = LiquidColors.of(previewIsDark)
    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = previewIsDark
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(color = previewPalette.brand.copy(alpha = 0.14f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(category.icon, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
            Text(
                text = category.name,
                style = LiquidType.ListTitle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RenQingTagEditDialog(
    tag: RenQingTag? = null,
    onDismiss: () -> Unit,
    onConfirm: (RenQingTag) -> Unit
) {
    val isEdit = tag != null
    var name by remember { mutableStateOf(tag?.name ?: "") }
    var icon by remember { mutableStateOf(tag?.icon ?: "gift") }
    var color by remember { mutableStateOf(tag?.color ?: "#715CFF") }
    val colorOptions = listOf("#715CFF", "#E91E63", "#F44336", "#FF9800", "#FFC107", "#4CAF50", "#00BCD4", "#2196F3", "#9C27B0", "#607D8B", "#795548", "#FF5722")

    // 与 CategoryEditDialog 同一套：选择类按钮方形（LiquidRadius.Xs）、选中态品牌色
    val dialogIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dialogPalette = LiquidColors.of(dialogIsDark)
    val dialogScheme = MaterialTheme.colorScheme
    val choiceShape = RoundedCornerShape(LiquidRadius.Xs)
    val choiceColors = FilterChipDefaults.filterChipColors(
        containerColor = Color.Transparent,
        labelColor = dialogScheme.onSurfaceVariant,
        selectedContainerColor = dialogPalette.brand.copy(alpha = 0.14f),
        selectedLabelColor = dialogPalette.brand
    )

    AppleAlertDialog(
        onDismissRequest = onDismiss,
        title = if (isEdit) "编辑标签" else "添加标签",
        content = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("标签名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    // 玻璃弹窗内输入框透明，聚焦态走品牌色
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = dialogPalette.brand,
                        unfocusedBorderColor = dialogScheme.outlineVariant,
                        cursorColor = dialogPalette.brand
                    )
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "图标",
                    style = LiquidType.Caption,
                    color = dialogScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                val currentIconKey = RenQingIcons.tagIconOptions
                    .firstOrNull { it.first == icon }?.first
                    ?: RenQingIcons.tagIconOptions.first().first
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RenQingIcons.tagIconOptions) { (key, vector) ->
                        FilterChip(
                            selected = currentIconKey == key,
                            onClick = { icon = key },
                            label = {
                                Icon(vector, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            shape = choiceShape,
                            colors = choiceColors
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "颜色",
                    style = LiquidType.Caption,
                    color = dialogScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(colorOptions) { c ->
                        val cColor = try { Color(android.graphics.Color.parseColor(c)) } catch (_: Exception) { MaterialTheme.colorScheme.primary }
                        FilterChip(
                            selected = color == c,
                            onClick = { color = c },
                            label = {
                                // 色块与选择按钮同一套方形圆角（LiquidRadius.Xs）
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                                        .background(cColor)
                                )
                            },
                            shape = choiceShape,
                            colors = choiceColors
                        )
                    }
                }
            }
        },
        buttons = listOf(
            AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { onDismiss() },
            AppleDialogButton(if (isEdit) "确定" else "添加", AppleDialogButtonStyle.DEFAULT) {
                if (name.isNotBlank()) {
                    onConfirm(
                        RenQingTag(
                            id = tag?.id ?: 0,
                            name = name.trim(),
                            icon = icon.trim(),
                            color = color
                        )
                    )
                }
            }
        )
    )
}
