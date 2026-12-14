package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.inkqilin.ledger.ui.RenQingViewModel
import com.inkqilin.ledger.ui.component.LiquidBackdrop
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.DEFAULT_PRIMARY_COLOR_HEX
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.inkqilin.ledger.data.CycleType
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.util.NotificationHelper
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler

data class BottomNavItem(
    val route: String,
    val icon: ImageVector,
    val label: String
)

/**
 * 底栏（overlay）实测叠加高度：含 FAB 与 dock 的间距、dock 自身高度以及导航栏安全区。
 *
 * 底栏画在内容之上，页面需要用它给最后一个条目留白；因为实测值已包含 navigationBars，
 * 消费方不应再叠加安全区（避免重复计数）。由 [MainScreen] 测量后下发，未在 MainScreen
 * 内组合时默认 0.dp。
 */
internal val LocalBottomOverlayHeight = compositionLocalOf { 0.dp }


@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BottomNavigationBar(
    showBottomBar: Boolean,
    enableAnimations: Boolean,
    currentPageRoute: String,
    bottomItems: List<BottomNavItem>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    customPrimaryColorHex: String?,
    onTabSelected: (route: String, index: Int) -> Unit,
    onShowFabMenu: () -> Unit,
    onAlbumFabTrigger: () -> Unit,
) {
                            AnimatedVisibility(
                                visible = showBottomBar,
                                enter = if (enableAnimations) {
                                    slideInVertically(
                                        animationSpec = MotionSprings.appearanceTween(),
                                        initialOffsetY = { it }
                                    ) + fadeIn(animationSpec = MotionSprings.appearanceTween())
                                } else {
                                    EnterTransition.None
                                },
                                exit = if (enableAnimations) {
                                    slideOutVertically(
                                        animationSpec = MotionSprings.appearanceTween(),
                                        targetOffsetY = { it }
                                    ) + fadeOut(animationSpec = MotionSprings.appearanceTween())
                                } else {
                                    ExitTransition.None
                                }
                            ) {
        FloatingNavigationContent(
            enableAnimations = enableAnimations,
            currentPageRoute = currentPageRoute,
            bottomItems = bottomItems,
            pagerState = pagerState,
            customPrimaryColorHex = customPrimaryColorHex,
            onTabSelected = onTabSelected,
            onShowFabMenu = onShowFabMenu,
            onAlbumFabTrigger = onAlbumFabTrigger,
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FloatingNavigationContent(
    enableAnimations: Boolean,
    currentPageRoute: String,
    bottomItems: List<BottomNavItem>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    customPrimaryColorHex: String?,
    onTabSelected: (route: String, index: Int) -> Unit,
    onShowFabMenu: () -> Unit,
    onAlbumFabTrigger: () -> Unit,
) {
                                // ══════════════════════════════════════════════
                                //  Apple Music Style Floating Tab Bar
                                //  Lightweight · Minimal · Subtle
                                // ══════════════════════════════════════════════
                                val bgLuminance = MaterialTheme.colorScheme.background.let {
                                    it.red * 0.299f + it.green * 0.587f + it.blue * 0.114f
                                }
                                val isDarkMode = bgLuminance < 0.5f

                                // Liquid token：颜色统一从 LiquidColors 取（spec §1），不再写死
                                val palette = LiquidColors.of(isDarkMode)
                                // 未选中沿用既有取值；选中改为品牌色
                                val unselectedColor = if (isDarkMode) Color.White.copy(alpha = 0.55f) else Color(0xFF8E8E93)
                                val selectedColor = palette.brand

                                // dock：最小 64dp 高 + 32dp 圆角（LiquidRadius.Xl）；FAB：128×52 纯品牌色药丸
                                val showFab = currentPageRoute == "home" || currentPageRoute == "album"
                                val safeAreaBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                                // 3 个 Tab 时保留原布局（dock 在左、FAB 在右）；4/5 个 Tab 时 FAB 会挤掉 dock 的横向空间，
                                // 改为上下排布：dock 占满整行、FAB 浮在 dock 右上方（保留「＋ 记一笔」标签）。
                                val stackFabAboveDock = showFab && bottomItems.size > 3

                                if (stackFabAboveDock) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Space.PageHorizontal)
                                            .padding(bottom = floatingBottomGap + safeAreaBottom),
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        DockFab(
                                            currentPageRoute = currentPageRoute,
                                            fabColor = palette.brand,
                                            fabContentColor = palette.onBrand,
                                            onShowFabMenu = onShowFabMenu,
                                            onAlbumFabTrigger = onAlbumFabTrigger,
                                        )
                                        CapsuleTabBar(
                                            modifier = Modifier.fillMaxWidth(),
                                            isDarkMode = isDarkMode,
                                            enableAnimations = enableAnimations,
                                            bottomItems = bottomItems,
                                            pagerState = pagerState,
                                            selectedColor = selectedColor,
                                            unselectedColor = unselectedColor,
                                            onTabSelected = onTabSelected,
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Space.PageHorizontal)
                                            .padding(bottom = floatingBottomGap + safeAreaBottom),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CapsuleTabBar(
                                            modifier = if (showFab) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                                            isDarkMode = isDarkMode,
                                            enableAnimations = enableAnimations,
                                            bottomItems = bottomItems,
                                            pagerState = pagerState,
                                            selectedColor = selectedColor,
                                            unselectedColor = unselectedColor,
                                            onTabSelected = onTabSelected,
                                        )
                                        if (showFab) {
                                            DockFab(
                                                currentPageRoute = currentPageRoute,
                                                fabColor = palette.brand,
                                                fabContentColor = palette.onBrand,
                                                onShowFabMenu = onShowFabMenu,
                                                onAlbumFabTrigger = onAlbumFabTrigger,
                                            )
                                        }
                                    }
                                }
                            }


