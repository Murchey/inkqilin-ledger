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
import androidx.compose.foundation.shape.CircleShape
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
import com.inkqilin.ledger.ui.AssetImportBinder
import com.inkqilin.ledger.ui.AssetImportCounts
import com.inkqilin.ledger.ui.AssetImportPort
import com.inkqilin.ledger.ui.DescribeImportResult
import com.inkqilin.ledger.ui.ResolveAssetFlowType
import com.inkqilin.ledger.ui.ResolveUserAssetType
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

    // 本APP格式本身就支持资产/流转，因此三种记录分别计数：任何一类非空都可以独立预览与导入，
    // 不再用“账单为空”把资产/流转一起挡掉（历史导出里账单可能为空而资产/流转有数据）。
    val parsedBillCount = parsedBills.size
    val parsedAssetCount = parsedAssets.size
    val parsedFlowCount = parsedFlows.size
    val parsedTotal = parsedBillCount + parsedAssetCount + parsedFlowCount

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
                // 只有三类记录全空才算“没识别到”；资产/流转单独有数据时也要进预览页。
                if (result.bills.isEmpty() && result.assets.isEmpty() && result.flows.isEmpty()) {
                    Toast.makeText(context, "未能识别到可导入的账单、资产或流转记录，请检查文件格式", Toast.LENGTH_LONG).show()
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
    if (showFormatDialog && parsedTotal == 0) {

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
                    // 中断态用 error 语义色，不用品牌色：品牌色在这里会被读成“正常/进行中”。
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(scheme.error.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = scheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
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

    // Results state：账单/资产/流转任一非空即可预览与导入（资产、流转可独立成批）。
    if (parsedTotal > 0) {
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
                            "识别结果 ($parsedTotal)",
                            style = LiquidType.CardTitle,
                            color = scheme.onSurface
                        )
                        Text(
                            DescribeParsedCounts(parsedBillCount, parsedAssetCount, parsedFlowCount),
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
                if (parsedBills.isNotEmpty()) {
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
                // 资产/流转只读预览：这两类记录没有编辑入口（历史导入也从未支持编辑），
                // 这里保证账单为空时它们仍能单独核对与导入。
                if (parsedAssets.isNotEmpty()) {
                    item { ParsedSectionLabel("资产 $parsedAssetCount 项") }
                    items(parsedAssets) { asset ->
                        ParsedAssetCard(asset)
                    }
                }
                if (parsedFlows.isNotEmpty()) {
                    item { ParsedSectionLabel("流转 $parsedFlowCount 条") }
                    items(parsedFlows) { flow ->
                        ParsedFlowCard(flow)
                    }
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
                        .background(palette.brand.copy(alpha = if (importBackBlocked) 0.06f else 0.14f))
                        // 写入期间与系统返回、顶栏返回保持一致：不允许中途离页，否则会出现
                        // “页面已退出、后台仍在写”的无法对账状态。失败后（importBackBlocked=false）恢复可退出。
                        .clickable(enabled = !importBackBlocked, onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "取消",
                        style = LiquidType.BarTitle,
                        color = palette.brand.copy(alpha = if (importBackBlocked) 0.4f else 1f)
                    )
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
                                // 资产/流转的累计计数随每次写入刷新：中途失败时拿最后一份对账，
                                // 这样“已写入 N 项资产 / N 条流转”是真实落库数，不再是提交数。
                                var assetCounts = AssetImportCounts()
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

                                    // 资产/流转交给 AssetImportBinder：快照取仓库 Flow 首帧（不是可能滞后的
                                    // StateFlow.value），资产插入 await 到行 ID 才继续，流转仅在名称唯一时绑定，
                                    // 缺失/歧义分别计数并在完成提示里告知用户。
                                    val port = object : AssetImportPort {
                                        override suspend fun LoadAssetsSnapshot(): List<UserAsset> =
                                            viewModel.loadUserAssetsSnapshot()

                                        override suspend fun InsertAsset(asset: UserAsset): Long =
                                            viewModel.importUserAssetAwaitingId(asset)

                                        override suspend fun ImportFlowSkipDuplicates(flow: AssetFlow): Boolean =
                                            viewModel.importAssetFlowSkipDuplicates(flow)
                                    }
                                    assetCounts = AssetImportBinder(port).Import(
                                        assets = parsedAssets,
                                        flows = parsedFlows,
                                        onPhase = { fraction, message -> importProgress = fraction to message },
                                        onCounts = { assetCounts = it },
                                    )

                                    importProgress = 1f to "完成"
                                    Toast.makeText(
                                        context,
                                        DescribeImportResult(imported, skipped, assetCounts),
                                        Toast.LENGTH_SHORT
                                    ).show()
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
                                        if (assetCounts.assetInserted > 0) append("、已写入 ${assetCounts.assetInserted} 项资产")
                                        if (assetCounts.flowImported > 0) append("、已写入 ${assetCounts.flowImported} 条流转")
                                        append("，其余记录未写入。")
                                        if (assetCounts.flowUnbound > 0) {
                                            append(
                                                "另有 ${assetCounts.flowMissingAsset} 条流转未找到资产、" +
                                                    "${assetCounts.flowAmbiguousAsset} 条因资产重名未绑定。"
                                            )
                                        }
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
                        "确认并导入 ($parsedTotal)",
                        style = LiquidType.BarTitle,
                        maxLines = 1
                    )
                }
            }
        }
        return
    }

    // Empty state (only show after we've tried parsing but got nothing, or user hasn't selected)
    if (!showFormatDialog && !isParsing && parsedTotal == 0) {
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
                    Text("未识别到可导入记录", style = LiquidType.CardTitle, color = scheme.onSurface)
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


/** 结果页头部的分项计数：只列非零项，避免“0 条流转”这类噪音。 */
private fun DescribeParsedCounts(bills: Int, assets: Int, flows: Int): String {
    val parts = mutableListOf<String>()
    if (bills > 0) parts.add("账单 $bills 条")
    if (assets > 0) parts.add("资产 $assets 项")
    if (flows > 0) parts.add("流转 $flows 条")
    return if (parts.isEmpty()) "请确认后点击导入" else parts.joinToString(" · ") + " · 确认后导入"
}

/** 结果列表里的小节标题：与卡片同宽，字阶 Caption，避免和卡片标题抢层级。 */
@Composable
private fun ParsedSectionLabel(text: String) {
    Text(
        text = text,
        style = LiquidType.Caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    )
}

/**
 * 资产预览卡：类型显示回退后的真实枚举标签，
 * 历史导出里的旧标签（房产/车辆/数字资产等）也能和导入结果对上号。
 */
@Composable
private fun ParsedAssetCard(asset: BillImporter.ParsedAssetData) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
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
                        text = asset.assetName,
                        style = LiquidType.BarTitle,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(tileShape)
                            .background(palette.brand.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = ResolveUserAssetType(asset.assetType).label,
                            style = LiquidType.Chip,
                            color = palette.brand
                        )
                    }
                }
                if (asset.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = asset.note,
                        style = LiquidType.Body,
                        color = scheme.onSurface
                    )
                }
            }
            Text(
                text = "¥${amountFormat.format(asset.currentValue)}",
                style = LiquidType.BarTitle.tabularNumbers(),
                color = scheme.onSurface
            )
        }
    }
}

/** 流转预览卡：显示变动类型与变动后价值，便于在导入前核对绑定目标。 */
@Composable
private fun ParsedFlowCard(flow: BillImporter.ParsedFlowData) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val flowType = ResolveAssetFlowType(flow.flowType)
    val dateText = remember(flow.date) {
        java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(java.util.Date(flow.date))
    }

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
                        text = flow.assetName,
                        style = LiquidType.BarTitle,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                            .background(palette.brand.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = flowType.label,
                            style = LiquidType.Chip,
                            color = palette.brand
                        )
                    }
                }
                if (flow.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = flow.note,
                        style = LiquidType.Body,
                        color = scheme.onSurface
                    )
                }
                Text(
                    text = "$dateText · 变动后 ${amountFormat.format(flow.newValue)}",
                    style = LiquidType.Caption.tabularNumbers(),
                    color = scheme.onSurfaceVariant
                )
            }
            Text(
                text = (if (flowType == AssetFlowType.DECREASE) "-" else "+") +
                    amountFormat.format(flow.amount),
                style = LiquidType.BarTitle.tabularNumbers(),
                color = if (flowType == AssetFlowType.DECREASE) palette.expense else palette.income
            )
        }
    }
}
