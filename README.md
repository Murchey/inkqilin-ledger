<p align="center">
  <img src="README_FILES/logo.png" width="128" alt="墨麒麟记账应用图标">
</p>

<h1 align="center">墨麒麟记账 · InkQilin Ledger</h1>

<p align="center">
  <strong>把账记清楚，把数据留在自己手里。</strong><br>
  一款本地优先的 Android 开源记账与资产管理应用
</p>

<p align="center">
  <a href="#下载安装">下载安装</a> ·
  <a href="#界面预览">界面预览</a> ·
  <a href="#功能特性">功能特性</a> ·
  <a href="#快速开始">快速开始</a> ·
  <a href="#参与贡献">参与贡献</a> ·
  <a href="README_EN.md">English</a>
</p>

<p align="center">
  <a href="https://github.com/Murchey/inkqilin-ledger/releases"><img src="https://img.shields.io/github/v/release/Murchey/inkqilin-ledger?style=flat-square&label=release" alt="GitHub Release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="License: GPL-3.0"></a>
  <a href="#环境要求"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+"></a>
  <a href="#技术栈"><img src="https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 1.9.22"></a>
</p>

墨麒麟记账（InkQilin Ledger）是一款开源的 Android 个人记账应用，使用 Kotlin、Jetpack Compose 与 Material 3 构建。它把日常收支、银行卡与资产、预算、周期账单、统计、人情账本和记账相册放在同一本账里，并可按需启用通知自动记账、AI 收支分析与 OCR 批量识别。

项目坚持**本地优先**：没有账号体系、广告 SDK 或统计埋点，账本数据默认只保存在本机。基础版模式下，AI 不会参与账本流程；AI、OCR、云备份等联网能力只在你自行配置并主动触发时才会使用你指定的服务。

> 英文文档见 [README_EN.md](README_EN.md)；旧版 [README_CN.md](README_CN.md) 仅保留为跳转入口。

## 下载安装