/**
 * 底栏右侧 / 上方的「＋ 记一笔」药丸。
 *
 * 颜色由调用点传入（纯品牌色，不再使用渐变）；标签与 contentDescription 保持原有「记一笔」。
 * 3 个 Tab 时与 dock 同行，4/5 个 Tab 时浮在 dock 上方。
 */
@Composable
private fun DockFab(
    currentPageRoute: String,
    fabColor: Color,
    fabContentColor: Color,
    onShowFabMenu: () -> Unit,
    onAlbumFabTrigger: () -> Unit,
) {
    val fabWidth = 128.dp
    val fabHeight = 52.dp
    val fabShape = RoundedCornerShape(26.dp)
    val fabInteractionSource = remember { MutableInteractionSource() }
    val fabScale = animatePressScale(fabInteractionSource)

    Box(
        modifier = Modifier
            .size(fabWidth, fabHeight)
            .clip(fabShape)
            .background(fabColor)
            .clickable(
                interactionSource = fabInteractionSource,
                indication = null
            ) {
                when (currentPageRoute) {
                    "home" -> onShowFabMenu()
                    "album" -> onAlbumFabTrigger()
                }
            }
            .pressScale(fabScale),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = "记一笔",
                tint = fabContentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "记一笔",
                style = LiquidType.Chip.copy(fontWeight = FontWeight.SemiBold),
                color = fabContentColor
            )
        }
    }
}


