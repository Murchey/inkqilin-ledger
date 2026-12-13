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
| S4 | s4-category / s4-currency / s4-cycle | 分类管理、币种管理、周期账单（列表 + 编辑页） | 通过（真机亮色；`verify/s4-*.png`） | 外部 GitHub Desktop 切分支触发自动 stash 回滚，已从 `stash@{1}` 恢复并分两次提交锁定（`e17c0eb`、`1c240ce`） |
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

## 大数据渲染基准（2026-12-11）

用户提供的本地私有备份已在独立 Pixel 6 / API 31 模拟器恢复，数据库及 WAL 合并后的表行数与恢复后核对一致。原始备份、数据库副本、UI 层级及日志均位于 Git 忽略的私有目录，测试时关闭模拟器 Wi-Fi 和移动数据。以下只记录聚合性能指标。

首轮环境为 Debug APK、SwiftShader 软件渲染。每个场景 12 次 400ms 滑动，先向上 8 次再向下 4 次，间隔 150ms。jank 为 gfxinfo 整段统计；P95/P99 为 framestats 环形缓冲最后 119–120 个有效帧的 IntendedVsync→FrameCompleted，二者统计窗口不同。冷启动 TotalTime 为 2269、2283、2365ms。

| 场景 | 渲染帧 | 卡顿帧占比 | P95 ms | P99 ms | PSS MiB |
|---|---:|---:|---:|---:|---:|
| 首页滚动 | 446 | 5.61% | 27.98 | 32.12 | 153.5 |
| 统计本年滚动 | 461 | 25.38% | 17.90 | 21.18 | 164.9 |
| 搜索本年结果滚动 | 307 | 2.61% | 21.25 | 22.49 | 170.5 |
| 资产列表滚动 | 464 | 9.05% | 22.89 | 23.76 | 100.5 |

测试期 crash buffer 无 FATAL EXCEPTION。统计页首轮模拟器卡顿占比偏高，随后 Redmi 真机安装版实际拥有 538 条搜索结果，年度搜索滚动 jank 为 2.30%，P95 10.14ms、P99 10.59ms。资产列表仅 4 项，不能代表大资产数据量。

针对年度统计排行计数与趋势缓存键的修复，使用同一 Redmi、同一 538 条账本、同一年度筛选、同一滑动脚本，A-B-B-A 四次对照。两次改动前 jank 5.65%、37.69%；两次改动后 37.35%、5.22%。A/B 顺序互换后均出现一次高、一次低卡顿，显示测试噪声大，**不能判断卡顿率改善或恶化**。改动移除了每个分类行各自遍历全量交易的 count（复杂度由 O(C×N) 降为 O(N+C)），并补上实际读取的 effectiveCurrencyCode 缓存键，保留此正确性/复杂度修复。滚动性能效果需更稳定的 Perfetto / Macrobenchmark 测量，不在此声称通过。原始帧日志保存在 ignored 私有目录 developDocs/PRIVATEFILES/perf-r27。

进一步核对四次样本：两次高 jank 的 Slow issue draw commands 为 212、213 次，低 jank 样本为 2、0 次；Slow UI thread 为 35–41 次。测试机查询时活动模式为 90Hz，但未记录四次采样各自的活动模式，无法用当前查询证明历史帧率一致。此相关性不足以确定 GPU、系统节奏或应用哪一层为根因。

新增两条 atrace（gfx/view/sched/freq/idle/input）实机年度统计滚动观察。其 gfxinfo jank 分别为 6.33%、7.14%；应用 Choreographer#doFrame P95 为 7.92、8.46ms，Record View#draw P95 为 2.53、2.78ms，eglSwapBuffers P95 为 1.70、1.67ms。跟踪未复现约37%的高 jank 状态，因此仍不能证明补丁性能收益，亦不能排除偶发长帧。atrace 切片与 gfxinfo 最后帧缓冲为不同窗口，不能直接互相替代。原始 trace 仅保存在 Git 忽略的私有目录，报告不包含账单内容。