- [GitHub Releases](https://github.com/Murchey/inkqilin-ledger/releases)
- [Gitee Releases](https://gitee.com/Murchey/inkqinlin-ledger/releases)（镜像，可能滞后；最新版本以 GitHub 为准）

GitHub Release 资产包含 `InkQilin-ledgerV<版本>.apk` 与 `SHA256SUMS`；最低支持 **Android 8.0（API 26）**。

> **签名与覆盖安装**：发布工作流默认构建非 debuggable 的 **release** 包（也支持 debug 构建），均使用仓库内**公开的 debug 签名**。任何人都能生成同签名安装包，请从官方 Release 下载并核对 `SHA256SUMS`。若设备上已有其它签名的安装包，覆盖前请先备份；签名不一致时 Android 会要求卸载，而卸载会清除应用数据。详见[发布说明](.github/RELEASING.md)。

## 界面预览

> 以下截图来自 Android 测试机（v1.8.0），示例数据仅用于展示。

| 首页 | 记一笔 | 统计 |
| :---: | :---: | :---: |
| <img src="README_FILES/screenshots/01-home.png" width="250" alt="首页：银行卡卡片、月度收支、本月预算与近 7 日趋势"> | <img src="README_FILES/screenshots/02-add-transaction.png" width="250" alt="记一笔：金额键盘输入算式 (20+5)*2 并显示结果 50"> | <img src="README_FILES/screenshots/03-statistics.png" width="250" alt="统计：本月支出、环比、日均与趋势图"> |
| 首页 · 银行卡堆叠、月度收支、预算与 7 日趋势 | 记一笔 · 四则运算金额键盘与实时预览 | 统计 · 周期/账户筛选、环比与趋势 |

| 资产管理 | 人情账本 | 多功能计算 |
| :---: | :---: | :---: |
| <img src="README_FILES/screenshots/04-assets.png" width="250" alt="资产管理：银行卡余额、非余额资产与资产分布"> | <img src="README_FILES/screenshots/05-renqing.png" width="250" alt="人情账本：全年净额、收到与送出、往来记录"> | <img src="README_FILES/screenshots/06-calculators.png" width="250" alt="多功能计算：复利、个税、储蓄目标、分期付款、定投计算器"> |
| 资产管理 · 银行卡余额、非余额资产与分布 | 人情账本 · 全年净额、往来记录与联系人 | 多功能计算 · 复利、个税、储蓄、分期与定投 |

## 功能特性

### 记账、预算与首页

- **记一笔与账户联动**：支持支出、收入、还款/转账；还款/转账可选择转出与转入账户，支付账户与银行卡/钱包余额联动，通知自动记账也可指定入账账户。
- **金额键盘**：支持 `+`、`−`、`×`、`÷` 和括号（如 `(20+5)×2`），输入时实时显示结果。
- **首页与预算**：月度收入、支出与结余，支持年月切换；银行卡卡片上下翻阅、本月预算进度与超支提示、近 7 日趋势。
- **账单与配置**：按关键词搜索，左滑编辑/删除并保留浏览位置；支持自定义记账月起始日与可选多币种（不做自动汇率换算）。

### 银行卡、资产与周期账单

- **银行卡**：支持储蓄卡/信用卡，记录银行、账户名称、币种、可选尾号与当前余额，并显示银行品牌图标。
- **余额联动与资产**：银行卡与钱包余额随关联账单变化，资产页按币种汇总；非余额资产支持房屋、载具、股票、基金、保险、存款、数字货币、其他 8 类，并保留价值变动记录。
- **周期账单**：支持每日/每周/每月/每年周期，提供到期提醒、一键生成、暂停/继续；删除后进入回收站，可恢复或彻底删除。

### 统计与智能

- **多周期统计**：按本周、本月、本年或自定义区间；支持按账户筛选（含未关联）、趋势/占比、分类排行与下钻、环比上期和日均支出。
- **AI 收支分析**（智能版）：按所选周期生成财务评分与消费提示；运行前二次确认，且只发送按币种汇总的金额、笔数和分类合计，不发送原始账单、备注、账户名或联系人。
- **AI 与 OCR**：收支分析和 OCR 可分别配置 API 地址、模型和 Key，支持 OpenAI Chat Completions、OpenAI Responses、Anthropic Messages；OCR 可从图片或记账相册批量识别，结果可逐条编辑后导入。

### 自动记账与分类

- **通知自动记账**：授权通知使用权后，解析支付宝、微信支付、云闪付等支付通知并写入本地账本，支持去重；可为不同来源指定入账账户。
- **过滤与分类**：忽略广告、营销、优惠券等非交易通知与 0 元通知；内置 50+ 中文关键词分类规则，支持自定义，备注也参与分类。
- **兼容环境**：在鸿蒙卓易通等兼容环境中可关闭自动记账；通知监听权限可随时在系统设置中撤销。

### 人情账本与记账相册

- **人情账本（可选标签页）**：记录婚礼、丧礼、生日、乔迁、升学、满月等往来；管理联系人、关系和搜索；使用带图标和颜色的标签；查看全年净额、月度趋势与排行，并支持导出 Excel。
- **记账相册（可选标签页）**：通过系统相机拍照或从相册选图，支持左右滑动、多选与批量删除，也可直接作为 OCR 识别来源。

### 数据、导入导出与备份

- **导入导出**：主账本可按时间范围导出 Excel/CSV，人情账单与联系人可导出 Excel；支持下载模板并导入本应用格式、微信账单和支付宝账单（账单导入会跳过已全额退款或交易关闭的记录）。
- **本地与云端备份**：本地 zip 支持导出、恢复与删除；云端支持腾讯云 COS 与 WebDAV（使用你自行提供的密钥与配置），自动备份可按周/月执行。备份包为完整应用快照：一致化的账本数据库、全部记账相册图片、首页背景图、应用设置，以及清单中的条目大小与 SHA-256 校验值；恢复按完整快照替换相册与背景图，并兼容无清单的旧版备份（旧包按合并方式恢复，不误删本机照片与背景）。
- **加密与安全**：可选 AES-256-GCM 加密（PBKDF2-HmacSHA256 派生密钥）；未加密备份不包含云存储凭据、AI/OCR 密钥与自动备份口令，加密备份才附带可在新设备重新加密保存的凭据；恢复前保留同构的完整加密安全副本，写在途中失败自动回滚；本地备份删除前覆写，云端删除后校验对象不存在；账单硬删除并启用 SQLite `secure_delete`。
- **储存空间**：查看并清理记账相册、备份和缓存占用。

### 个性化、工具与桌面

- **基础版 / 智能版**：基础版不显示智能分析入口；智能版开放 AI 分析入口；人情账本、记账相册、OCR、多币种与自动记账可按需开关。
- **外观**：浅色、深色或跟随系统；可自定义主题色、收入/支出颜色、首页背景与透明度、主币种卡片颜色。
- **小组件与计算器**：记账概览、快捷记账与多功能计算器三个小组件，切换深浅色后同步刷新；内置复利、个税、储蓄目标、分期真实年化（APR）与定投计算器。
- **更新检测**：启动时自动检查（可关闭）或手动检查；可配置 Gitee 检测仓库、GitHub 下载仓库和代理源。

## 技术栈

Kotlin 1.9.22 · Jetpack Compose / Material 3 · Room 2.6.1 · DataStore · Navigation Compose · WorkManager · Apache POI 5.2.3 · OkHttp 4.12.0 · KoalaPlot · Android Gradle Plugin 8.2.2 / Gradle 8.5

## 环境要求

- Android Studio Hedgehog（2023.1.1）或更高版本
- JDK 17；Android SDK compileSdk 34、build-tools 34.0.0
- 最低设备 Android 8.0（API 26）
- 可选的 ADB，用于安装调试包和抓取日志

## 快速开始

~~~bash
git clone https://github.com/Murchey/inkqilin-ledger.git
cd inkqilin-ledger

# 运行单元测试
./gradlew testDebugUnitTest

# 构建 debug / release APK（release 使用公开 debug 签名）
./gradlew assembleDebug assembleRelease

# 安装到已连接的设备
./gradlew installDebug
~~~

Windows 下请将 `./gradlew` 换为 `.\gradlew.bat`，也可以直接用 Android Studio 打开项目后点击 **Run**。本地打包脚本：

- `build_debug_apk.bat`：在 `dist/` 下生成 debug APK；
- `build_release_apk.bat [versionName] [versionCode]`：在 `dist/release/` 下生成 release APK。版本默认读取 `app/build.gradle.kts`，仅在本地测试需要临时覆盖时才传参，升级安装要求 `versionCode` 高于已安装版本。

产物位置：`app/build/outputs/apk/debug/app-debug.apk`、`app/build/outputs/apk/release/app-release.apk`。

> `settings.gradle.kts` 已配置阿里云 Maven 镜像，国内网络可直接构建；GitHub Actions 环境优先使用官方仓库。
>
> GitHub Actions 仅用于手动构建和发布（见[发布说明](.github/RELEASING.md)，支持 release / debug 两种构建类型），不会在 PR 或普通推送时自动触发；提交 PR 前请先在本地运行测试。

## 参与贡献

欢迎提交 Bug 反馈、功能建议、文档修正和代码 PR。代码类贡献请遵循 **先 Issue，再签名提交 PR**；完整的贡献流程、签名配置与代码约定见 [CONTRIBUTING.md](CONTRIBUTING.md)（英文：[CONTRIBUTING_EN.md](CONTRIBUTING_EN.md)）。Gitee 仅作代码镜像，Issue 请使用 GitHub。

1. 先搜索或新建 Issue；较大的功能、数据结构或行为变更请先确认方向。反馈时提供应用版本、设备/系统版本与复现步骤，并隐去真实姓名、卡号、金额等敏感信息。
2. Fork 后从 `upstream/main` 创建改动分支（如 `fix/issue-123`），一个 PR 聚焦一件事。
3. 每个提交同时要求 DCO 签署与 GPG/SSH 密码学签名，使用 `git commit -s -S`；amend 或 rebase 后请重新签名。
4. 推送分支后向 `main` 提交 PR，并用 `Closes #<Issue 编号>` 关联 Issue。合并前请通过 `./gradlew testDebugUnitTest` 与 `./gradlew assembleDebug`；涉及界面或交互的改动附截图/录屏；不要提交 API Key、签名私钥、真实账单或联系人。

~~~bash
git commit -s -S -m "fix: 修复编辑账单后返回月份错误"
~~~

## 隐私与数据安全

- **本地优先**：没有账号、广告 SDK 或统计埋点；账本、人情、资产、分类、设置和相册默认保存在应用私有目录，基础版模式下账本数据不离开本机。
- **可选网络**：版本更新检测可以关闭；AI 分析、OCR 与 COS/WebDAV 备份仅在你主动配置并触发时使用你指定的服务，开发者服务器不保存你的账本和密钥。
- **权限与数据边界**：相机/存储用于拍照、选图和导入导出；通知监听用于自动记账，可随时撤销；AI 分析只发送按币种汇总的数据（不发送原始账单和备注），OCR 发送你选择的图片，备份可选 AES-256-GCM 加密且恢复前保留安全副本。
- **删除与反馈**：账单硬删除并启用 SQLite `secure_delete`；本地备份删除前覆写内容，云端备份删除后校验对象不存在。完整政策以应用内 **设置 → 关于 → 隐私政策** 为准，源码见 [PrivacyPolicy.kt](app/src/main/java/com/inkqilin/ledger/ui/screens/PrivacyPolicy.kt)。安全问题请通过 GitHub 私密漏洞报告反馈，不要在公开 Issue 中附上敏感数据或可用利用细节。

## 近期更新

- **V1.8.1**：账单导入会跳过支付宝 `交易状态` 为「交易关闭」、微信 `当前状态` 为「已全额退款」的记录，不再导入已全额退款的支出。
- **V1.8.0**：Liquid Ink 2.0 界面焕新、银行卡 2.0、AI × OCR、备份升级、性能优化等。完整记录见 [Releases](https://github.com/Murchey/inkqilin-ledger/releases)。

## 支持项目

如果这个项目对你有帮助，欢迎点个 Star 支持一下。

[![GitHub Stars](https://img.shields.io/github/stars/Murchey/inkqilin-ledger?style=social)](https://github.com/Murchey/inkqilin-ledger/stargazers)

### 赞赏

**赞赏完全自愿，是对作者持续开发的鼓励，不构成购买服务，也不代表对功能或交付的任何承诺。**

<img src="README_FILES/BUY_ME_A_COFFEE.jpg" width="216" alt="微信赞赏码">

## 许可证

本项目采用 [GNU General Public License v3.0](LICENSE) 许可证。