@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CapsuleTabBar(
    modifier: Modifier,
    isDarkMode: Boolean,
    enableAnimations: Boolean,
    bottomItems: List<BottomNavItem>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    selectedColor: Color,
    unselectedColor: Color,
    onTabSelected: (route: String, index: Int) -> Unit,
) {
    // dock 定稿形态（spec §3）：最小 64dp 高、32dp 圆角；大字体/窄屏下按内容自动增高，文字不裁切
    val capsuleShape = RoundedCornerShape(LiquidRadius.Xl)
    val dockMinHeight = 64.dp
    val palette = LiquidColors.of(isDarkMode)
    val selectedIndicatorShape = RoundedCornerShape(LiquidRadius.Sm)
    // 新反馈：底栏只做纯色实底 + 纯色 1dp 描边，不再画方向渐变描边与上缘高光
    // cardStrength 为实色（亮：白 / 暗：烟灰），足够遮住滚到 dock 后面的内容；
    // 描边同样只用纯色（亮 8% 深色 / 暗 10% 白光），不再走方向渐变
    val dockSurfaceColor = palette.cardStrength
    val dockBorderColor = if (isDarkMode) palette.cardBorderDark else palette.cardBorderLightBottom
    val density = androidx.compose.ui.platform.LocalDensity.current
    var indicatorCenterX by remember { mutableFloatStateOf(0f) }
    var indicatorWidth by remember { mutableStateOf(0.dp) }
    val indicatorX by animateFloatAsState(
        targetValue = indicatorCenterX,
        animationSpec = if (enableAnimations) tween(MotionDurations.FAST, easing = MotionCurves.FastOutSlowIn) else snap(),
        label = "tabIndicatorX",
    )
    val indicatorW by animateDpAsState(
        targetValue = indicatorWidth,
        animationSpec = if (enableAnimations) tween(MotionDurations.FAST, easing = MotionCurves.FastOutSlowIn) else snap(),
        label = "tabIndicatorW",
    )
    val selectedIndex by remember { derivedStateOf { pagerState.currentPage } }

    Box(
        modifier = modifier
            .heightIn(min = dockMinHeight)
            .then(if (enableAnimations) Modifier.shadow(floatingNavShadowElevation, capsuleShape) else Modifier)
            .clip(capsuleShape),
    ) {
        // 纯色实底：足够遮住滚到 dock 后面的内容（不再用半透明玻璃 + 提亮/高光叠层）
        Box(Modifier.matchParentSize().background(dockSurfaceColor))
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(1.dp, dockBorderColor, capsuleShape),
        )
        // 内容层：以 Tab 行自身高度作为 dock 的尺寸来源（大字体时 dock 自动增高，文字不被裁切）。
        // 这里不能用 fillMaxSize：父级高度约束是宽松的，会吃满整块可用高度。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dockMinHeight)
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            // 选中指示胶囊：matchParentSize 不参与尺寸计算，只跟随内容层高度，绘制在 Tab 行之下
            Box(Modifier.matchParentSize()) {
                if (indicatorW > 0.dp) {
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(indicatorX.toInt() - indicatorW.roundToPx() / 2, 0)
                            }
                            .fillMaxHeight()
                            .width(indicatorW)
                            .clip(selectedIndicatorShape)
                            // 选中色：品牌色 16%（spec：不再用 onSurface 8%）
                            .background(palette.brand.copy(alpha = 0.16f)),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bottomItems.forEachIndexed { index, item ->
                    val selected = selectedIndex == index
                    val itemColor = if (selected) selectedColor else unselectedColor
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .onGloballyPositioned { coords ->
                                if (selected) {
                                    val parent = coords.parentCoordinates
                                    if (parent != null) {
                                        val center = coords.size.width / 2
                                        val x = parent.localPositionOf(coords, androidx.compose.ui.geometry.Offset(center.toFloat(), 0f)).x
                                        val width = with(density) { (coords.size.width * 0.9f).toDp() }
                                        if (x != indicatorCenterX) indicatorCenterX = x
                                        if (width != indicatorWidth) indicatorWidth = width
                                    }
                                }
                            }
                            // 选中态语义：selectable(role = Tab) 保留点击/滑动手势，同时补上 selected 无障碍语义
                            .selectable(
                                selected = selected,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onTabSelected(item.route, index) },
                            )
                            .padding(horizontal = 2.dp, vertical = 3.dp),
                    ) {
                        // 新反馈：所有 Tab 常显「图标 + 文字」，选中态只改颜色与指示胶囊
                        Icon(item.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = itemColor)
                        Spacer(Modifier.height(2.dp))
                        // 按 Tab 可用宽度自动收缩字号：3–5 个 Tab + 大字体/窄屏也不截断
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                            val maxLabelSp = ((maxWidth - 4.dp).value / (item.label.length.coerceAtLeast(1) * fontScale))
                                .coerceAtLeast(8f)
                            val labelSp = minOf(11.5f, maxLabelSp)
                            Text(
                                text = item.label,
                                style = LiquidType.Chip.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = labelSp.sp,
                                    lineHeight = (labelSp * 1.3f).sp,
                                ),
                                color = itemColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 二级页导航：避免同一路由重复压栈，导致系统返回需要连按多次 */

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    viewModel: TransactionViewModel,
    renQingViewModel: RenQingViewModel,
    enableAnimations: Boolean = true,
    showStartupSkeleton: Boolean = false,
    externalNavTarget: String? = null,
    onExternalTargetHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val renQingEnabled by renQingViewModel.renQingEnabled.collectAsState()
    val albumEnabled by viewModel.albumEnabled.collectAsState()
    val isAlbumInteracting by viewModel.isAlbumInteracting.collectAsState()
    val customPrimaryColorHex by viewModel.customPrimaryColorHex.collectAsState()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // 底栏是 overlay：实测它压在内容上的总高度（含 dock、FAB 间距与导航栏安全区），
    // 供设置页等需要底部留白的页面使用，页面侧不再重复叠加 navigationBars。
    var bottomOverlayHeight by remember { mutableStateOf(0.dp) }

    val baseItems = remember {
        listOf(
            BottomNavItem("home", Icons.Default.Home, "首页"),
            BottomNavItem("statistics", Icons.Default.List, "统计"),
            BottomNavItem("settings", Icons.Default.Settings, "设置")
        )
    }

    val bottomItems = remember(renQingEnabled, albumEnabled) {
        buildList {
            add(baseItems[0])
            add(baseItems[1])
            if (albumEnabled) {
                add(BottomNavItem("album", Icons.Default.Email, "相册"))
            }
            if (renQingEnabled) {
                add(BottomNavItem("renqing", Icons.Default.Favorite, "人情"))
            }
            add(baseItems[2])
        }
    }

    // 页数与页面 key 共用同一份快照状态，避免功能开关加载时旧 key 闭包读取到新页数。
    val bottomItemsState = rememberUpdatedState(bottomItems)
    val pagerState = rememberPagerState { bottomItemsState.value.size }

    // 以路由而非下标记录当前 Tab：开关人情/相册会增减底部项，下标会错位
    var selectedTabRoute by rememberSaveable { mutableStateOf("home") }
    var aligningPagerToRoute by remember { mutableStateOf(false) }

    // Tab 集合变化后把 pager 对齐到当前路由，避免停留在错误页（跳转走）
    LaunchedEffect(renQingEnabled, albumEnabled) {
        val target = bottomItems.indexOfFirst { it.route == selectedTabRoute }
        val page = if (target >= 0) target else 0
        if (pagerState.currentPage != page || pagerState.settledPage != page) {
            aligningPagerToRoute = true
            try {
                pagerState.scrollToPage(page)
            } finally {
                aligningPagerToRoute = false
            }
        }
    }

    // 用户滑动停稳后记录路由；对齐过程中不回写，防止选中项被错位下标覆盖
    LaunchedEffect(pagerState.settledPage) {
        if (aligningPagerToRoute) return@LaunchedEffect
        bottomItems.getOrNull(pagerState.settledPage)?.let { selectedTabRoute = it.route }
    }

    // 桌面小部件外部导航目标（冷启动/热启动均可到达）
    LaunchedEffect(externalNavTarget) {
        val target = externalNavTarget ?: return@LaunchedEffect
        when {
            target == "main" || target == "home" -> {
                if (navController.currentDestination?.route != "main") {
                    navController.navigate("main") {
                        popUpTo(navController.graph.startDestinationId) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            target == "settings" -> {
                val index = bottomItems.indexOfFirst { it.route == "settings" }
                if (index != -1) {
                    selectedTabRoute = "settings"
                    scope.launch {
                        pagerState.animateScrollToPage(index)
                        if (navController.currentDestination?.route != "main") {
                            navController.navigate("main") {
                                popUpTo(navController.graph.startDestinationId) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                }
            }
            else -> runCatching { navController.navigateSingle(target) }
        }
        onExternalTargetHandled()
    }

    val currentPageRoute = if (pagerState.currentPage < bottomItems.size) {
        bottomItems[pagerState.currentPage].route
    } else {
        "home"
    }
    // 仅在「相册 Tab 且交互中」隐藏底栏，避免 isAlbumInteracting 卡死后无法恢复
    val showBottomBar = currentRoute == "main" && !(currentPageRoute == "album" && isAlbumInteracting)

    // 主页非「首页」Tab 时，系统返回先回首页 Tab，而不是直接退出 App
    BackHandler(enabled = currentRoute == "main" && currentPageRoute != "home") {
        viewModel.setAlbumInteracting(false)
        selectedTabRoute = "home"
        scope.launch {
            val homeIndex = bottomItems.indexOfFirst { it.route == "home" }
            if (homeIndex != -1) {
                pagerState.animateScrollToPage(homeIndex)
            }
        }
    }

    // 离开相册 Tab 后强制复位底栏隐藏标记
    LaunchedEffect(currentPageRoute, currentRoute) {
        if (currentRoute != "main" || currentPageRoute != "album") {
            viewModel.setAlbumInteracting(false)
        }
    }

    // Sync Pager with Bottom Nav selection (initial sync)
    LaunchedEffect(currentRoute) {
        if (currentRoute != "main") {
            // If we are on a sub-page, we don't sync
        }
    }

    val topBarTitle = when {
        currentRoute == "main" -> {
            when (currentPageRoute) {
                "home" -> "墨麒麟记账"
                "statistics" -> "统计"
                "renqing" -> "人情账本"
                "album" -> "记账相册"
                "settings" -> "设置"
                else -> "墨麒麟记账"
            }
        }
        currentRoute == "search" -> "搜索"
        currentRoute?.startsWith("add_transaction") == true -> "记一笔"
        currentRoute?.startsWith("edit_transaction") == true -> "编辑账单"
        currentRoute == "add_renqing_event" -> "添加事件"
        currentRoute == "category_management" -> "分类管理"
        currentRoute?.startsWith("renqing_contact_detail") == true -> "联系人详情"
        currentRoute?.startsWith("renqing_month_detail") == true -> "月度详情"
        currentRoute?.startsWith("renqing_tag_stats") == true -> "标签统计"
        currentRoute?.startsWith("renqing_contact_analysis") == true -> "关系分析"
        currentRoute == "renqing_stats" -> "人情统计"
        currentRoute?.startsWith("category_transactions") == true -> "分类账单"
        currentRoute == "contact_management" -> "联系人管理"
        currentRoute == "currency_management" -> "币种卡片管理"
        currentRoute == "keyword_category_management" -> "关键词管理"
        currentRoute == "ai_config" || currentRoute == "ocr_config" -> "AI 服务配置"
        currentRoute == "smart_analysis" -> "智能分析"
        currentRoute == "bill_import" -> "导入账单"
        currentRoute == "cloud_backup" -> "数据备份"
        currentRoute?.startsWith("backup_auto_schedule") == true -> "自动备份设置"
        currentRoute == "ocr_batch_recognition" -> "OCR 批量识别"
        currentRoute == "asset_management" -> "资产管理"
        currentRoute?.startsWith("cycle_bill_edit") == true -> {
            val billId = navBackStackEntry?.arguments?.getLong("billId") ?: 0L
            if (billId > 0L) "编辑周期账单" else "新建周期账单"
        }
        currentRoute == "cycle_bill_list" -> "周期账单"
        currentRoute == "recycle_bin" -> "回收站"
        else -> "墨麒麟记账"
    }

    val showBackButton = currentRoute != "main"

    val showTopBar = currentRoute != "main" || currentPageRoute != "album"

    // FAB menu state (rendered in bottom bar, shared across pages)
    var showFabMenu by remember { mutableStateOf(false) }
    
    // 子页面可覆盖的 TopAppBar 状态
    val customTopBarTitle = remember { mutableStateOf<String?>(null) }
    val customBackAction = remember { mutableStateOf<(() -> Unit)?>(null) }
    val cloudBackupOpenSettings = remember { mutableStateOf(false) }
    val albumFabTrigger = remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ocrEnabled by viewModel.ocrEnabled.collectAsState()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AnimatedVisibility(
                visible = showTopBar,
                enter = if (enableAnimations) {
                    fadeIn(MotionSprings.appearanceTween()) + slideInVertically(
                        animationSpec = MotionSprings.appearanceTween(),
                        initialOffsetY = { -it }
                    )
                } else EnterTransition.None,
                exit = if (enableAnimations) {
                    fadeOut(MotionSprings.appearanceTween()) + slideOutVertically(
                        animationSpec = MotionSprings.appearanceTween(),
                        targetOffsetY = { -it }
                    )
                } else ExitTransition.None
            ) {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                    title = {
                        AnimatedContent(
                            targetState = customTopBarTitle.value ?: topBarTitle,
                            transitionSpec = {
                                if (enableAnimations) {
                                    fadeIn(tween(MotionDurations.FAST)) togetherWith
                                        fadeOut(tween(MotionDurations.FAST))
                                } else {
                                    EnterTransition.None togetherWith ExitTransition.None
                                }
                            },
                            label = "topBarTitle"
                        ) { title ->
                            Text(
                                title,
                                style = LiquidType.BarTitle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    navigationIcon = {
                        AnimatedVisibility(
                            visible = showBackButton,
                            enter = if (enableAnimations) {
                                fadeIn(MotionSprings.interactive()) + scaleIn(
                                    animationSpec = MotionSprings.interactive(),
                                    initialScale = 0.8f
                                )
                            } else {
                                EnterTransition.None
                            },
                            exit = if (enableAnimations) {
                                fadeOut(MotionSprings.interactive()) + scaleOut(
                                    animationSpec = MotionSprings.interactive(),
                                    targetScale = 0.8f
                                )
                            } else {
                                ExitTransition.None
                            }
                        ) {
                            // 40dp 圆形底返回按钮（效果图 03/05 顶栏）
                            val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                            val palette = LiquidColors.of(dark)
                            IconButton(onClick = { (customBackAction.value ?: { navController.popBackStack() })() }) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (dark) Color.White.copy(alpha = 0.08f)
                                            else Color.White.copy(alpha = 0.84f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (dark) palette.cardBorderDark else palette.cardBorderLightBottom,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.ArrowBack,
                                        contentDescription = "返回",
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        // 主页搜索按钮
                        AnimatedVisibility(
                            visible = currentRoute == "main" && currentPageRoute == "home",
                            enter = if (enableAnimations) fadeIn(MotionSprings.interactive()) else EnterTransition.None,
                            exit = if (enableAnimations) fadeOut(MotionSprings.interactive()) else ExitTransition.None
                        ) {
                            IconButton(onClick = { navController.navigateSingle("search") }) {
                                Icon(Icons.Default.Search, contentDescription = "搜索")
                            }
                        }
                        // 人情账本添加按钮
                        AnimatedVisibility(
                            visible = currentRoute == "main" && currentPageRoute == "renqing",
                            enter = if (enableAnimations) fadeIn(MotionSprings.interactive()) else EnterTransition.None,
                            exit = if (enableAnimations) fadeOut(MotionSprings.interactive()) else ExitTransition.None
                        ) {
                            IconButton(onClick = { navController.navigateSingle("add_renqing_event") }) {
                                Icon(Icons.Default.Add, contentDescription = "添加事件")
                            }
                        }
                        // 云备份：COS 设置
                        AnimatedVisibility(
                            visible = currentRoute == "cloud_backup",
                            enter = if (enableAnimations) fadeIn(MotionSprings.interactive()) else EnterTransition.None,
                            exit = if (enableAnimations) fadeOut(MotionSprings.interactive()) else ExitTransition.None
                        ) {
                            IconButton(onClick = { cloudBackupOpenSettings.value = true }) {
                                Icon(Icons.Default.Settings, contentDescription = "COS 设置")
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        // Keep the page measured at full height and overlay the floating bar on it.
        // The last list item remains visible through each page's own bottom inset.
        Box(modifier = Modifier.fillMaxSize()) {
            // 页面底：v2 纯色底（组件已去掉渐变/色雾），铺满整屏（含透明顶栏背后）
            LiquidBackdrop(isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f)
            CompositionLocalProvider(LocalBottomOverlayHeight provides bottomOverlayHeight) {
                MainNavGraph(
                    navController = navController,
                    viewModel = viewModel,
                    renQingViewModel = renQingViewModel,
                    enableAnimations = enableAnimations,
                    showStartupSkeleton = showStartupSkeleton,
                    innerPadding = innerPadding,
                    currentRoute = currentRoute,
                    pagerState = pagerState,
                    bottomItemsState = bottomItemsState,
                    albumFabTrigger = albumFabTrigger,
                    cloudBackupOpenSettings = cloudBackupOpenSettings,
                    customTopBarTitle = customTopBarTitle,
                    customBackAction = customBackAction,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    // 实测底栏压在内容上的高度（含导航栏安全区），变化时下发给页面做底部留白
                    .onGloballyPositioned { coords ->
                        val measured = with(density) { coords.size.height.toDp() }
                        if (measured != bottomOverlayHeight) bottomOverlayHeight = measured
                    }
            ) {
            BottomNavigationBar(
                showBottomBar = showBottomBar,
                enableAnimations = enableAnimations,
                currentPageRoute = currentPageRoute,
                bottomItems = bottomItems,
                pagerState = pagerState,
                customPrimaryColorHex = customPrimaryColorHex,
                onTabSelected = { route, index ->
                    selectedTabRoute = route
                    // 点击直接切到目标页；手势滑动仍由 Pager 驱动。
                    scope.launch { pagerState.scrollToPage(index) }
                },
                onShowFabMenu = { showFabMenu = true },
                onAlbumFabTrigger = { albumFabTrigger.value = true },
            )
            }
        }
    }

    // FAB Bottom Sheet (shared across pages, triggered from bottom bar)
    if (showFabMenu) {
        // Liquid Ink 视觉（spec §4 / §4.5）：sheet 本体透明，由一层 LiquidCard(Strong, Lg) 承载，
        // 顶角 28dp 圆角取自 LiquidRadius.Lg；颜色一律走 palette / colorScheme，不写死色值。
        val fabMenuIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val fabMenuPalette = LiquidColors.of(fabMenuIsDark)

        // 条目视觉模板：LiquidCard(Glass, Sm) + 40dp 品牌色图标容器 + BarTitle/Caption + chevron。
        // onClick 由各条目传入原有 action，本模板不含任何业务逻辑。
        @Composable
        fun FabMenuItem(
            icon: ImageVector,
            title: String,
            subtitle: String,
            onClick: () -> Unit
        ) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                onClick = onClick,
                isDark = fabMenuIsDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(fabMenuPalette.brand.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = fabMenuPalette.brand
                        )
                    }
                    Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            title,
                            style = LiquidType.BarTitle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            subtitle,
                            style = LiquidType.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                    Icon(
                        Icons.Default.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showFabMenu = false },
            sheetState = sheetState,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(LiquidRadius.Lg),
            dragHandle = null,
            // 1.2.1 的形参是 windowInsets（WindowInsets），置零后由卡片自己按 navigationBars 留白
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Strong,
                size = LiquidSize.Lg,
                isDark = fabMenuIsDark
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 底部再叠加 navigationBars 内边距（卡片底色继续铺到屏幕底，不留缝）
                        .navigationBarsPadding()
                ) {
                    // 拖拽条 36×4dp：4dp 高配全圆角，视觉上即 2dp 半径
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(36.dp, 4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
                    )
                    Spacer(modifier = Modifier.height(LiquidSpace.CardPadding))

                    if (ocrEnabled) {
                        FabMenuItem(
                            icon = Icons.Default.Search,
                            title = "OCR 批量识别",
                            subtitle = "拍照或选择图片自动识别账单",
                            onClick = {
                                showFabMenu = false
                                navController.navigateSingle("ocr_batch_recognition")
                            }
                        )
                        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    }

                    FabMenuItem(
                        icon = Icons.Default.Star,
                        title = "资产管理",
                        subtitle = "管理多币种资产和账户",
                        onClick = {
                            showFabMenu = false
                            navController.navigateSingle("asset_management")
                        }
                    )
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

                    FabMenuItem(
                        icon = Icons.Default.DateRange,
                        title = "周期账单",
                        subtitle = "管理周期性账单和提醒",
                        onClick = {
                            showFabMenu = false
                            navController.navigateSingle("cycle_bill_list")
                        }
                    )
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

                    FabMenuItem(
                        icon = Icons.Default.Star,
                        title = "多功能计算",
                        subtitle = "复利、个税、储蓄、分期计算器",
                        onClick = {
                            showFabMenu = false
                            navController.navigateSingle("calculator_hub")
                        }
                    )
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

                    FabMenuItem(
                        icon = Icons.Default.Edit,
                        title = "手动记一笔",
                        subtitle = "手动输入单条账单",
                        onClick = {
                            showFabMenu = false
                            navController.navigateSingle("add_transaction")
                        }
                    )
                }
            }
        }
    }
}
