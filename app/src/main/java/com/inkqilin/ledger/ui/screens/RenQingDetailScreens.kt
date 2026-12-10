@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.ui.RenQingViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.appButtonElevation
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.tabularNumbers
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

@Composable
fun RenQingMonthDetailScreen(viewModel: RenQingViewModel, year: Int, month: Int) {
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val allEvents by viewModel.allEvents.collectAsState()
    val allTags by viewModel.allTags.collectAsState()
    val range = remember { viewModel.getMonthRange(year, month) }
    val monthEvents = remember(allEvents, year, month) { allEvents.filter { it.date in range.first..range.second } }
    val totalGiven = remember(monthEvents) { monthEvents.filter { it.direction == RenQingDirection.GIVEN }.sumOf { it.amount } }
    val totalReceived = remember(monthEvents) { monthEvents.filter { it.direction == RenQingDirection.RECEIVED }.sumOf { it.amount } }

    if (!dataLoaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AppleLoadingIndicator()
        }
        return
    }

    // Liquid Ink 视觉：页面底沿用 MainScreen 的全局 LiquidBackdrop，本页只透出、不再铺底。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = 8.dp)
    ) {
        Text("${year}年${month + 1}月详情", style = LiquidType.BarTitle, color = scheme.onSurface)
        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
        // 月度合计：一张 Glass 卡把三列统计收在一起
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatColumn("支出", String.format("%.2f", totalGiven), palette.expense)
                StatColumn("收入", String.format("%.2f", totalReceived), palette.income)
                StatColumn("笔数", "${monthEvents.size}", scheme.onSurface)
            }
        }
        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
        if (monthEvents.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SettingsLeadingIcon(Icons.Default.DateRange)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text("该月暂无事件记录", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LiquidSpace.PagePadding),
                verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
            ) {
                items(monthEvents, key = { it.id }) { event ->
                    val tag = allTags.find { it.id == event.tagId }
                    RenQingEventCard(event, tag, viewModel)
                }
            }
        }
    }
}

@Composable
fun RenQingContactDetailScreen(viewModel: RenQingViewModel, contactId: Long) {
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val allContacts by viewModel.allContacts.collectAsState()
    val allTags by viewModel.allTags.collectAsState()
    val contactEventsFlow = remember(contactId) { viewModel.getEventsByContact(contactId) }
    val contactEvents by contactEventsFlow.collectAsState()

    val contact = if (dataLoaded) allContacts.find { it.id == contactId } else null

    val totalGiven = remember(contactEvents) { contactEvents.filter { it.direction == RenQingDirection.GIVEN }.sumOf { it.amount } }
    val totalReceived = remember(contactEvents) { contactEvents.filter { it.direction == RenQingDirection.RECEIVED }.sumOf { it.amount } }

    // Liquid Ink 视觉：颜色走 palette / colorScheme，卡片一律 LiquidCard，字阶一律 LiquidType。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = 8.dp)
    ) {
        when {
            !dataLoaded -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AppleLoadingIndicator()
                }
            }
            contact != null -> {
                val relColor = relationshipColor(contact.relationship)
                // 联系人名片：Glass 卡 + 48dp 关系色圆形首字
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(color = relColor.copy(alpha = 0.14f), shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                contact.name.take(1),
                                style = LiquidType.ScreenTitle,
                                color = relColor
                            )
                        }
                        Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contact.name, style = LiquidType.ScreenTitle, color = scheme.onSurface)
                            Text(
                                "${contact.relationship.label}${if (contact.phone.isNotBlank()) " · ${contact.phone}" else ""}",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        StatColumn("支出", String.format("%.2f", totalGiven), palette.expense)
                        StatColumn("收入", String.format("%.2f", totalReceived), palette.income)
                        val balance = totalReceived - totalGiven
                        StatColumn("结余", String.format("%.2f", balance), if (balance >= 0) palette.income else palette.expense)
                        StatColumn("笔数", "${contactEvents.size}", scheme.onSurface)
                    }
                }
                Spacer(modifier = Modifier.height(LiquidSpace.SectionGap))
                Text("来往记录", style = LiquidType.BarTitle, color = scheme.onSurface)
                Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

                if (contactEvents.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SettingsLeadingIcon(Icons.Default.Star)
                            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                            Text("暂无来往记录", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().weight(1f),
                        contentPadding = PaddingValues(bottom = LiquidSpace.PagePadding),
                        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
                    ) {
                        items(contactEvents, key = { it.id }) { event ->
                            val tag = allTags.find { it.id == event.tagId }
                            RenQingEventCard(event, tag, viewModel)
                        }
                    }
                }
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("联系人不存在", style = LiquidType.Caption, color = scheme.error)
                }
            }
        }
    }
}