## 待处理

- [x] Pixel 6 模拟器暗色冒烟检查覆盖分期、定投、数学原理、关键词管理入口、本地备份历史和未配置 COS 的云备份页面。分期默认结果为 ¥416.67，定投默认结果为 ¥16.39 万。
- [x] 修复备份列表被系统三键导航栏遮挡。页面预留系统安全区，列表使用剩余高度。修复后构建、覆盖安装及模拟器复验通过。
- [x] 全新 Pixel 6 测试数据盘完成亮色本地备份、COS/WebDAV 未配置状态、OCR 配置及上传空态复验，证据为 verify/r20-*.png。未调用远端 OCR 或云备份服务。51 项单测在 S7 首次集成时通过。
- [x] 用本机模拟服务（本机回环 + adb reverse，全程不访问外部网络、不使用真实凭据）验证真实请求链路：
  - AI 分析：保存配置后冷启动，每日分析向 /v1/chat/completions 发出 1601 字节请求，统计页显示模拟返回的「优秀 83」。日志 `developDocs/PRIVATEFILES/perf-r27/r48-mock5.log`。
  - OCR：合成图片识别请求 48217 字节（含 base64 图片），返回 2 条结果；编辑备注并确认导入后，首页出现这两条账单。
  - WebDAV：连接测试创建并校验目录，备份上传 `ledger_20261213_040405_*.zip`（12252 字节），列表刷新可见，恢复后首页账单仍在，删除返回 204 且服务端文件被移除。
  - 测试脚本仅存于 Git 忽略的私有目录，未提交任何真实服务地址或凭据。
