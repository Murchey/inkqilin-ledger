package com.inkqilin.ledger.ui.screens

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.UserAsset
import com.inkqilin.ledger.data.UserAssetType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.pressScale
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import com.inkqilin.ledger.util.BillImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillImportScreen(
    viewModel: TransactionViewModel,
    onBack: () -> Unit,
    // 顶栏返回由 MainScreen 的 IconButton 经该状态下发；为 null 时退化为 MainScreen 默认 popBackStack。
    customBackAction: MutableState<(() -> Unit)?>? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val existingCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    // Liquid Ink 视觉：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页不再重复铺底；
    // 颜色一律走 palette / MaterialTheme.colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    var parsedBills by remember { mutableStateOf<List<BillImporter.ParsedBill>>(emptyList()) }
    var parsedAssets by remember { mutableStateOf<List<BillImporter.ParsedAssetData>>(emptyList()) }
    var parsedFlows by remember { mutableStateOf<List<BillImporter.ParsedFlowData>>(emptyList()) }
    var isParsing by remember { mutableStateOf(false) }
    var importProgress by remember { mutableStateOf<Pair<Float, String>?>(null) }
    var showFormatDialog by remember { mutableStateOf(true) }
    var selectedFormat by remember { mutableStateOf<String?>(null) }

    // 导入门闩：点击瞬间同步抢占，保证连点/重组不会启动第二个写入协程。
    // 写入非事务，一旦开始就绝不释放（成功持有到导航完成；中断后本页锁定、只能退出核对）。
    val importGate = remember { AtomicBoolean(false) }
    var importGateHeld by remember { mutableStateOf(false) }
    // 非 null = 导入中断，可能已部分落库：界面必须明示“未回滚”，且不提供本页重试。
    var importFailure by remember { mutableStateOf<String?>(null) }
    val importBackBlocked = importGateHeld && importFailure == null

    // 写入期间吞掉系统返回：中途退出会让“已写入/未写入”无法对账。
    BackHandler(enabled = importBackBlocked) { }

    // 顶栏返回同样在写入期间被消费；空闲或中断态正常返回（中断态需要用户退出核对）。
    val latestOnBack by rememberUpdatedState(onBack)
    val latestBackBlocked by rememberUpdatedState(importBackBlocked)
    DisposableEffect(customBackAction) {
        customBackAction?.value = { if (!latestBackBlocked) latestOnBack() }
        onDispose { customBackAction?.value = null }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val format = selectedFormat
            selectedFormat = null
            scope.launch {
                isParsing = true
                val result = try {
                    withContext(Dispatchers.IO) {
                        when (format) {
                            "alipay" -> BillImporter.FullImportData(BillImporter.parseAlipayCsv(context, it), emptyList(), emptyList())
                            "wechat" -> BillImporter.FullImportData(BillImporter.parseWechatXlsx(context, it), emptyList(), emptyList())
                            else -> BillImporter.parseAppFull(context, it)
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("BillImport", "解析失败", e)
                    BillImporter.FullImportData(emptyList(), emptyList(), emptyList())
                }
                parsedBills = result.bills
                parsedAssets = result.assets
                parsedFlows = result.flows
                isParsing = false
                if (result.bills.isEmpty()) {
                    Toast.makeText(context, "未能识别到有效账单记录，请检查文件格式", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Launch file picker when format is selected
    LaunchedEffect(selectedFormat) {
        if (selectedFormat != null) {
            val format = selectedFormat!!
            val mime = when (format) {
                "alipay" -> "text/*"
                else -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            }
            filePicker.launch(mime)
        }
    }

    // Format picker dialog
    if (showFormatDialog && parsedBills.isEmpty()) {

        AppleAlertDialog(
            onDismissRequest = { showFormatDialog = false; onBack() },
            title = "选择导入格式",
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "请选择要导入的账单文件格式",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    // 格式选项属于"图标类选择按钮"：一律方形（LiquidRadius.Xs）+ 品牌 14% 底，
                    // 图标 20dp 品牌色；三处回调与原 OutlinedButton 完全一致。
                    ImportFormatOption(
                        icon = Icons.Default.Star,
                        label = "本APP格式 (Excel)",
                        onClick = {
                            selectedFormat = "app"
                            showFormatDialog = false
                        }
                    )
                    ImportFormatOption(
                        icon = Icons.Default.Email,
                        label = "微信账单格式 (Excel)",
                        onClick = {
                            selectedFormat = "wechat"
                            showFormatDialog = false
                        }
                    )
                    ImportFormatOption(
                        icon = Icons.Default.AccountBox,
                        label = "支付宝账单格式 (CSV)",
                        onClick = {
                            selectedFormat = "alipay"
                            showFormatDialog = false
                        }
                    )
                }
            },
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) {
                    showFormatDialog = false
                    onBack()
                }
            )
        )
    }

    // 中断态：写入非事务，必须明确“已写入的数据保留、不会回滚”，并锁死本页重试入口，
    // 否则无 UUID 的账单在重试时会被再次插入，造成重复入账。
    val failureText = importFailure
    if (failureText != null) {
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
                    SettingsLeadingIcon(Icons.Default.Warning)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text("导入已中断", style = LiquidType.DisplayM, color = scheme.error)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(failureText, style = LiquidType.Body, color = scheme.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "页面已锁定：本次会话不能再次点击导入。请返回核对已写入的记录，确认无重复后再重新导入。",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                            .background(palette.brand.copy(alpha = 0.14f))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("返回并核对", style = LiquidType.BarTitle, color = palette.brand)
                    }
                }
            }
        }
        return
    }

    // Loading state
    if (isParsing || importProgress != null) {
        val (fraction, message) = importProgress ?: (0f to "正在解析账单...")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = LiquidSpace.PagePadding),
            contentAlignment = Alignment.Center
        ) {
            // 进度卡：LiquidCard(Glass, Md)，进度条走品牌色，百分比等宽数字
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
                    SettingsLeadingIcon(Icons.Default.Refresh)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text(
                        if (importProgress != null) "正在导入" else "操作已确认",
                        style = LiquidType.DisplayM,
                        color = scheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        message,
                        style = LiquidType.Body,
                        color = scheme.onSurfaceVariant
                    )
                    if (importProgress != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        LinearProgressIndicator(
                            progress = { fraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = palette.brand,
                            trackColor = palette.brand.copy(alpha = 0.14f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "${(fraction * 100).toInt()}%",
                            style = LiquidType.Caption.tabularNumbers(),
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        return
    }

    // Results state
    if (parsedBills.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = LiquidSpace.PagePadding)
                .padding(top = 12.dp)
        ) {
            // 页头卡：识别结果数量 + 说明，与下方账单卡同宽同材质
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsLeadingIcon(Icons.AutoMirrored.Filled.List)
                    Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "识别结果 (${parsedBills.size})",
                            style = LiquidType.CardTitle,
                            color = scheme.onSurface
                        )
                        Text(
                            "请确认并编辑后点击导入",
                            style = LiquidType.Caption,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
            ) {
                items(parsedBills) { bill ->
                    BillItemCard(
                        bill = bill,
                        existingCategories = existingCategories.map { it.name },
                        onRemove = {
                            parsedBills = parsedBills.filter { it != bill }
                        },
                        onEdit = { updated ->
                            parsedBills = parsedBills.map {
                                if (it == bill) updated else it
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

            // 底部操作：取消 = 次操作（方形品牌 chip，LiquidRadius.Xs + 品牌 14% 底）；
            // 确认导入 = 主操作（品牌实色药丸，52dp 高 / 26dp 圆角）。回调与原来完全一致。
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                        .background(palette.brand.copy(alpha = 0.14f))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Text("取消", style = LiquidType.BarTitle, color = palette.brand)
                }
                // pressScale 与 Button 共用同一个 interactionSource，按压动画才收得到事件
                val confirmInteractionSource = remember { MutableInteractionSource() }
                val confirmShape = remember { RoundedCornerShape(26.dp) }
                Button(
                    onClick = {
                        // 关键：先同步抢占门闩，再启动协程。连点或重组不会产生第二个写入协程。
                        if (importGate.compareAndSet(false, true)) {
                            importGateHeld = true
                            importProgress = 0f to "准备导入…"
                            scope.launch {
                                var imported = 0
                                var skipped = 0
                                var billWritten = 0
                                var assetImported = 0
                                var assetSubmitted = 0
                                var flowImported = 0
                                var flowSkipped = 0
                                var flowWritten = 0
                                try {
                                    val billTotal = parsedBills.size.coerceAtLeast(1)
                                    parsedBills.forEachIndexed { index, bill ->
                                        val inserted = viewModel.importTransactionSkipDuplicates(
                                            Transaction(
                                                amount = bill.amount,
                                                note = bill.note,
                                                category = bill.category,
                                                type = bill.type,
                                                date = bill.date.time,
                                                currency = "CNY",
                                                uuid = bill.uuid
                                            )
                                        )
                                        if (inserted) {
                                            imported++
                                            billWritten++
                                        } else {
                                            skipped++
                                        }
                                        if (index % 20 == 0 || index == parsedBills.lastIndex) {
                                            importProgress = (index + 1).toFloat() / billTotal * 0.7f to
                                                "导入账单 ${index + 1} / $billTotal"
                                        }
                                    }

                                    // 导入资产（逻辑保持原样：同名同类型已存在则跳过）
                                    importProgress = 0.72f to "导入资产…"
                                    parsedAssets.forEach { asset ->
                                        val existing = viewModel.allUserAssets.value.find {
                                            it.name == asset.assetName && it.type.label == asset.assetType
                                        }
                                        if (existing == null) {
                                            val assetType = UserAssetType.entries.find { it.label == asset.assetType } ?: UserAssetType.OTHER
                                            viewModel.addUserAsset(
                                                UserAsset(
                                                    name = asset.assetName,
                                                    type = assetType,
                                                    currentValue = asset.currentValue,
                                                    note = asset.note,
                                                    createdAt = asset.createdAt,
                                                    lastUpdated = asset.lastUpdated
                                                )
                                            )
                                            assetImported++
                                            assetSubmitted++
                                        }
                                    }

                                    // 导入流转（带去重，逻辑保持原样）
                                    importProgress = 0.85f to "导入流转…"
                                    parsedFlows.forEach { flow ->
                                        val matchedAsset = viewModel.allUserAssets.value.find { it.name == flow.assetName }
                                        if (matchedAsset != null) {
                                            val flowType = AssetFlowType.entries.find { it.label == flow.flowType } ?: AssetFlowType.INCREASE
                                            val inserted = viewModel.importAssetFlowSkipDuplicates(
                                                AssetFlow(
                                                    assetId = matchedAsset.id,
                                                    assetName = flow.assetName,
                                                    flowType = flowType,
                                                    amount = flow.amount,
                                                    newValue = flow.newValue,
                                                    note = flow.note,
                                                    date = flow.date,
                                                    uuid = flow.uuid
                                                )
                                            )
                                            if (inserted) {
                                                flowImported++
                                                flowWritten++
                                            } else {
                                                flowSkipped++
                                            }
                                        }
                                    }

                                    importProgress = 1f to "完成"
                                    val summary = buildString {
                                        append("已导入 $imported 条账单")
                                        if (skipped > 0) append("，跳过 $skipped 条重复")
                                        if (assetImported > 0) append("，${assetImported}项资产")
                                        if (flowImported > 0) append("，${flowImported}条流转")
                                        if (flowSkipped > 0) append("，跳过 $flowSkipped 条重复流转")
                                    }
                                    Toast.makeText(context, summary, Toast.LENGTH_SHORT).show()
                                    // 成功路径：门闩一直持有到导航完成，转场瞬间不会再次触发导入；
                                    // 不放行返回，避免“进度卡还在、导航还没发生”时逃逸。
                                    onBack()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    // 写入非事务：已落库的行不会回滚。这里绝不提示“已回滚”，
                                    // 也不提供本页重试（无 UUID 的账单重试会重复入账）。
                                    android.util.Log.e("BillImport", "导入中断", e)
                                    importProgress = null
                                    importFailure = buildString {
                                        append("已写入的数据保留，不会回滚。")
                                        append("本次已写入 $billWritten 条账单")
                                        if (assetSubmitted > 0) append("、已提交 $assetSubmitted 项资产写入")
                                        if (flowWritten > 0) append("、已写入 $flowWritten 条流转")
                                        append("，其余记录未写入。")
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(confirmShape)
                        .background(palette.brand)
                        .pressScale(confirmInteractionSource),
                    shape = confirmShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = palette.onBrand
                    ),
                    interactionSource = confirmInteractionSource,
                    elevation = null
                ) {
                    Text(
                        "确认并导入 (${parsedBills.size})",
                        style = LiquidType.BarTitle,
                        maxLines = 1
                    )
                }
            }
        }
        return
    }

    // Empty state (only show after we've tried parsing but got nothing, or user hasn't selected)
    if (!showFormatDialog && !isParsing && parsedBills.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = LiquidSpace.PagePadding),
            contentAlignment = Alignment.Center
        ) {
            // 空态：与设置页同一套模板（38dp 品牌图标容器 + 两行文案 + 方形返回 chip）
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
                    SettingsLeadingIcon(Icons.Default.Warning)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text("未识别到账单数据", style = LiquidType.CardTitle, color = scheme.onSurface)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                            .background(palette.brand.copy(alpha = 0.14f))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("返回", style = LiquidType.BarTitle, color = palette.brand)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BillItemCard(
    bill: BillImporter.ParsedBill,
    existingCategories: List<String>,
    onRemove: () -> Unit,
    onEdit: (BillImporter.ParsedBill) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }

    // Liquid Ink 视觉：卡片走 LiquidCard(Glass, Sm)，颜色走 palette，字阶走 LiquidType，金额等宽数字。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val itemScheme = MaterialTheme.colorScheme
    val tileShape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (bill.type == TransactionType.EXPENSE) "-${bill.amount}" else "+${bill.amount}",
                        color = if (bill.type == TransactionType.EXPENSE) palette.expense else palette.income,
                        style = LiquidType.BarTitle.tabularNumbers()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    // 分类标签：方形品牌 chip（LiquidRadius.Xs + 品牌 14% 底）
                    Box(
                        modifier = Modifier
                            .clip(tileShape)
                            .background(palette.brand.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = bill.category,
                            style = LiquidType.Chip,
                            color = palette.brand
                        )
                    }
                }
                if (bill.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = bill.note,
                        style = LiquidType.Body,
                        color = itemScheme.onSurface
                    )
                }
                Text(
                    text = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(bill.date),
                    style = LiquidType.Caption.tabularNumbers(),
                    color = itemScheme.onSurfaceVariant
                )
            }
            // 操作：38dp 方形图标容器（品牌 14% 底），删除保留 error 语义色
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(tileShape)
                    .background(palette.brand.copy(alpha = 0.14f))
                    .clickable { showEditDialog = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Create,
                    contentDescription = "编辑",
                    modifier = Modifier.size(18.dp),
                    tint = palette.brand
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(tileShape)
                    .background(itemScheme.error.copy(alpha = 0.12f))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    modifier = Modifier.size(18.dp),
                    tint = itemScheme.error
                )
            }
        }
    }

    if (showEditDialog) {
        var editAmount by remember { mutableStateOf(bill.amount.toString()) }
        var editCategory by remember { mutableStateOf(bill.category) }
        var editNote by remember { mutableStateOf(bill.note) }
        var editType by remember { mutableStateOf(bill.type) }
        val categories = (existingCategories + listOf("餐饮", "交通", "购物", "娱乐", "居住", "医疗", "教育", "人情", "投资", "收入", "其他")).distinct()

        // 弹窗内的视觉：输入框方角（LiquidRadius.Xs）+ 品牌焦点色；分类/类型选择按钮一律方形，不用 CircleShape。
        val dialogPalette = LiquidColors.of(MaterialTheme.colorScheme.background.luminance() < 0.5f)
        val dialogScheme = MaterialTheme.colorScheme
        val xsShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
        val choiceChipColors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = dialogPalette.brand.copy(alpha = 0.14f),
            selectedLabelColor = dialogPalette.brand,
            labelColor = dialogScheme.onSurfaceVariant
        )

        AppleAlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = "编辑账单",
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editAmount,
                        onValueChange = { editAmount = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("金额", style = LiquidType.Caption) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = xsShape,
                        textStyle = LiquidType.ListTitle.tabularNumbers(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = dialogPalette.brand,
                            cursorColor = dialogPalette.brand,
                            focusedLabelColor = dialogPalette.brand
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = editType == TransactionType.EXPENSE,
                            onClick = { editType = TransactionType.EXPENSE },
                            label = { Text("支出", style = LiquidType.Chip) },
                            shape = xsShape,
                            colors = choiceChipColors
                        )
                        FilterChip(
                            selected = editType == TransactionType.INCOME,
                            onClick = { editType = TransactionType.INCOME },
                            label = { Text("收入", style = LiquidType.Chip) },
                            shape = xsShape,
                            colors = choiceChipColors
                        )
                    }
                    Text("分类", style = LiquidType.Caption, color = dialogScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = editCategory == cat,
                                onClick = { editCategory = cat },
                                label = { Text(cat, style = LiquidType.Chip) },
                                shape = xsShape,
                                colors = choiceChipColors
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text("备注", style = LiquidType.Caption) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = xsShape,
                        textStyle = LiquidType.Body,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = dialogPalette.brand,
                            cursorColor = dialogPalette.brand,
                            focusedLabelColor = dialogPalette.brand
                        )
                    )
                }
            },
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showEditDialog = false },
                AppleDialogButton("保存", AppleDialogButtonStyle.DEFAULT) {
                    val amount = editAmount.toDoubleOrNull() ?: bill.amount
                    onEdit(bill.copy(
                        amount = amount,
                        category = editCategory,
                        note = editNote,
                        type = editType
                    ))
                    showEditDialog = false
                }
            )
        )
    }
}

/** 弹窗内的格式选项：方形品牌 chip（LiquidRadius.Xs + 品牌 14% 底），图标 20dp 品牌色。 */
@Composable
private fun ImportFormatOption(icon: ImageVector, label: String, onClick: () -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .background(palette.brand.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = palette.brand
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = LiquidType.ListTitle,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
