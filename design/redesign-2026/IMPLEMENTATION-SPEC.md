# Liquid Ink 2.0 · 实现规格（给开发智能体）

> 本文件是**唯一的数值来源**。所有实现必须逐项对照，禁止自行发明 dp / sp / 透明度。
> 效果图在 `svg/`，观感基准是 `svg/07-settings.svg`（亮）与 `svg/12-settings-dark.svg`（暗）。

## 2026-12-10 用户修订

本节覆盖下方旧稿中的渐变、色雾、高光与标签显示要求。

- 页面使用中性纯色底。亮色 #F5F5F7，暗色 #0B0B0F。
- 卡片使用纯色底与均匀 1dp 描边。标准暗卡 #15171C，强调暗卡 #1A1D23，亮色卡 #FFFFFF。Warm 卡用 #FAF7F3 / #201B17。
- 主操作、图标底和今日趋势柱用品牌实色。功能性的选色谱、照片文字遮罩与中性加载反馈继续适用。
- 底栏所有 tab 始终显示图标和文字。三项导航与主操作同行，四、五项时主操作置于导航上方。
- 页面列表底部预留实测 overlay 高度与 16dp 间隔，导航栏安全区计算一次。
- 首页预算支持设置、编辑、清除与取消。统计当前自然月、默认资产币种支出，显示月份与币种。金额沿用旧 monthly_budget 持久化键，跨月自动延用，同一金额在默认币种变更后按新默认币种解释。

## 0. 工程约束（违反即验收失败）

1. **按阶段限定改动范围**（§0.1 原为 S0 阶段规则，S1 起按下表执行）：

   | 阶段 | 允许改动 | 禁止 |
   |------|----------|------|
   | S0 基座 | 新增 `ui/theme/`、`ui/component/` 文件 | 任何 `ui/screens/` 文件 |
   | S1 首页 | 指定页面文件（`HomeScreen.kt`、`HomeOverviewCards.kt`、`MainScreen.kt` 等），且每个任务必须写明**具体函数或代码块** | 未在任务中列明的文件与代码块 |
   | S2+ | 同上，一页一批 | 跨页批量改动 |

   无论哪个阶段：不得改动数据库、备份、网络、通知、桌面小组件逻辑；不得重排既有文件的无关代码。
2. 不得改动数据库、备份、网络、通知、桌面小组件相关代码。
3. 不得重新格式化既有文件（禁止全文件缩进/换行重排）。
4. 保持 `minSdk 26` 可编译；不引入任何第三方依赖。
5. 交付前必须本地跑通：`gradlew.bat :app:assembleDebug`。
6. 现有 `Typography`、`Corners`、`Space`、`floatingNav*` 保持原样不动（本轮不切换全局字阶）。

## 1. 颜色 token

新增文件 `ui/theme/LiquidColor.kt`，对象 `LiquidColors`，**亮暗两套值都要有**：

| 名称 | 亮色 | 暗色 |
|------|------|------|
| bgTop | `#F7F8FD` | `#0A0C14` |
| bgBottom | `#E6EAF2` | `#040509` |
| blobBrand | `#6E7BFF` @ 20% | `#6E7BFF` @ 32% |
| blobTeal | `#3ED6C4` @ 10% | `#3ED6C4` @ 15% |
| blobViolet | `#8B5CF6` @ 11% | `#8B5CF6` @ 20% |
| blobWarm | `#FF9A62` @ 7% | `#FF9A62` @ 10% |
| cardGlass | `#FFFFFF` @ 84% | 见 §2 暗色配方 |
| cardStrength | `#FFFFFF` @ 92% | 见 §2 |
| cardHero | `#FFFFFF` @ 90.5% | 见 §2 |
| cardWarmTop | `#FF9A62` @ 16% | `#FF9A62` @ 22% |
| cardWarmBottom | `#F25C7A` @ 5% | `#F25C7A` @ 8% |
| scrimDark | — | `#090B10` @ 72%（hero/strong @ 70%） |
| cardWhiteLift | — | `#FFFFFF` @ 7%（hero/strong @ 8.5%） |
| cardBorderDark | — | `#FFFFFF` @ 7% |
| brand | `#4C5BF5` | `#6E7BFF` |
| brandAlt | `#17BFA8` | `#3ED6C4` |
| income | `#12A55F` | `#2FD07F` |
| expense | `#E5484D` | `#FF6B6B` |
| warn | `#E08A00` | `#FFB020` |

## 2. 卡片材质（核心）