- [x] 全新模拟器亮色五项底栏、相册空态、人情统计空态和月详情已复验，证据为 verify/r19-*.png。
- [x] 独立模拟器通过正常入口创建 ¥12 餐饮支出，首页及统计页显示一致。创建未加密本地备份并执行恢复，重启后仍显示该笔支出。证据为 verify/r21-populated-home.png、r21-populated-statistics.png、r21-local-backup-created.png、r21-local-backup-restored.png。
- [x] 离线隔离 Pixel 6 通过系统图片选择器导入三张合成照片，验证长按进入多选、追加选择、全选、取消全选后保留工具条、取消最后一项后退出。批量删除弹窗取消后仍保留三项选择，确认删除后恢复空态，应用内照片目录清空。新增 10 项多选状态单测。证据为 `verify/r37-album-selection.png`。
- [x] OCR 配置页顶栏已在当前安装版本复验为「OCR API 配置」，证据为 verify/r21-ocr-title-light.png。
- [x] 离线隔离 Pixel 6 复验 AI 配置页。API Key、Base URL、Model Name 字段及保存入口可见，测试未填写或保存凭据。截图为 `verify/r36-ai-config-offline.png`。
- [x] 同一模拟器以合成 CSV 验证单条识别、预览编辑、取消后首页保持空账本、确认导入后首页出现该笔记录。修复导入页顶栏回落显示应用名的问题，重装确认标题为「导入账单」。截图为 `verify/r36-import-preview-offline.png`。
- [x] 导入确认在启动协程前同步抢占门闩；写入期间消费系统返回与顶栏返回；失败时明确提示已写入部分保留并引导返回核对。隔离 Pixel 6 用独立标记的300条合成CSV六次连续点击确认，统计与数据库均为300条、300个独立备注。96项单测及Debug构建通过。
- [x] Excel 资产/流转导入改为读取仓库 Flow 首帧快照、await 插入并复用返回的行 ID，流转仅在资产名唯一时绑定；缺失/歧义分别计数并在完成提示中告知。资产/流转可独立预览与导入。隔离 Pixel 6 以合成工作簿（2 资产、3 流转、其中 1 条资产不存在）验证：资产以 REAL_ESTATE/FUND 写入，两条流转绑定到 id 1、2，缺失流转未写入、无 assetId=0 孤儿记录，资产现值同步为变动后金额，账单 1 条。证据为 `verify/r39-excel-asset-preview.png`。
- [x] 导入写入期间的返回保护已在隔离 Pixel 6 验证：12000 条合成账单写入到 1461/12000 时按顶栏返回，页面仍停留在「导入账单」并继续显示进度；另一次 3000 条写入中按系统返回同样未退出。两次导入分别恰好写入 12000、3000 条且备注唯一。导入中页面只显示进度卡，结果页的「取消」不可达；代码中该按钮仍按写入状态禁用作为兜底。证据为 `verify/r40-import-back-blocked.png`。
- [x] 导入失败提示已做故障注入验证：在隔离模拟器数据库临时加入 `BEFORE INSERT ON transactions WHEN NEW.note LIKE 'R42Fail%'` 的 ABORT 触发器，再导入 5 条合成账单。页面显示「导入已中断」、明示已写入数据保留不回滚、本次已写入 0 条账单、页面锁定且不提供重试，仅有「返回并核对」；系统返回可正常退出，数据库确认 0 条 R42Fail 记录。失败图标由品牌色改为 error 语义色，与标题一致。证据为 `verify/r42-import-failure-card.png`。
- [x] 导入执行已移入 ViewModel（`BillImportController` 持有门闩、进度、失败与完成态）。隔离模拟器清空数据后导入 12000 条合成账单，写入中旋转屏幕：旋转后仍显示「导入账单 1201 / 12000」并继续完成，自动返回设置页，数据库恰好 12000 条、12000 个唯一备注，无重复无丢失。完成态只消费一次导航，重新进入本页会复位为空闲。110 项单测与 Debug 构建通过。
- [x] 文件解析也已移入 ViewModel（`BillParseController`）。隔离模拟器选择 200000 行合成 CSV 后立即旋转屏幕：旋转后仍显示「正在解析账单...」，随后得到「识别结果 (200000)」与「确认并导入 (200000)」，无需重新选文件；预览的删除/编辑同样写回 ViewModel。解析结束后门闩即释放，同一页可重选文件；解析进行中的重复回调仍被拦截。115 项单测与 Debug 构建通过。
- [x] 进程回收测试：导入 12000 条合成账单至 1021/12000 时按 Home 后执行 `am kill`。数据库留下 1898 条已写入记录（部分写入，符合非事务语义）；重启后应用回到正常页面、无残留进度卡、无崩溃，首页显示已写入记录。
  - 已知限制：进程被系统杀死时 ViewModel 状态随之丢失，无法提示「已中断/已写入数量」；本次样本无 UUID，重新导入同一文件会重复入账。该限制已如实记录，不视为通过。

## 测试中发现并修复

