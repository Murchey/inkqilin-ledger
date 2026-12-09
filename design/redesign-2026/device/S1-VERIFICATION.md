# S1 首页改造 · 验收记录

> 记录子智能体交付、我的验收结论、以及我改了什么。数值口径见 `../IMPLEMENTATION-SPEC.md`。

## 已完成并验收

| 批次 | 子智能体 | 交付范围 | 验收结论 | 我做的修改 |
|------|----------|----------|----------|------------|
| S0 | theme-s0 | `LiquidColor.kt`、`LiquidBackdrop.kt`、`LiquidCard.kt` | 通过 | ①亮色高光改 0→0.42→1 淡出，去掉 52% 处硬边；②Warm 由整卡纵向渐变改为左上角径向环境光；③新增 `cardHeroAccent`（Hero 左上角品牌光，仅亮色）；④修 `drawWithCache` 里 `size` 被参数遮蔽的编译错误（改用 `this.size`） |
| S0+ | theme-s0 | debug 源集样板页 `LiquidSandboxActivity` | 通过（真机亮暗两态） | 无 |
| S1a | home-overview | `HomeOverviewCards.kt` 两张总览卡 | 通过 | ①骨架屏改用 `LiquidCard(Hero/Lg)`，与真实卡同材质同圆角；②删除失效 import `FontWeight` / `sp` |
| S1b | home-trend | `HomeScreen.kt` 的 `item(key="trend")` | 通过 | 今日柱渐变由纵向改对角（对齐效果图 `brandGrad`） |
| S1b | dock-fab | `MainScreen.kt` 三函数 | 通过（真机亮暗两态） | 无 |
| S3 | s3-txlist / s3-search / s3-recycle | 账单行与异常提醒、搜索页、回收站 | 通过（真机亮色；`verify/s3-search.png`） | ①`LiquidCard` 新增可选 `interactionSource`，修复账单行 `pressScale` 按压动画失效；②`SearchScreen` 因 Kotlin 编译器 ICE 把 `when` 提取为局部变量（等价重构，已复核逻辑） |
| S2c | s2-settings / s2-assets / s2-renqing | 设置页 4 文件；资产页 2 文件；人情主页 1 文件 | 通过（真机暗色；亮色因 App 内设为深色模式未能验证） | ①修 `SettingsDrawer` 多子元素叠放 bug（`AnimatedVisibility` 内容槽类 Box 布局，模式卡与单选卡重叠）→ 内层包 `Column`；②人情页按我的指示跳过「新增月度柱状卡」，避免把视觉改造扩成新增功能 |
| S2a | s2-stats | `StatisticsScreen.kt`、`StatisticsBodyItems.kt` 分段控件与卡片容器 | 通过（真机亮暗两态） | ①`LiquidCard` 新增可选 `contentPadding`，给四处分段控件传 4.dp，把外框高度从 68–72dp 压到约 44dp（贴近效果图 38dp）；②趋势/占比切换、币种下拉两处仍是旧实心蓝块，我另改为玻璃外框 + 品牌胶囊 |
| S2b | fab-sheet | `MainScreen.kt` FAB 快捷菜单弹窗 | 通过（真机暗色） | 无 |
| S1e | topbar | `MainScreen.kt` 顶栏 + 全局底色；`AddTransactionScreen.kt` 删重复底色与大字标题 | 通过（首页/统计/设置/记一笔 逐页真机检查） | 首页 `HomeScreen.kt` 的 `fillMaxSize().background(colorScheme.background)` 会盖住全局底色造成接缝，改为无自定义背景图时不铺底 |
| S1d | add-tx + keypad | `AddTransactionScreen.kt`、`AmountKeypad.kt` 视觉改造 | 通过（业务调用次数与 HEAD 逐项一致；真机亮暗 + 滚动） | 分段控件收支色改回用户自定义 `incomeColor/expenseColor`（子智能体误用固定 palette 色）；币种选中色沿用 `asset.cardColor`，属原行为保留 |
| S1c | home-bento | 预算迁出主卡 → `BudgetHalfCard`；`trend` 块改为预算 + 近 7 日两张半宽卡 | 通过（真机亮暗两态，两卡等高） | 删除无调用点的 `BudgetBar`（误删两个圆环常量导致一次编译失败，已恢复）；接受新增的 `modifier` 参数 |

## 关键结论（后续沿用）

0. **分段控件一律用 `LiquidCard(..., contentPadding = 4.dp)`**：Sm 档默认 16dp 内边距会让分段条胖到 68–72dp，必须显式传 4.dp 才能得到约 44dp 的胶囊高度。

1. **分类选择按钮必须是方形整块**（用户明确要求）：占满三等分宽度、上下 12dp 内边距、`LiquidRadius.Sm`(20dp) 圆角。**不要用圆形**——圆形会显著缩小点击区域、增加误触。配色仍走 token：选中 = 品牌色 16% 底 + 1.5dp 品牌描边，未选中 = onSurface 6% 底。

