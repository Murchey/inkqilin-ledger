package com.inkqilin.ledger.widget

import android.Manifest
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inkqilin.ledger.LedgerApplication
import com.inkqilin.ledger.R
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.repository.LedgerRepositories
import com.inkqilin.ledger.util.ThemeManager
import com.inkqilin.ledger.util.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.Locale

/**
 * 概览小部件「预算展示」的仪器回归测试（真实 AppWidgetHost 挂载）。
 *
 * 覆盖：small / big 两套布局经真实 AppWidgetHost 挂载、超支 125% 同时进度条封顶 100、
 * 改预算后刷新到预期（50% / 50），全程只走 provider 真实的 updateAppWidget 投递链路。
 *
 * 运行约束（缺一不可，否则 JUnit Assume 跳过而不是通过）：
 * 1. 必须显式 opt-in：`-e widgetHost true`；
 * 2. 必须是模拟器（fingerprint / hardware / product 判定）；本仓库只在隔离的 emulator-5580 上跑；
 * 3. 可选 `-e widgetSerial emulator-5580`，用于确认没有跑到别的设备。
 *
 * 设备侧前置授权（绑定失败会直接失败并打印原因，不会被当成通过）：
 * `adb shell appwidget grantbind --package com.inkqilin.ledger --user 0`
 * 若未授权，测试会再尝试 `adoptShellPermissionIdentity(BIND_APPWIDGET)`；两条路都不通就失败。
 *
 * 数据安全：只插入一条带唯一 uuid 的临时支出并在 @After 删除，月度预算读取原值并在 @After 还原；
 * AppWidgetHost / appWidgetId 在 @After 全部删除；不发起任何网络请求。
 */
@RunWith(AndroidJUnit4::class)
class OverviewWidgetRenderingTest {

    private companion object {
        const val TAG = "OverviewWidgetItest"
        const val ARG_WIDGET_HOST = "widgetHost"
        const val ARG_WIDGET_SERIAL = "widgetSerial"
        const val HOST_ID = 5456
        const val WAIT_TIMEOUT_MS = 12_000L
        const val TEMP_NOTE = "[itest] 小部件预算回归"
    }

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private lateinit var context: Context
    private lateinit var manager: AppWidgetManager
    private lateinit var providerComponent: ComponentName
    private lateinit var theme: ThemeManager
    private lateinit var repos: LedgerRepositories

    @Volatile
    private var host: AppWidgetHost? = null

    @Volatile
    private var hostView: AppWidgetHostView? = null

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var originalBudget: Double? = null
    private var tempTransaction: Transaction? = null
    private var adoptedShellPermission = false
    private val evidence = StringBuilder()

    @Before
    fun requireOptInOnEmulator() {
        val arguments = InstrumentationRegistry.getArguments()
        Assume.assumeTrue(
            "未显式 opt-in：请使用 -e $ARG_WIDGET_HOST true 运行，避免误跑到用户设备",
            arguments.getString(ARG_WIDGET_HOST) == "true"
        )
        Assume.assumeTrue(
            "非模拟器（fingerprint=${Build.FINGERPRINT}, hardware=${Build.HARDWARE}），跳过",
            isEmulator()
        )
        val expectedSerial = arguments.getString(ARG_WIDGET_SERIAL)?.trim().orEmpty()
        val actualSerial = deviceSerial()
        if (expectedSerial.isNotEmpty() && actualSerial.isNotBlank() && actualSerial != "unknown") {
            Assume.assumeTrue(
                "设备不是 $expectedSerial（当前 $actualSerial），跳过，避免污染非隔离设备",
                expectedSerial == actualSerial
            )
        }
        context = ApplicationProvider.getApplicationContext()
        manager = AppWidgetManager.getInstance(context)
        providerComponent = ComponentName(context, OverviewWidgetProvider::class.java)
        theme = ThemeManager(context)
        repos = LedgerRepositories.get(context)
    }

    @After
    fun cleanUp() {
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            runCatching { host?.deleteAppWidgetId(appWidgetId) }
        }
        runCatching { host?.stopListening() }
        runCatching { host?.deleteHost() }
        host = null
        hostView = null
        appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