- AI 的 key、Base URL、Model、数据范围原先用 `WhileSubscribed` 暴露，冷启动时无人订阅会回落默认值，导致每日分析把已配置误判为未配置而静默跳过。改为 `Eagerly` 后冷启动分析正常发出请求。
- OCR 批量识别结果页的「确认并导入」被系统三键导航栏遮挡，点击区域实测为 0。为结果页容器补 `navigationBarsPadding()` 后按钮完整可见并可点击。
- [x] `696bbfb` 修正本地统计评分的预算口径。完整本月、默认币种视图复用首页预算支出计算，其余视图省略预算指标。单元测试和 Debug 构建通过，评分卡交互待复验。
- [x] 首页近七日趋势只计算默认币种，显示币种代码及对应符号，空账本保留七日刻度；新增跨币种、空数据、跨年及 DST 回归测试。
- [x] 桌面预算复用首页的当前月默认币种算法，保存预算和更改币种资产后请求刷新。Android 12 隔离模拟器通过实际 AppWidgetHost 与正式刷新广播验证大尺寸 CNY 125%（进度封顶100）、修改预算后 CNY 50%（进度50）及小尺寸视图挂载，仪器测试 2 项通过。默认币种实际切换仍待验。
- [x] 仪器测试发现大尺寸 RemoteViews 中 Space 与普通 View 不允许膨胀，已改用空白 TextView 保持尺寸和分隔线，并关闭这些装饰元素的无障碍焦点。
- [x] 用户授权 ADB 后，Redmi 测试机已覆盖安装此版本并打开首页，预算入口、近七日 CNY 标注、日期及底栏标签显示正常。证据为 verify/widget-fix-phone-home.png。
- [x] 资产流转详情、汇总、列表行与统计资产/AI 卡片已换用纯色 LiquidCard 和字阶。主代理核对回调与数据逻辑，Debug 构建通过。
- [x] 人情新增表单已统一纯色卡面并移除重复页内标题。Pixel 6 隔离模拟器验证新增联系人、数字键盘开启时保存 ¥36.50、暗色主页及有数据的月度详情。证据为 `verify/r23-renqing-keyboard.png`、`verify/r23-renqing-month-dark.png`。集成单测和 Debug 构建通过。
- [x] Redmi 真机 ADB 复验资产详情可由卡片打开，流转统计与新增/取消弹窗可用。
- [x] 将资产页与周期账单新增胶囊的按钮角色合并进同一 clickable 语义节点；回收站恢复按钮扩展至 48dp。Redmi 真机无障碍层级检查后，「新增」以可点按钮节点完整显示，并成功打开两个表单，取消后未写入记录。
- [x] 周期账单页新增常驻回收站入口；入口与筛选 Tab 在隔离 Pixel 6 可达。资产页与周期账单新增按钮使用统一 Role.Button 点击语义，回收站恢复区热区为 48dp。
- [x] 回收周期账单以单个 Room 事务恢复原 id、币种与非冲突状态，生命周期日期按当前周期重建；冲突/失败保留回收记录，提醒在提交后独立重建。Room 仪器测试 8 项与纯逻辑 JVM 测试均通过。隔离模拟器正常入口新建→回收→恢复往返通过，记录仍可见且无 1970 日期；crash buffer 无 FATAL EXCEPTION。
- [x] Redmi 实机复验周期账单页背景统一为 #F5F5F7；FAB 位于底部手势区上方，按钮至手势条间隔约 23dp。回收站入口跳转、返回和新增表单入口均通过；无账单页面证据为 `verify/r33-cycle-redmi.png`。

相册、复利和个税已完成界面改造并查看了真机默认状态。周期账单新增按钮、月度趋势页和通用弹窗已更新。最新亮暗配色及预算验收见下方用户反馈记录。

## 剩余运行验收

- [x] 隔离 Pixel 6 设为 720×1600 / density 320（360dp 宽），通过正常入口新增合成联系人 R34Fixture，输入金额 42.80 与备注 R34_keyboard_note。备注键盘开启时字段可见，向表单顶部滚动可达保存按钮；保存后列表中联系人、金额与备注均可见。证据为 `verify/r34-renqing-note-keyboard.png`、`verify/r34-renqing-narrow-saved.png`。仅验证此屏宽与默认字号，其他窄屏及大字号尚未覆盖。
- [x] 离线隔离 Pixel 6 在 320dp 宽、font_scale=1.3 下，以合成资产 R35Asset（CNY 100）验证资产统计卡显示与点击进入资产管理。临时切智能版验证本地财务评分70分、展开详情及列表尾项可完整滚至底栏上方。证据为 `verify/r35-stats-320dp-font130.png`、`verify/r35-score-320dp-font130.png`、`verify/r35-stats-bottom-320dp-font130.png`。测试后恢复基础版、系统字号与分辨率。仅覆盖小额单资产和本地评分，长金额、多资产类型与远端 AI 评分分支待验。

## 暗色一致性复验（2026-12-12）