1.5 **`LiquidCard` 的点击与按压**：组件内部默认自建 `MutableInteractionSource`，需要外部按压动画（`pressScale`）时必须显式传 `interactionSource` 参数，否则动画收不到事件。

2. **暗色卡片**：平坦烟灰面，scrim 72% + 白 7%，均匀 1px 白 7% 描边；**无**顶部高光、**无**方向光、**无**模糊、**无**颗粒。
2. **亮色卡片**：奶白 84%（Hero 90.5%），顶部 52% 高度内白色高光 0→0.42→1 淡出，方向描边。
3. **主卡不铺彩色**：用户自定义卡片色只落在币种名旁的小圆点，不再整卡着色。
4. **趋势柱空态**：无数据时每根柱为最小 2dp，显示为短横线，属预期行为（原有逻辑），不是缺陷。
5. **FAB 使用固定品牌渐变**，`customPrimaryColorHex` 不再影响 FAB（该参数保留以维持签名，编译会有 unused 告警）。若需恢复用户自定义色，在 `fabBrush` 里按 hex 覆盖 brand 即可。
6. **规格书 §0.1 已改为按阶段限定改动范围**（S0 不碰 screens；S1 起按任务书指定到函数/代码块）。

## 逐批证据（真机截图，Redmi Note 11 5G / 1080×2400）

| 文件 | 内容 |
|------|------|
| `verify/sandbox-dark.png` / `sandbox-light.png` | S0 组件样板页亮暗两态 |
| `verify/home-before-dark.png` / `home-before-light.png` | 首页改造前基线 |
| `verify/home-after-dark.png` / `home-after-light.png` | 总览卡改造后 |
| `verify/home-s1b-dark.png` / `home-s1b-light.png` | 趋势卡 + dock + FAB 改造后 |

## 已发现的原生 bug（本次顺手修掉）
- 顶栏标题路由：`currentRoute == "add_transaction"` 精确匹配永远失败（真实路由带 query 参数），改为 `startsWith`。

## 待处理

- [x] 首页 Bento 布局（`verify/home-bento-dark.png` / `home-bento-light.png`）
- [x] 记一笔页 + 金额键盘（`verify/addtx-dark.png` / `addtx-light.png` / `addtx-dark-scrolled.png` / `addtx-dark-fixed.png`）
- [x] 全局底色（`LiquidBackdrop` 提到 `MainScreen` 铺满整屏）+ 顶栏换肤 + 修标题路由 bug（`verify/tb-addtx-dark.png`、`tb-home-fixed-dark.png`）
- [ ] FAB 快捷菜单底部弹窗（资产管理/周期账单/多功能计算/手动记一笔）仍为旧样式，待改
- [ ] S1b/S1c 尚未提交：等待用户确认 11:14 的远端推送来源
- [ ] 异常提醒条（`AnomalyAlertCard`）与账单行（`TransactionListItems`）换肤
- [x] 记一笔页改造
- [x] 统计页筛选条 / 卡片容器 / FAB 快捷菜单
- [ ] 统计页剩余：卡片内小节标题字阶（趋势图 / 分类占比 / 分类排行仍用 titleMedium）、图表区间胶囊
- [ ] 首页异常提醒条（`HomeAnomalyAlerts`）与账单行（`TransactionListItems`）换肤
- [x] 资产 / 人情 / 设置 页逐页改造（`verify/pg-assets-dark.png`、`pg-settings-fixed.png`）
- [ ] 亮色模式全页复验：App 内「深浅色模式」当前为深色，需临时切换后截图再切回
- [ ] 人情主页暂无「按月净额」卡；月度趋势在 `RenQingStatsScreen.kt`，待单独改造
- [ ] 资产页右下角「+」仍是旧的蓝色圆形 FAB，与全站渐变药丸不一致
- [ ] 设置页 `AutoRecordSettings.kt`、`WidgetSettingsPanel.kt`、`ColorPickerButton.kt` 内部样式未纳入范围
- [ ] 统计 / 资产 / 人情 / 设置 逐页改造
- [ ] 底部 dock 在 5 个 Tab（相册/人情开启）下的排布需真机确认

## 真机操作规范（踩过坑，必须遵守）

1. **禁止按缩略截图目测坐标点击**：预览图与真机像素坐标不一致，本会话曾因此把 App 模式从「基础版」误切到「智能版」。
2. 正确做法：`adb shell uiautomator dump` 导出层级 → 按 `text` 或 `class` 精确取 `bounds` → 点中心点 → 再 dump 复核结果。
3. 任何可能写入用户偏好的点击（模式切换、开关、主题）都必须**先确认目标节点**，改完立即核对并恢复原值。
4. 每次验收结束核对：系统夜间模式、App 内模式（基础版/智能版）、主题跟随设置是否与操作前一致。

## 环境注意事项

- 测试期间临时切换过系统深色模式，每次都恢复为用户原设置（`Night mode: no`）。
- 未向用户账本写入任何测试数据；不通过 `install` 之外的方式改动 App 数据。
- 截图不提交到仓库（体积大且可能含个人信息）。
