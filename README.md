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

墨麒麟记账（InkQilin Ledger）是一款开源的 Android 个人记账应用，使用 Kotlin、Jetpack Compose 与 Material 3 构建。它把日常收支、银行卡与资产、预算、周期账单、统计、人情账本和记账相册放在同一个账本里，并可按需启用通知自动记账、AI 收支分析与 OCR 批量识别。

项目坚持**本地优先**：没有账号体系、广告 SDK 或统计埋点，账本数据默认只保存在本机。基础版模式下，AI 不会参与账本流程；AI、OCR、云备份等涉及网络的数据能力，只在你自行配置并主动触发时才会使用你指定的服务。

> 当前文档以中文为主；英文文档见 [README_EN.md](README_EN.md)。旧版 [README_CN.md](README_CN.md) 仅保留为跳转入口。

## 下载安装

- [GitHub Releases](https://github.com/Murchey/inkqilin-ledger/releases)
- [Gitee Releases](https://gitee.com/Murchey/inkqinlin-ledger/releases)（镜像，可能滞后；最新版本以 GitHub 为准）

GitHub Release 资产包含 `InkQilin-ledgerV<版本>.apk` 与 `SHA256SUMS`；最低支持 **Android 8.0（API 26）**。

> **签名说明**：发布工作流支持 **release**（默认，非 debuggable）与 **debug**（保留 `application-debuggable`）两种构建类型，二者都使用仓库内公开的 debug 签名。公开签名密钥意味着任何人都能生成同签名安装包，因此请以 Release 来源和 `SHA256SUMS` 为准，不要仅凭签名判断安装包可信。更多信息见 [发布说明](.github/RELEASING.md)。
>
> 若设备上已有其他签名的安装包，覆盖安装前请先导出或备份数据；签名不一致时 Android 会要求卸载，而卸载会清除应用数据。

## 界面预览

> 以下截图来自 Android 测试机（v1.8.0），示例数据仅用于展示。

| 首页 | 记一笔 | 统计 |
| :---: | :---: | :---: |
| <img src="README_FILES/screenshots/01-home.png" width="250" alt="首页：银行卡卡片、月度收支、本月预算与近 7 日趋势"> | <img src="README_FILES/screenshots/02-add-transaction.png" width="250" alt="记一笔：金额键盘输入算式 (20+5)*2 并显示结果 50"> | <img src="README_FILES/screenshots/03-statistics.png" width="250" alt="统计：本月支出、环比、日均与趋势图"> |
| 首页 · 银行卡堆叠、月度收支、预算与 7 日趋势 | 记一笔 · 金额键盘支持四则运算与实时预览 | 统计 · 周期/账户筛选、环比与趋势 |

| 资产管理 | 人情账本 | 多功能计算 |
| :---: | :---: | :---: |
| <img src="README_FILES/screenshots/04-assets.png" width="250" alt="资产管理：银行卡余额、非余额资产与资产分布"> | <img src="README_FILES/screenshots/05-renqing.png" width="250" alt="人情账本：全年净额、收到与送出、往来记录"> | <img src="README_FILES/screenshots/06-calculators.png" width="250" alt="多功能计算：复利、个税、储蓄目标、分期付款、定投计算器"> |
| 资产管理 · 银行卡余额、非余额资产与资产分布 | 人情账本 · 全年净额、往来记录与联系人 | 多功能计算 · 复利、个税、储蓄、分期与定投 |

## 功能特性

### 记账、预算与首页

- **三种账目类型**：支出、收入、还款/转账。还款/转账可选择转出与转入账户，用于记录信用卡还款和账户间资金调拨。
- **金额键盘**：支持 `+`、`−`、`×`、`÷` 和括号，例如 `(20+5)×2`；输入时实时展示计算结果，提供小数点、退格、清除等功能。
- **支付账户联动**：记账时可选择银行卡或钱包，账单与账户余额关联；通知自动记账也可以指定入账账户。
- **首页总览**：显示月度收入、支出与结余，支持年月切换；银行卡卡片可上下翻阅；展示本月预算进度与超支提示；提供近 7 日支出趋势。
- **账单管理**：按关键词搜索；左滑账单可编辑或删除；编辑返回后保留原浏览月份与列表位置。
- **多币种（可选）**：为不同币种维护独立的卡片和统计口径，不做自动汇率换算。
- **自定义记账月**：记账月起始日可配置，预算和周期统计会按你的记账月计算。

### 银行卡、资产与周期账单

- **银行卡管理**：支持储蓄卡和信用卡，记录银行、账户名称、币种、可选尾号与当前余额，并显示银行品牌图标。
- **余额联动**：银行卡与钱包余额随关联账单变化，资产页按币种汇总银行卡余额；还款/转账会联动转出与转入两个账户。
- **非余额资产**：支持房屋、载具、股票、基金、保险、存款、数字货币、其他 8 类资产；按当前价值记录，展示资产分布，并保留每次价值变动的流转记录。
- **周期账单**：支持每日、每周、每月、每年周期；可设置到期提醒、一键生成当期账单、暂停/继续；删除后的周期账单进入回收站，可恢复或彻底删除。

### 统计与智能

- **多周期统计**：按本周、本月、本年或自定义区间统计；按账户筛选（包括未关联账单）；切换趋势与占比；查看分类排行并下钻明细；展示环比上期和日均支出。
- **AI 收支分析**（智能版）：按所选周期生成财务评分与消费提示。运行前会二次确认；只发送按币种汇总的金额、笔数和分类合计，不发送原始账单、备注、账户名称或联系人。
- **多协议 AI 配置**：收支分析和 OCR 可分别配置 API 地址、模型和 Key，支持 OpenAI Chat Completions、OpenAI Responses、Anthropic Messages 三种接口协议。
- **OCR 批量识别**：从图片或记账相册批量识别账单，自动提取日期、金额、分类和备注；识别结果可逐条编辑后导入。

### 自动记账与分类

- **通知自动记账**：在授予通知读取权限后，解析支付宝、微信支付、云闪付等支付通知中的交易信息并写入本地账本，支持去重。
- **非交易通知过滤**：识别并忽略广告、营销、优惠券等非交易通知，默认过滤 0 元通知。
- **关键词自动分类**：内置 50+ 常见中文关键词规则（如“外卖”→餐饮、“滴滴”→交通），支持自定义新增、编辑和删除规则；备注也会参与自动分类。
- **通知关联账户**：可为微信、支付宝、云闪付和其他通知分别指定入账账户；只影响之后识别到的通知，不修改已有账单。
- **兼容环境降级**：在鸿蒙卓易通等兼容环境中可关闭自动记账，避免通知监听异常影响使用；开启前需要系统“通知使用权”。

### 人情账本与记账相册

- **人情账本（可选标签页）**：记录婚礼、丧礼、生日、乔迁、升学、满月等事件；区分收到与送出并计算全年净额；管理联系人、关系和搜索；使用带图标和颜色的标签；查看年度总览、月度趋势、标签与联系人排行；支持导出人情账单和联系人 Excel。
- **记账相册（可选标签页）**：通过系统相机拍照或从相册选图，照片可左右滑动浏览，支持多选与批量删除；可直接作为 OCR 识别来源。

### 数据、导入导出与备份

- **导出**：主账本支持按时间范围导出 Excel 或 CSV；人情账单和联系人支持导出 Excel。
- **模板与导入**：下载可填写的账单模板；支持导入本应用格式（含账单、资产、流转、银行卡资料与自定义分类）、微信账单格式和支付宝账单格式。
- **本地备份**：将账本数据库、记账相册图片和设置打包为 zip，保存在应用私有目录；可导出到文件、恢复和删除，恢复前会自动创建安全副本。
- **云端备份**：支持腾讯云 COS 与 WebDAV，使用你自行提供的密钥和存储配置；支持上传、列出、恢复与删除；自动备份可按周/月执行，并可选清理上一份自动备份。
- **备份加密**：可选 AES-256-GCM 加密，密钥由 PBKDF2-HmacSHA256 派生；恢复加密包时需要输入密码。
- **彻底删除**：本地备份删除前会覆写内容再移除；COS 云端删除后会校验对象已不存在；删除账单为硬删除，数据库启用 SQLite `secure_delete`。
- **储存空间管理**：查看记账相册、备份和缓存占用并清理。

### 个性化、工具与桌面

- **基础版 / 智能版**：基础版不显示智能分析入口，账本数据保存在本机；智能版开放 AI 分析入口，并在发送前确认汇总数据。
- **功能开关**：人情账本、记账相册、OCR 识别、多币种和自动记账均可按需开启或关闭。
- **外观**：支持浅色、深色、跟随系统；可自定义主题色、收入/支出颜色、首页背景与透明度、主币种卡片颜色。
- **桌面小组件**：提供记账概览、快捷记账和多功能计算器三个小组件，切换深浅色后会同步刷新。
- **理财计算**：内置复利、中国个人所得税、储蓄目标、分期付款真实年化（APR）和定投计算器，并提供公式与算法说明。
- **更新检测**：启动时自动检查（可关闭），也可在设置中手动检查；可配置 Gitee 检测仓库、GitHub 下载仓库和代理源。

## 技术栈

| 技术 | 用途 |
| --- | --- |
| Kotlin 1.9.22 | 开发语言 |
| Jetpack Compose / Material 3 | 声明式 UI 与设计系统 |
| Room 2.6.1 | 本地数据库 |
| DataStore | 偏好与配置存储 |
| Navigation Compose | 页面导航 |
| WorkManager | 周期账单检查、自动备份等后台任务 |
| Apache POI 5.2.3 | Excel 读写与模板生成 |
| OkHttp 4.12.0 | 网络请求 |
| KoalaPlot | 统计图表 |
| Android Gradle Plugin 8.2.2 / Gradle 8.5 | 构建 |

## 环境要求

- **Android Studio** Hedgehog（2023.1.1）或更高版本
- **JDK** 17
- **Android SDK** compileSdk 34，build-tools 34.0.0
- **最低设备** Android 8.0（API 26）
- 可选的 **ADB**，用于安装调试包和抓取日志

## 快速开始

### 1. 克隆项目

~~~bash
git clone https://github.com/Murchey/inkqilin-ledger.git
cd inkqilin-ledger
~~~

### 2. 构建与运行

~~~bash
# 运行单元测试
./gradlew testDebugUnitTest

# 构建 debug APK
./gradlew assembleDebug

# 构建 release APK（使用公开 debug 签名）
./gradlew assembleRelease

# 安装到已连接的设备
./gradlew installDebug
~~~

Windows 下请将 `./gradlew` 换为 `.\gradlew.bat`。也可以直接用 Android Studio 打开项目后点击 **Run**；本地打包脚本：

- `build_debug_apk.bat`：在 `dist/` 下生成 debug APK；
- `build_release_apk.bat [versionName] [versionCode]`：在 `dist/release/` 下生成 release APK（已用公开 debug 签名）。`versionName` / `versionCode` 默认读取 `app/build.gradle.kts` 中的值；仅在本地测试需要临时覆盖时才传参，且升级安装要求 `versionCode` 高于已安装版本。

调试包输出位置：`app/build/outputs/apk/debug/app-debug.apk`。
Release 包输出位置：`app/build/outputs/apk/release/app-release.apk`。

> 项目已在 `settings.gradle.kts` 中配置阿里云 Maven 镜像，国内网络可直接构建；GitHub Actions 环境会优先使用官方仓库。
>
> 当前 GitHub Actions 仅用于手动构建和发布（见 [发布说明](.github/RELEASING.md)，支持 release / debug 两种构建类型），不会在 PR 或普通推送时自动触发，请在提交 PR 前本地运行测试。

## 参与贡献

欢迎提交 Bug 反馈、功能建议、文档修正和代码 PR。代码类贡献请遵循 **先 Issue，再签名提交 PR**，以减少重复工作并保证提交可验证。

### 1. 先开 Issue

- 先搜索现有 Issue，并使用固定模板说明问题、复现步骤或建议方案：[新建 Issue](https://github.com/Murchey/inkqilin-ledger/issues/new/choose)。
- 较大的功能、数据结构或行为变更，请先在 Issue 中与维护者确认方向，再开始实现。
- Issue 中请提供应用版本、设备/系统版本、运行模式和复现步骤；截图、日志请先隐去真实姓名、完整卡号、金额等隐私信息。
- Gitee 仅作为代码镜像；当前 Gitee 仓库未启用 Issue，问题反馈请使用上面的 GitHub Issue 模板。

固定模板：

| 模板 | 适用场景 |
| --- | --- |
| Bug 反馈 | 可复现的异常、闪退、数据错误或界面问题 |
| 功能建议 | 新功能、体验优化或产品想法 |
| 使用咨询 | 配置、导入导出、备份恢复等使用问题 |
| 文档修正 | README、贡献指南、注释或发布说明的错漏与改进 |

### 2. Fork 并创建分支

~~~bash
# Fork 后克隆自己的仓库
git clone https://github.com/<你的用户名>/inkqilin-ledger.git
cd inkqilin-ledger

# 添加上游仓库
git remote add upstream https://github.com/Murchey/inkqilin-ledger.git
git fetch upstream

# 从上游 main 创建改动分支
git switch -c fix/issue-123 upstream/main
~~~

请让一个 PR 聚焦一件事；分支建议使用 `fix/`、`feat/`、`docs/` 等前缀。

### 3. 签名提交

本项目要求每个提交同时满足：

1. **DCO 签署**：提交信息包含 `Signed-off-by: 姓名 <邮箱>`，使用 `git commit -s` 自动生成，身份应与提交作者一致。
2. **密码学签名**：使用 GPG 或 SSH 对提交签名，并在 GitHub 上显示 **Verified**。

~~~bash
# 配置好 GPG 或 SSH 签名后，-s 添加 DCO 签署，-S 对提交签名
git commit -s -S -m "fix: 修复编辑账单后返回月份错误"
~~~

GPG 与 SSH 的生成、绑定和验证步骤见 [CONTRIBUTING.md](CONTRIBUTING.md)。如果之后做了 amend 或 rebase，请重新签名并确认每个提交都有效；不要把未签名或签名失效的提交留在 PR 中。若暂时无法配置签名，建议先通过 Issue 说明情况，由维护者协助处理。

### 4. 推送并提交 PR

~~~bash
git push -u origin fix/issue-123
~~~

然后向 `Murchey/inkqilin-ledger` 的 `main` 分支提交 Pull Request，并在描述中使用 `Closes #<Issue 编号>` 关联 Issue。PR 模板会提示你补充改动说明、验证方式和截图。

PR 合并前请确认：

- [ ] 已先创建或关联 Issue，并说明改动范围；
- [ ] 已在本地通过 `./gradlew testDebugUnitTest` 和 `./gradlew assembleDebug`；
- [ ] 涉及界面或交互的改动已附测试机截图/录屏；
- [ ] 每个提交都通过 GPG/SSH 签名并带有 `Signed-off-by`；
- [ ] 没有提交 API Key、签名私钥、真实账单、真实联系人等敏感信息；
- [ ] 同步更新了受影响的文档。

完整流程、签名配置、代码约定和测试要求见 [CONTRIBUTING.md](CONTRIBUTING.md)；英文贡献者请阅读 [CONTRIBUTING_EN.md](CONTRIBUTING_EN.md)。

## 隐私与数据安全

- **本地与可控**：没有账号、广告 SDK 或统计埋点；账本、人情、资产、分类、设置和相册照片默认保存在应用私有目录。基础版模式下，账本数据不会离开本机。
- **可选网络**：版本更新检测可以关闭；AI 分析、OCR 识别、COS/WebDAV 备份都需要你主动配置并触发，请求发往你填写的接口或存储，开发者服务器不保存你的账本和密钥。
- **权限按需申请**：相机/存储用于拍照、选图和导入导出；通知监听用于自动记账；网络用于更新检测和你启用的联网功能。通知监听可随时在系统设置中撤销。
- **AI 与备份边界**：AI 收支分析只发送按币种汇总的数据，不发送原始账单和备注；OCR 会发送你选择的图片；备份可选 AES-256-GCM 加密，恢复前会创建安全副本。
- **删除控制**：账单为硬删除并启用 SQLite `secure_delete`；本地备份删除前覆写内容；云端备份删除后校验对象不存在。
- **完整政策**：以应用内 **设置 → 关于 → 隐私政策** 为准；源码中的文本见 [PrivacyPolicy.kt](app/src/main/java/com/inkqilin/ledger/ui/screens/PrivacyPolicy.kt)。
- **安全问题**：请优先通过 GitHub 仓库的私密漏洞报告（Security → Report a vulnerability）反馈，不要在公开 Issue 中附上敏感数据或可用利用细节。

## 近期更新

### V1.8.1（2026-12）

- **账单导入**：支付宝账单会跳过 `交易状态` 为「交易关闭」的记录，微信账单会跳过 `当前状态` 为「已全额退款」的记录，不再把全额退款的支出导入账本。

### V1.8.0（2026-12）

- **银行卡与账户**：银行卡余额汇总、信用卡还款、还款/转账双账户余额联动；首页支持银行卡卡片上下翻阅，记账时优先选择支付账户。
- **通知与账户**：通知自动记账可关联指定账户；统计页支持按账户筛选。
- **AI / OCR**：合并 AI 服务配置，支持 OpenAI Chat Completions、OpenAI Responses、Anthropic Messages 三种协议；OCR 账单识别的开关移入“功能开关”。
- **记账与设置**：支持自定义记账月起始日；设置页分区状态在二级页返回后保留。
- **桌面小组件**：切换深浅色后立即刷新并同步配色。
- **构建与发布**：GitHub Actions 改为手动构建，使用公开 debug 签名，支持 Release 草稿和 `SHA256SUMS` 校验。

更多版本记录见 [Releases](https://github.com/Murchey/inkqilin-ledger/releases)。

## 支持项目

如果这个项目对你有帮助，欢迎点个 Star 支持一下。

[![GitHub Stars](https://img.shields.io/github/stars/Murchey/inkqilin-ledger?style=social)](https://github.com/Murchey/inkqilin-ledger/stargazers)

[![Star History Chart](https://api.star-history.com/svg?repos=Murchey/inkqilin-ledger&type=Date)](https://star-history.com/#Murchey/inkqilin-ledger&Date)

### 赞赏

**赞赏完全自愿，是对作者持续开发的鼓励，不构成购买服务，也不代表对功能或交付的任何承诺。**

<img src="README_FILES/BUY_ME_A_COFFEE.jpg" width="216" alt="微信赞赏码">

## 许可证

本项目采用 [GNU General Public License v3.0](LICENSE) 许可证。