- [x] 隔离 Pixel 6 暗色导入预览：像素采样页面底为 #0B0B0F、卡片为 #15171C，主色仅这两层中性色加品牌色与语义色，无渐变/高光。证据为 `verify/r41-import-preview-dark.png`。
- [x] Redmi 真机切系统深色后复验首页、统计、周期账单：页面底同为 #0B0B0F、卡片同为 #15171C，语义色（支出橙、收支红绿）保留。真机截图含实际金额，仅存于本地忽略目录，未提交。复验后已将系统深色模式恢复为关闭。

## 暗色抽查（第二轮，2026-12-12）

隔离 Pixel 6 开系统深色后抽查四个此前未采样暗色的页面：多功能计算中心、复利计算器、设置、数据备份。像素采样页面底均为 #0B0B0F，复利页卡片为 #15171C；未见渐变、高光或彩色雾。复利页曲线使用语义绿，备份页主按钮为品牌实色，均属允许的功能性用色。证据为 `verify/r45-compound-dark.png`（仅默认参数，无个人数据）。

OCR 配置与相册空态的暗色未在本轮重新采样；两者此前已在亮色下验收。

## 真机最终冒烟（2026-12-12）

- [x] 将当前分支最新 Debug 包覆盖安装到 Redmi 真机，冷启动后依次切换首页、统计、设置三页，均正常渲染且无崩溃记录；系统保持浅色模式，未导入或修改任何账本数据。

## 外部 GUI 干扰（重要）

2026-12-09 18:58，**GitHub Desktop 切换分支时自动 stash 并 reset 了工作区**，把所有未提交改动和未跟踪截图清空（reflog：`checkout: moving from redesign/liquid-ink to main` + `reset`）。

应对：① 改动**尽快提交**，不要长时间挂在未提交状态；② 被清掉的未跟踪文件可从 `git stash list` 恢复；③ 在该仓库操作 GitHub Desktop 前先停手。

## 真机操作规范（踩过坑，必须遵守）

1. **禁止按缩略截图目测坐标点击**：预览图与真机像素坐标不一致，本会话曾因此把 App 模式从「基础版」误切到「智能版」。
2. 正确做法：`adb shell uiautomator dump` 导出层级 → 按 `text` 或 `class` 精确取 `bounds` → 点中心点 → 再 dump 复核结果。
3. 任何可能写入用户偏好的点击（模式切换、开关、主题）都必须**先确认目标节点**，改完立即核对并恢复原值。
4. 每次验收结束核对：系统夜间模式、App 内模式（基础版/智能版）、主题跟随设置是否与操作前一致。

## 2026-12-10 用户反馈修复与设备复核

- 三个子任务分别实现预算、常显底栏标签及设置留白、全局纯色材质，主代理集成后检查 diff、运行 :app:testDebugUnitTest 和 :app:assembleDebug，全部通过。
- 首页预算已有点击入口，支持输入校验、保存、清除、取消和当前月/默认币种统计。8 项预算单测通过。真机保存 123.45 并强杀重开，仍显示剩余 ¥123.45，随后清除，恢复原先未设置状态。未写测试账单。
- 真机三项与四项导航截图均能完整看到所有标签。设置最末「关于」可滚到 dock 上方，证据为 verify/feedback-settings-end-light.png。
- 背景、卡面、主操作、趋势柱和图标已改纯色及细边，暗色首页证据为 verify/feedback-home-dark.png。十二张 SVG 同步调整。
- 临时开启的相册功能已恢复关闭，通过对应行的 checkable 节点验证 checked 从 true 变为 false。系统恢复浅色。
- 预算沿用旧单一金额键，跨月金额延用、随默认币种展示，未提供历史月份预算。当前真机账本当月支出为零，超支/跨币种分支由单测覆盖。


## 环境注意事项

- 测试期间临时切换过系统深色模式，每次都恢复为用户原设置（`Night mode: no`）。
- 未向用户账本写入任何测试数据；不通过 `install` 之外的方式改动 App 数据。
- 截图不提交到仓库（体积大且可能含个人信息）。