        tempTransaction?.let { transaction ->
            runCatching { runBlocking { repos.transactions.deleteTransaction(transaction) } }
        }
        tempTransaction = null

        originalBudget?.let { budget ->
            runCatching { runBlocking { ThemeManager(context).setMonthlyBudget(budget) } }
        }
        originalBudget = null

        if (adoptedShellPermission) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { instrumentation.uiAutomation.dropShellPermissionIdentity() }
            }
            adoptedShellPermission = false
        }
        if (evidence.isNotEmpty()) Log.i(TAG, evidence.toString())
    }

    @Test
    fun allWidgetTypesRefreshImmediatelyAfterThemeSave() {
        val originalTheme = runBlocking { theme.themeMode.first() }
        val labelIds = listOf(R.id.ov_balance, R.id.q1_label, R.id.calc1_label)
        try {
            WidgetUpdater.PROVIDERS.forEachIndexed { index, provider ->
                providerComponent = ComponentName(context, provider)
                val info = manager.getInstalledProvidersForPackage(context.packageName, Process.myUserHandle())
                    .first { it.provider == providerComponent }
                val widgetHost = AppWidgetHost(context, HOST_ID)
                host = widgetHost
                appWidgetId = widgetHost.allocateAppWidgetId()
                try {
                    instrumentation.runOnMainSync {
                        hostView = widgetHost.createView(context, appWidgetId, info)
                    }
                    bindOverviewWidget(info)
                    assertTrue(waitForTestThread("绑定主题测试小组件", 5_000L) {
                        manager.getAppWidgetInfo(appWidgetId)?.provider == providerComponent
                    })
                    instrumentation.runOnMainSync { widgetHost.startListening() }
                    listOf(110, 250).forEach { size ->
                        setWidgetSize(size, size)
                        listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.AUTO).forEach { mode ->
                            runBlocking { theme.setThemeMode(mode) }
                            val expected = WidgetUtils.textColor(WidgetUtils.isDark(context, mode))
                            // No refresh request here: saving the preference must trigger the real broadcast.
                            assertTrue("主题保存后未刷新 provider=$provider size=$size mode=$mode",
                                waitForHostView("主题保存自动刷新", 5_000L) {
                                    hostView?.findViewById<TextView>(labelIds[index])?.currentTextColor == expected
                                })
                        }
                    }
                } finally {
                    widgetHost.deleteAppWidgetId(appWidgetId)
                    instrumentation.runOnMainSync { widgetHost.stopListening() }
                    widgetHost.deleteHost()
                    appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                    hostView = null
                    host = null
                }
            }
        } finally {
            runBlocking { theme.setThemeMode(originalTheme) }
        }
    }

    @Test
    fun explicitWidgetThemeOverridesSystemAndAutoFollowsIt() {
        listOf(false, true).forEach { systemDark ->
            val configuration = android.content.res.Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (systemDark) android.content.res.Configuration.UI_MODE_NIGHT_YES
                    else android.content.res.Configuration.UI_MODE_NIGHT_NO
            }
            val configured = context.createConfigurationContext(configuration)
            assertEquals(false, WidgetUtils.isDark(configured, ThemeMode.LIGHT))
            assertEquals(true, WidgetUtils.isDark(configured, ThemeMode.DARK))
            assertEquals(systemDark, WidgetUtils.isDark(configured, ThemeMode.AUTO))
        }
    }

    @Test
    fun overviewWidgetRendersBudgetThroughRealAppWidgetHost() {
        val registered = manager.getInstalledProvidersForPackage(context.packageName, Process.myUserHandle())
            .firstOrNull { it.provider == providerComponent }
        assertNotNull(
            "系统未注册 OverviewWidgetProvider（component=$providerComponent），无法做真实宿主挂载测试",
            registered
        )
        val info = registered!!

        originalBudget = runBlocking { theme.monthlyBudget.first() }
        val showAmount = runBlocking { theme.widgetShowAmount.first() }
        val defaultCurrency = runBlocking { repos.currencyAssets.getAllAssets().first() }
            .firstOrNull { it.isDefault }?.code?.trim()?.takeIf { it.isNotBlank() } ?: "CNY"

        // 只插入一条带唯一 uuid 的临时支出：@After 会删除，不动用户已有账单。
        val now = System.currentTimeMillis()
        val temp = Transaction(
            amount = 1_250.0,
            category = "其他",
            note = TEMP_NOTE,
            date = now,
            type = TransactionType.EXPENSE,
            currency = defaultCurrency,
            uuid = "itest-overview-widget-$now"
        )
        val rowId = runBlocking { repos.transactions.insertTransactionIgnore(temp) }
        assertTrue("临时账单写入失败（rowId=$rowId），数据未准备完成", rowId > 0L)
        tempTransaction = temp.copy(id = rowId)

        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val monthIndex = calendar.get(Calendar.MONTH)
        val monthStart = Calendar.getInstance().apply {
            set(year, monthIndex, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthEnd = Calendar.getInstance().apply {
            set(year, monthIndex, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, 1)
        }.timeInMillis - 1L

        // 与 provider 同口径：同币种、同自然月的支出合计（已含刚插入的临时账）。
        val budgetMonthExpense = sumBudgetMonthExpense(
            monthStart, monthEnd, year, monthIndex, defaultCurrency
        )
        assertTrue("本月同币种支出应 > 0（得到 $budgetMonthExpense）", budgetMonthExpense > 0.0)

        val income = runBlocking { repos.transactions.getIncomeSumByRangeSync(monthStart, monthEnd) }
        val expense = runBlocking { repos.transactions.getExpenseSumByRangeSync(monthStart, monthEnd) }
        val expectedBalance = "余 " + WidgetUtils.amount(showAmount, income - expense)

        // ── 真实宿主：分配 id → 创建 host view → 绑定 provider ──
        val widgetHost = AppWidgetHost(context, HOST_ID)
        host = widgetHost
        val id = widgetHost.allocateAppWidgetId()
        assertTrue(
            "AppWidgetHost.allocateAppWidgetId 返回无效 id=$id（AppWidget 服务不可用）",
            id != AppWidgetManager.INVALID_APPWIDGET_ID
        )
        appWidgetId = id

        instrumentation.runOnMainSync {
            hostView = widgetHost.createView(context, id, info)
        }
        assertNotNull("AppWidgetHost.createView 返回 null，无法建立宿主视图", hostView)
        val view = hostView!!
        assertEquals("host view 未持有分配的 appWidgetId", id, view.appWidgetId)

        val bindDetail = bindOverviewWidget(info)
        evidence.append("bind: ").append(bindDetail).append("; ")
        val bound = waitForTestThread("绑定后 getAppWidgetInfo 可见", 5_000L) {
            manager.getAppWidgetInfo(id)?.provider == providerComponent
        }
        assertTrue(
            "绑定 OverviewWidgetProvider 失败（appWidgetId=$id，getAppWidgetInfo=${manager.getAppWidgetInfo(id)}）。$bindDetail",
            bound
        )

        // 注册宿主回调：此后 provider 的 updateAppWidget 会经系统投递到 host view。
        instrumentation.runOnMainSync { widgetHost.startListening() }

        // ── big：250x250，预算 = 支出/1.25，百分比 125%，进度条封顶 100 ──
        runBlocking { theme.setMonthlyBudget(budgetMonthExpense / 1.25) }
        setWidgetSize(250, 250)
        assertTrue(
            "updateAppWidgetOptions 未生效，实际=${manager.getAppWidgetOptions(id)}",
            waitForTestThread("250x250 尺寸选项生效", 5_000L) {
                manager.getAppWidgetOptions(id)
                    .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) == 250
            }
        )

        val expectedOverBudget = "$defaultCurrency 125%"
        val bigRendered = renderUntil("big 超支 125%") {
            val root = hostView ?: return@renderUntil false
            root.findViewById<View>(R.id.overview_root) != null &&
                root.findViewById<TextView>(R.id.ov_budget_pct)?.text?.toString() == expectedOverBudget
        }
        assertTrue(
            "big 布局的 125% 预算文案未渲染到 host view（${describeHostView()}）",
            bigRendered
        )
        assertHostViewMounts(250, "big")
        val overState = onMain {
            val bar = view.findViewById<ProgressBar>(R.id.ov_budget_progress)
                ?: return@onMain intArrayOf(-1, -1, 0)
            intArrayOf(bar.progress, bar.max, bar.progressTintList?.defaultColor ?: 0)
        }
        assertTrue("big 布局缺少预算进度条 ov_budget_progress（progress=${overState[0]}）", overState[0] >= 0)
        assertEquals("超支时进度条仍应封顶 100（实际=${overState[0]}）", 100, overState[0])
        assertEquals("进度条 max 应为 100", 100, overState[1])
        assertEquals("超支时进度条应为告警红", WidgetUtils.OVERDUE_RED, overState[2])
        assertNotNull("big 布局缺少 Top3 行 ov_top1_name", onMain { view.findViewById<View>(R.id.ov_top1_name) })
        assertNotNull("big 布局缺少分隔线 ov_divider", onMain { view.findViewById<View>(R.id.ov_divider) })
        evidence.append("big: pct=${expectedOverBudget}, bar=${overState[0]}/${overState[1]}; ")

        // ── 改预算后刷新：预算 = 支出x2，百分比 50%，进度 50 ──
        runBlocking { theme.setMonthlyBudget(budgetMonthExpense * 2.0) }
        val expectedHalf = "$defaultCurrency 50%"
        val halfRendered = renderUntil("改预算后 50%") {
            val root = hostView ?: return@renderUntil false
            root.findViewById<TextView>(R.id.ov_budget_pct)?.text?.toString() == expectedHalf
        }
        assertTrue(
            "修改预算后未刷新到 50%（${describeHostView()}）",
            halfRendered
        )
        val halfState = onMain {
            val bar = view.findViewById<ProgressBar>(R.id.ov_budget_progress)
                ?: return@onMain intArrayOf(-1, -1)
            intArrayOf(bar.progress, bar.max)
        }
        assertTrue("修改预算后 big 布局缺少预算进度条（progress=${halfState[0]}）", halfState[0] >= 0)
        assertEquals("50% 时进度条应为 50（实际=${halfState[0]}）", 50, halfState[0])
        assertEquals(100, halfState[1])
        evidence.append("after-budget-edit: pct=${expectedHalf}, bar=${halfState[0]}; ")

        // ── small：110x110，换成 small 布局并真实挂载 ──
        setWidgetSize(110, 110)
        assertTrue(
            "小尺寸选项未生效，实际=${manager.getAppWidgetOptions(id)}",
            waitForTestThread("110x110 尺寸选项生效", 5_000L) {
                manager.getAppWidgetOptions(id)
                    .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) == 110
            }
        )
        val smallRendered = renderUntil("small 布局挂载") {
            val root = hostView ?: return@renderUntil false
            root.findViewById<View>(R.id.overview_root) != null &&
                root.findViewById<View>(R.id.ov_budget_progress) == null &&
                root.findViewById<TextView>(R.id.ov_balance)?.text?.toString()?.startsWith("余 ") == true
        }
        assertTrue(
            "small 布局未挂载到 host view（${describeHostView()}，余额应形如 $expectedBalance）",
            smallRendered
        )
        assertHostViewMounts(110, "small")
        assertNull("small 布局不应包含预算进度条", onMain { view.findViewById<View>(R.id.ov_budget_progress) })
        assertNull("small 布局不应包含周期账单按钮", onMain { view.findViewById<View>(R.id.ov_cycle_btn) })
        assertNotNull("small 布局缺少记一笔按钮", onMain { view.findViewById<View>(R.id.ov_add_btn) })
        evidence.append("small: balance=$expectedBalance; ")

        Log.i(TAG, "真实 host 挂载验证通过：$evidence")
    }

    /**
     * 备用最小验证：直接用真实 [RemoteViews.apply] inflate small / big 两套布局。
     *
     * 这条只证明布局与 RemoteViews 动作可 inflate，**不代表桌面挂载通过**；
     * 真实挂载结论只能来自 [overviewWidgetRendersBudgetThroughRealAppWidgetHost]。
     */
    @Test
    fun remoteViewsLayoutsInflateWithoutHost() {
        val big = RemoteViews(context.packageName, R.layout.widget_overview_big)
        big.setTextViewText(R.id.ov_budget_pct, "CNY 125%")
        big.setProgressBar(R.id.ov_budget_progress, 100, 100, false)
        big.setColorStateList(
            R.id.ov_budget_progress,
            "setProgressTintList",
            ColorStateList.valueOf(WidgetUtils.OVERDUE_RED)
        )
        // 所有 View 读取都回到主线程，避免跨线程摸视图树。
        val bigState = onMain {
            val root = big.apply(context, FrameLayout(context))
            val bar = root.findViewById<ProgressBar>(R.id.ov_budget_progress)
            InflatedLayout(
                hasRoot = root.findViewById<View>(R.id.overview_root) != null,
                hasBalance = root.findViewById<View>(R.id.ov_balance) != null,
                hasAddButton = root.findViewById<View>(R.id.ov_add_btn) != null,
                hasBudgetPercent = root.findViewById<View>(R.id.ov_budget_pct) != null,
                hasBudgetProgress = bar != null,
                hasTopRow = root.findViewById<View>(R.id.ov_top1_name) != null,
                percentText = root.findViewById<TextView>(R.id.ov_budget_pct)?.text?.toString(),
                progress = bar?.progress ?: -1,
                max = bar?.max ?: -1,
                tint = bar?.progressTintList?.defaultColor ?: 0
            )
        }
        assertTrue("big 布局缺少 overview_root", bigState.hasRoot)
        assertTrue("big 布局缺少余额文本", bigState.hasBalance)
        assertTrue("big 布局缺少记一笔按钮", bigState.hasAddButton)
        assertTrue("big 布局缺少预算百分比文本", bigState.hasBudgetPercent)
        assertTrue("big 布局缺少预算进度条", bigState.hasBudgetProgress)
        assertTrue("big 布局缺少 Top3 行 ov_top1_name", bigState.hasTopRow)
        assertEquals("RemoteViews.setTextViewText 未生效", "CNY 125%", bigState.percentText)
        assertEquals("RemoteViews.setProgressBar 未生效（progress）", 100, bigState.progress)
        assertEquals("进度条 max 应为 100", 100, bigState.max)
        assertEquals("RemoteViews.setColorStateList 未生效", WidgetUtils.OVERDUE_RED, bigState.tint)

        val small = RemoteViews(context.packageName, R.layout.widget_overview_small)
        val smallState = onMain {
            val root = small.apply(context, FrameLayout(context))
            InflatedLayout(
                hasRoot = root.findViewById<View>(R.id.overview_root) != null,
                hasBalance = root.findViewById<View>(R.id.ov_balance) != null,
                hasAddButton = root.findViewById<View>(R.id.ov_add_btn) != null,
                hasBudgetPercent = root.findViewById<View>(R.id.ov_budget_pct) != null,
                hasBudgetProgress = root.findViewById<View>(R.id.ov_budget_progress) != null,
                hasTopRow = root.findViewById<View>(R.id.ov_top1_name) != null,
                percentText = null,
                progress = -1,
                max = -1,
                tint = 0
            )
        }
        assertTrue("small 布局缺少 overview_root", smallState.hasRoot)
        assertTrue("small 布局缺少余额文本", smallState.hasBalance)
        assertTrue("small 布局缺少记一笔按钮", smallState.hasAddButton)
        assertTrue("small 布局不应包含预算百分比文本（预算区只在 big 布局）", !smallState.hasBudgetPercent)
        assertTrue("small 布局不应包含预算进度条", !smallState.hasBudgetProgress)
        assertTrue("small 布局不应包含 Top3 行", !smallState.hasTopRow)

        Log.i(TAG, "RemoteViews.apply 直接 inflate small/big 成功（仅布局 inflate，不代表桌面挂载）")
    }

    private data class InflatedLayout(
        val hasRoot: Boolean,
        val hasBalance: Boolean,
        val hasAddButton: Boolean,
        val hasBudgetPercent: Boolean,
        val hasBudgetProgress: Boolean,
        val hasTopRow: Boolean,
        val percentText: String?,
        val progress: Int,
        val max: Int,
        val tint: Int
    )

    // ── 绑定 ──

    @Suppress("DEPRECATION")
    private fun bindOverviewWidget(info: AppWidgetProviderInfo): String {
        val direct = runCatching { manager.bindAppWidgetIdIfAllowed(appWidgetId, providerComponent) }
        if (direct.getOrDefault(false)) {
            return "直接 bindAppWidgetIdIfAllowed 成功（宿主已持有 appwidget grantbind 授权）"
        }

        // adoptShellPermissionIdentity 自 API 28 起提供；更老的系统上直接跳过这条路。
        val adoption: Result<Unit> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                instrumentation.uiAutomation.adoptShellPermissionIdentity(Manifest.permission.BIND_APPWIDGET)
            }
        } else {
            Result.failure(UnsupportedOperationException("adoptShellPermissionIdentity 需要 API 28+"))
        }
        if (adoption.isSuccess) adoptedShellPermission = true
        val afterAdopt = if (adoption.isSuccess) {
            runCatching { manager.bindAppWidgetIdIfAllowed(appWidgetId, providerComponent) }
        } else {
            null
        }
        if (afterAdopt?.getOrDefault(false) == true) {
            return "直接 bind 失败，adoptShellPermissionIdentity(BIND_APPWIDGET) 后 bind 成功"
        }

        return buildString {
            append("直接 bind 返回 ")
            append(direct.getOrNull() ?: "异常:${direct.exceptionOrNull()?.javaClass?.simpleName}")
            append("；adoptShellPermissionIdentity 结果=")
            append(
                if (adoption.isSuccess) "成功"
                else "失败:${adoption.exceptionOrNull()?.javaClass?.simpleName}:${adoption.exceptionOrNull()?.message}"
            )
            append("；adopt 后 bind 返回 ")
            append(afterAdopt?.getOrNull() ?: "异常:${afterAdopt?.exceptionOrNull()?.javaClass?.simpleName}")
            append("；provider=${info.provider}")
            append("；请在隔离模拟器执行 adb shell appwidget grantbind --package ${context.packageName} --user 0 后重跑")
        }
    }

    // ── 渲染驱动 ──
    // Require delivery through the production refresh broadcast. A direct provider call would hide regressions.
    private fun renderUntil(description: String, condition: () -> Boolean): Boolean {
        LedgerApplication.refreshWidgets()
        val rendered = waitForHostView(description, WAIT_TIMEOUT_MS, condition)
        evidence.append(description).append(" via refresh broadcast: ").append(rendered).append("; ")
        return rendered
    }

    /**
     * 直接写 widget options：provider 的 widgetSize() 读的就是这份 bundle，
     * 因此 250x250 / 110x110 会精确命中 big / small 分支。
     */
    private fun setWidgetSize(widthDp: Int, heightDp: Int) {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
            putInt(
                AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
            )
        }
        val result = runCatching { manager.updateAppWidgetOptions(appWidgetId, options) }
        assertTrue(
            "updateAppWidgetOptions(${widthDp}x${heightDp}) 失败：${result.exceptionOrNull()}",
            result.isSuccess
        )
    }

    /** 真实 measure + layout 一次，确认 RemoteViews 根节点确实挂在宿主视图里（不依赖 Activity / Window）。 */
    private fun assertHostViewMounts(sizeDp: Int, label: String) {
        val probe = onMain {
            val view = hostView ?: return@onMain intArrayOf(0, 0, 0, -1)
            val px = (sizeDp * view.resources.displayMetrics.density).toInt()
            val spec = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)
            view.measure(spec, spec)
            view.layout(0, 0, px, px)
            intArrayOf(
                view.measuredWidth,
                view.childCount,
                px,
                if (view.findViewById<View>(R.id.overview_root) != null) 1 else 0
            )
        }
        assertEquals(
            "$label：host view 宽度未按 ${sizeDp}dp 测量（measured=${probe[0]}, expect=${probe[2]}）",
            probe[2],
            probe[0]
        )
        assertTrue("$label：host view 未挂载任何 RemoteViews 子视图（childCount=${probe[1]}）", probe[1] >= 1)
        assertEquals("$label：挂载后的视图树里找不到 overview_root", 1, probe[3])
    }

    private fun describeHostView(): String = onMain {
        val view = hostView ?: return@onMain "hostView=null"
        val parts = mutableListOf<String>()
        if (view.findViewById<View>(R.id.overview_root) != null) parts += "root=ok"
        view.findViewById<TextView>(R.id.ov_budget_pct)?.let { parts += "pct=${it.text}" }
        view.findViewById<ProgressBar>(R.id.ov_budget_progress)?.let { parts += "bar=${it.progress}/${it.max}" }
        view.findViewById<TextView>(R.id.ov_balance)?.let { parts += "balance=${it.text}" }
        "childCount=${view.childCount} ${parts.joinToString(",")}"
    }

    private fun waitForHostView(description: String, timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            instrumentation.waitForIdleSync()
            var matched = false
            instrumentation.runOnMainSync {
                matched = runCatching { condition() }.getOrDefault(false)
            }
            if (matched) return true
            if (SystemClock.uptimeMillis() >= deadline) {
                Log.w(TAG, "等待超时：$description")
                return false
            }
            Thread.sleep(120L)
        }
    }

    private fun waitForTestThread(description: String, timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            if (runCatching { condition() }.getOrDefault(false)) return true
            if (SystemClock.uptimeMillis() >= deadline) {
                Log.w(TAG, "等待超时：$description")
                return false
            }
            Thread.sleep(120L)
        }
    }

    private fun <T> onMain(block: () -> T): T {
        var result: T? = null
        var failure: Throwable? = null
        instrumentation.runOnMainSync {
            try {
                result = block()
            } catch (t: Throwable) {
                failure = t
            }
        }
        failure?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    // ── 数据口径（与 OverviewWidgetProvider.render 一致：当前自然月 + 默认币种支出） ──

    private fun sumBudgetMonthExpense(
        monthStart: Long,
        monthEnd: Long,
        year: Int,
        monthIndex: Int,
        currencyCode: String
    ): Double {
        val transactions = runBlocking {
            repos.transactions.getTransactionsByDateRange(monthStart, monthEnd).first()
        }
        val calendar = Calendar.getInstance()
        var total = 0.0
        for (transaction in transactions) {
            if (transaction.type != TransactionType.EXPENSE) continue
            val code = transaction.currency.trim().ifBlank { "CNY" }
            if (!code.equals(currencyCode, ignoreCase = true)) continue
            if (!transaction.amount.isFinite()) continue
            calendar.timeInMillis = transaction.date
            if (calendar.get(Calendar.YEAR) == year && calendar.get(Calendar.MONTH) == monthIndex) {
                total += transaction.amount
            }
        }
        return total
    }

    // ── 环境判定 ──

    private fun isEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.lowercase(Locale.US)
        return fingerprint.startsWith("generic") ||
            fingerprint.contains("emulator") ||
            fingerprint.contains("vbox") ||
            Build.MODEL.contains("sdk_gphone", ignoreCase = true) ||
            Build.MODEL.contains("emulator", ignoreCase = true) ||
            Build.PRODUCT.contains("sdk", ignoreCase = true) ||
            Build.HARDWARE.contains("ranchu", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish", ignoreCase = true)
    }

    @Suppress("DEPRECATION")
    private fun deviceSerial(): String = runCatching { Build.getSerial() }
        .getOrElse { Build.SERIAL }
}