@Composable
fun RenQingTagStatsScreen(viewModel: RenQingViewModel, year: Int) {
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val allEvents by viewModel.allEvents.collectAsState()
    val allTags by viewModel.allTags.collectAsState()
    val yearRange = remember(year) { viewModel.getYearRange(year) }
    val yearEvents = remember(allEvents, year) { allEvents.filter { it.date in yearRange.first..yearRange.second } }

    if (!dataLoaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AppleLoadingIndicator()
        }
        return
    }

    // Liquid Ink 视觉：颜色走 palette / colorScheme，卡片一律 LiquidCard，字阶一律 LiquidType。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = 8.dp, bottom = LiquidSpace.PagePadding)
    ) {
        Text("${year}年按标签统计", style = LiquidType.BarTitle, color = scheme.onSurface)
        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        if (yearEvents.isEmpty()) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SettingsLeadingIcon(Icons.Default.Info)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text("暂无数据", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                }
            }
        } else {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                allTags.forEach { tag ->
                    val tagEvents = yearEvents.filter { it.tagId == tag.id }
                    if (tagEvents.isNotEmpty()) {
                        val tagTotal = tagEvents.sumOf { it.amount }
                        val tagGiven = tagEvents.filter { it.direction == RenQingDirection.GIVEN }.sumOf { it.amount }
                        val tagReceived = tagEvents.filter { it.direction == RenQingDirection.RECEIVED }.sumOf { it.amount }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 标签图标：38dp 品牌圆形 + 品牌 14% 底 + 20dp 品牌 tint
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    RenQingIcons.iconForTagIconValue(tag.icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = palette.brand
                                )
                            }
                            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tag.name, style = LiquidType.ListTitle, color = scheme.onSurface)
                                Text(
                                    "${tagEvents.size}笔 · 支出¥${String.format("%.2f", tagGiven)} 收入¥${String.format("%.2f", tagReceived)}",
                                    style = LiquidType.Caption,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "¥${String.format("%.2f", tagTotal)}",
                                style = LiquidType.ListTitle.tabularNumbers(),
                                color = palette.brand
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 2.dp),
                            color = scheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(LiquidSpace.SectionGap))
            Text("标签分布", style = LiquidType.BarTitle, color = scheme.onSurface)
            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
            val totalAmount = yearEvents.sumOf { it.amount }.coerceAtLeast(1.0)
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                allTags.forEach { tag ->
                    val tagEvents = yearEvents.filter { it.tagId == tag.id }
                    if (tagEvents.isNotEmpty()) {
                        val tagTotal = tagEvents.sumOf { it.amount }
                        val ratio = (tagTotal / totalAmount).toFloat()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.width(100.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    RenQingIcons.iconForTagIconValue(tag.icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = palette.brand
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    tag.name,
                                    style = LiquidType.Caption,
                                    color = scheme.onSurface,
                                    maxLines = 1
                                )
                            }
                            LinearProgressIndicator(
                                progress = ratio,
                                modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = palette.brand,
                                trackColor = scheme.surfaceVariant.copy(alpha = 0.6f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "${(ratio * 100).toInt()}%",
                                style = LiquidType.Micro.tabularNumbers(),
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.width(40.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RenQingContactAnalysisScreen(viewModel: RenQingViewModel, year: Int) {
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val allEvents by viewModel.allEvents.collectAsState()
    val allContacts by viewModel.allContacts.collectAsState()
    val yearRange = remember(year) { viewModel.getYearRange(year) }
    val yearEvents = remember(allEvents, year) { allEvents.filter { it.date in yearRange.first..yearRange.second } }

    val contactStats = remember(yearEvents, allContacts) {
        yearEvents.groupBy { it.contactName }.map { (name, events) ->
            val contact = allContacts.find { it.name == name }
            val given = events.filter { it.direction == RenQingDirection.GIVEN }.sumOf { it.amount }
            val received = events.filter { it.direction == RenQingDirection.RECEIVED }.sumOf { it.amount }
            Triple(name, contact?.relationship?.label ?: "未知", Triple(given, received, events.size))
        }.sortedByDescending { it.third.first + it.third.second }
    }

    if (!dataLoaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AppleLoadingIndicator()
        }
        return
    }

    // Liquid Ink 视觉：颜色走 palette / colorScheme，卡片一律 LiquidCard，字阶一律 LiquidType。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = 8.dp, bottom = LiquidSpace.PagePadding)
    ) {
        Text("${year}年关系分析", style = LiquidType.BarTitle, color = scheme.onSurface)
        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        if (contactStats.isEmpty()) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SettingsLeadingIcon(Icons.Default.Person)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text("暂无数据", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                }
            }
        } else {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                contactStats.forEach { (name, rel, stats) ->
                    val (given, received, count) = stats
                    val balance = received - given
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 首字头像：38dp 品牌圆形 + 品牌 14% 底 + 品牌字
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(name.take(1), style = LiquidType.CardTitle, color = palette.brand)
                        }
                        Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, style = LiquidType.ListTitle, color = scheme.onSurface)
                            Text(
                                "${rel} · ${count}笔",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                            Text(
                                "支出¥${String.format("%.2f", given)} 收入¥${String.format("%.2f", received)}",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (balance >= 0) "+¥${String.format("%.2f", balance)}" else "-¥${String.format("%.2f", -balance)}",
                            style = LiquidType.ListTitle.tabularNumbers(),
                            color = if (balance >= 0) palette.income else palette.expense
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = scheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@Composable
fun ContactManagementScreen(viewModel: RenQingViewModel) {
    val allContacts by viewModel.allContacts.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingContact by remember { mutableStateOf<RenQingContact?>(null) }
    var showDeleteConfirm by remember { mutableStateOf<RenQingContact?>(null) }

    if (showAddDialog) {
        AddRenQingContactDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { contact ->
                viewModel.addContact(contact)
                showAddDialog = false
            }
        )
    }

    editingContact?.let { contact ->
        AddRenQingContactDialog(
            editContact = contact,
            onDismiss = { editingContact = null },
            onConfirm = { updated ->
                viewModel.updateContact(updated)
                editingContact = null
            }
        )
    }

    showDeleteConfirm?.let { contact ->
        AppleAlertDialog(
            onDismissRequest = { showDeleteConfirm = null },
            title = "删除联系人",
            message = "确定要删除联系人「${contact.name}」吗？该联系人相关的人情记录不会被删除。",
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showDeleteConfirm = null },
                AppleDialogButton("删除", AppleDialogButtonStyle.DESTRUCTIVE) {
                    viewModel.deleteContact(contact)
                    showDeleteConfirm = null
                }
            )
        )
    }

    // Liquid Ink 视觉：页面底沿用 MainScreen 的全局 LiquidBackdrop，本页只透出、不再铺底。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    // 主操作：品牌渐变药丸（52dp 高 / 26dp 圆角），Brush 与 Shape 都 remember 缓存
    val pillShape = remember { RoundedCornerShape(26.dp) }
    val pillBrush = remember(palette.brand, palette.brandAlt) {
        Brush.horizontalGradient(listOf(palette.brand, palette.brandAlt))
    }
    val pillInteractionSource = remember { MutableInteractionSource() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LiquidSpace.PagePadding)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "共 ${allContacts.size} 位联系人",
                style = LiquidType.Caption.tabularNumbers(),
                color = scheme.onSurfaceVariant
            )
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .height(52.dp)
                    .clip(pillShape)
                    .background(pillBrush)
                    .pressScale(pillInteractionSource),
                shape = pillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = Color.White
                ),
                interactionSource = pillInteractionSource,
                contentPadding = PaddingValues(horizontal = 18.dp),
                elevation = null
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("添加联系人", style = LiquidType.Chip.copy(fontWeight = FontWeight.SemiBold))
            }
        }

        if (allContacts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SettingsLeadingIcon(Icons.Default.Person)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text("暂无联系人", style = LiquidType.CardTitle, color = scheme.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("点击上方按钮添加", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = LiquidSpace.PagePadding,
                    end = LiquidSpace.PagePadding,
                    bottom = LiquidSpace.PagePadding
                ),
                verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
            ) {
                items(allContacts, key = { it.id }) { contact ->
                    val relColor = relationshipColor(contact.relationship)
                    LiquidCard(
                        modifier = Modifier.fillMaxWidth(),
                        material = LiquidMaterial.Glass,
                        size = LiquidSize.Md,
                        isDark = isDark
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 首字头像：38dp 关系色圆形 + 关系色 14% 底
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(color = relColor.copy(alpha = 0.14f), shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    contact.name.take(1),
                                    style = LiquidType.CardTitle,
                                    color = relColor
                                )
                            }
                            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    contact.name,
                                    style = LiquidType.ListTitle,
                                    color = scheme.onSurface,
                                    maxLines = 1
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // 关系标签：方形 chip（LiquidRadius.Xs + 关系色 12% 底）
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                                            .background(relColor.copy(alpha = 0.12f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            contact.relationship.label,
                                            style = LiquidType.Micro,
                                            color = relColor
                                        )
                                    }
                                    if (contact.phone.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            contact.phone,
                                            style = LiquidType.Caption,
                                            color = scheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            // 编辑：38dp 方形图标容器，品牌 14% 底 + 品牌 18dp 图标
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(LiquidRadius.Xs))
                                    .background(palette.brand.copy(alpha = 0.14f))
                                    .clickable { editingContact = contact },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "编辑",
                                    modifier = Modifier.size(18.dp),
                                    tint = palette.brand
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            // 删除：危险操作固定 error 语义色
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(LiquidRadius.Xs))
                                    .background(color = scheme.error.copy(alpha = 0.12f), shape = RoundedCornerShape(LiquidRadius.Xs))
                                    .clickable { showDeleteConfirm = contact },
                                contentAlignment = Alignment.Center
                            ) {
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
            }
        }
    }
}

/**
 * 关系统一到语义色：亲属 = 支出红，朋友 = 品牌，同事 = 警示，其他 = 次级文字色。
 *
 * 只替换原先写死的十六进制关系色，取值全部来自 palette / colorScheme。
 */
@Composable
private fun relationshipColor(type: RelationshipType): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    return when (type) {
        RelationshipType.RELATIVE -> palette.expense
        RelationshipType.FRIEND -> palette.brand
        RelationshipType.COLLEAGUE -> palette.warn
        RelationshipType.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