**亮色 = 奶白毛玻璃**：底色 `#FFFFFF` @ 84%，顶部 52% 高度叠一层白色纵向渐变（0 处 92% → 42% 处 22% → 100% 处 0，**不得有硬边**），描边为 `#FFFFFF` → `#12141A` @ 4% 的纵向渐变（用 `Brush.verticalGradient` 近似）。
**暗色 = 平坦烟灰卡**：`#090B10` @ 72% 打底 + `#FFFFFF` @ 7% 提亮；**无**顶部高光、**无**模糊、**无**颗粒、描边为**均匀** `#FFFFFF` @ 7%（不是方向渐变）。

> 这是硬性要求：暗色下出现任何"顶部泛光/方向高光/毛玻璃模糊"都算做错。

**角落环境光（v1.1 修订）**：Warm 与 Hero 不铺整卡色，只在卡片左上角叠一团径向光，归一化圆心 (0.04, -0.12)，按卡片宽高拉伸。
- Warm（亮暗都有）：半径 0.66，色标 0→`cardWarmTop`、0.55→`cardWarmBottom`、1→透明。
- Hero（**仅亮色**）：半径 0.62，`#6E7BFF` @ 9% → 0.6 处 ×0.22 → 透明；暗色不加。

## 3. 圆角 / 间距 / 字阶

| token | 值 | 用途 |
|-------|-----|------|
| radiusXs | 14.dp | 输入框 |
| radiusSm | 20.dp | 小卡、Chip |
| radiusMd | 24.dp | 标准卡片 |
| radiusLg | 28.dp | 主卡 / 键盘 sheet 顶角 |
| radiusXl | 32.dp | 底部 dock |
| pagePadding | 16.dp | 页面水平边距 |
| cardPadding | 20.dp | 卡片内边距（紧凑卡 16.dp） |
| cardGap | 12.dp | 卡片之间 |
| sectionGap | 24.dp | 分区之间 |

字阶（新增对象 `LiquidType`，**不覆盖**现有 `Typography`）：

| token | 字号/行高/字重 |
|-------|----------------|
| displayL | 36/44 Bold，letterSpacing -0.02em |
| displayM | 30/38 Bold，-0.02em |
| screenTitle | 26/32 Bold，-0.02em |
| barTitle | 15/20 SemiBold |
| cardTitle | 13.5/18 SemiBold |
| listTitle | 14/20 Medium |
| body | 13/18 Normal |
| caption | 12/16 Normal |
| chip | 11.5/15 Medium |
| micro | 10/13 Medium，+0.06em |

金额一律使用等宽数字：`fontFeatureSettings = "tnum"`（`TextStyle(fontFeatureSettings = "tnum")`）。

## 4. 组件 API（本轮只做这三个）

新增目录 `ui/component/`：

```kotlin
enum class LiquidMaterial { Glass, Strong, Hero, Warm }
enum class LiquidSize { Sm, Md, Lg }

@Composable
fun LiquidBackdrop(modifier: Modifier = Modifier)   // 页面底：线性渐变 + 四团径向色雾

@Composable
fun LiquidCard(
    modifier: Modifier = Modifier,
    material: LiquidMaterial = LiquidMaterial.Glass,
    size: LiquidSize = LiquidSize.Md,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
)
```

- `LiquidBackdrop`：`Canvas` 绘制，底色 `Brush.verticalGradient(bgTop → bgBottom)`，再叠四个 `Brush.radialGradient`（品牌/青玉/紫/暖橙，透明度按 §1），最后一个色标为 `Color.Transparent`。**禁止**使用 `Modifier.blur`。
- `LiquidCard`：按 §2 分支亮/暗；圆角按 size（Sm 20 / Md 24 / Lg 28）；内边距按 size（Sm 16 / Md 20 / Lg 24）；`onClick != null` 时加 `clickable` 并保留 `indication` 默认波纹；所有 `Brush` 必须 `remember` 缓存（禁止在重组时新建）。
- 两者的颜色都从 `LiquidColors` + `isSystemInDarkTheme()`（或传入 `isDark: Boolean` 参数）取，**禁止**写死颜色到组件内部。

## 5. 自检清单

- [ ] `gradlew.bat :app:assembleDebug` 通过
- [ ] 未修改 `ui/screens/` 下任何文件（`git status` 可证）
- [ ] 未改动 `Typography` / `Corners` / `Space` / `floatingNav*`
- [ ] 暗色卡片无高光、无模糊、描边均匀
- [ ] 所有 Brush 已 `remember`
- [ ] 新增文件均在 `ui/theme/` 与 `ui/component/` 下
