# GitHub Actions 构建与发布说明

工作流文件：[`.github/workflows/android-debug.yml`](workflows/android-debug.yml)（显示名称为 Android APK）。

该工作流仅通过 **Actions → Android APK → Run workflow** 手动触发，每次构建并发布一种 APK。`Build type` 可选：

- **release（默认）**：非 debuggable，不包含 debug 专属组件（如 `LiquidSandboxActivity`）；产物为 `app/build/outputs/apk/release/app-release.apk`。
- **debug（历史兼容）**：保留 `application-debuggable` 与 debug 专属组件；产物为 `app/build/outputs/apk/debug/app-debug.apk`。

两种类型都使用仓库里公开的 `signing/public-debug.keystore` 签名，不需要额外 Secrets。“release”指的是 Android 构建类型，不代表签名密钥是私密或安全的。

> 版本号以 `app/build.gradle.kts` 的默认值为准：`versionName` 与 `versionCode` 由构建文件决定，工作流不会用 Gradle 参数覆盖，也不从 `run_number` 推导。标签必须等于 `V` + 应用默认 `versionName`；发布前请先更新构建文件中的默认版本。单次运行的显示名称由 `run-name` 生成。

## 手动构建和发布

1. 确认 `app/build.gradle.kts` 中默认的 `versionName` 与 `versionCode` 已更新，然后选择分支或标签，填写大写 V 开头、且等于 `V` + 应用 `versionName` 的版本标签。也可以直接选择含本工作流的标签并留空。触发前请先推送该标签，或使用草稿模式。
2. 在 **Build type** 选择 `release`（默认）或 `debug`。
3. 如需先审核，在表单中勾选 **构建后保存为 Release 草稿（稍后手动发布）**。可以填写尚未创建的标签，工作流会使用所选分支的提交构建，并将草稿关联到该提交。若标签已存在，则构建标签指向的提交。
4. 如需直接发布，使用已推送的标签并保持草稿选项关闭。运行成功后在 **Releases** 下载 APK 和校验文件。草稿可在同一页面打开，确认后点击 **Publish release**。

每次构建也会在 Actions 运行页上传 `apk` artifact，包含 APK 和 SHA256SUMS，保留 14 天。

## 版本规则

- `versionName` / `versionCode` 取自 `app/build.gradle.kts` 中默认的 `versionName` / `versionCode`。工作流不传入 `-PappVersionName` / `-PappVersionCode`，也不从 `github.run_number` 推导。
- 构建完成后，工作流用 `aapt dump badging` 从实际 APK 读取 `versionName` / `versionCode`，用于资产命名、校验和 Release 说明。标签必须等于 `V` + 应用 `versionName`；不一致时工作流失败。
- 发布新版本前，先更新 `app/build.gradle.kts` 中的默认 `versionName` 与 `versionCode`：`versionCode` 必须大于已发布版本（Gradle 校验范围为 3..2100000000），`versionName` 必须匹配构建文件的格式要求（如 1.8.1 或 1.8.1-beta.1）。
- 本地 `build_release_apk.bat [versionName] [versionCode]` 默认也读取 `app/build.gradle.kts` 的值，也可以为本地测试临时覆盖。注意 CI 发布始终使用仓库里的默认值；若本地覆盖的 `versionCode` 高于之后的 CI 版本，设备将无法直接安装那个 CI 包，除非卸载重装。已安装值可在设备上查看：

  ```powershell
  adb shell dumpsys package com.inkqilin.ledger | findstr versionCode
  ```

- 本地 `build_debug_apk.bat` 与 `build_release_apk.bat` 都不修改构建文件；正式发布前请更新默认版本并提交，再触发工作流。

## 产物与兼容性

- Release 资产固定为（两种构建类型共用同一资产名）：
  - `InkQilin-ledgerV<versionName>.apk`
  - `SHA256SUMS`（`sha256sum -c SHA256SUMS` 可校验）
- tag 必须使用大写 `V` 开头（与历史 tag `V1.7.2` 一致）。现有客户端下载逻辑硬编码了 `releases/download/V<versionName>/InkQilin-ledgerV<versionName>.apk`；工作流会**拒绝小写 `v` 标签**，避免发布出旧客户端无法下载的 Release。
- 客户端的“检查更新”仍读取 Gitee 最新 Release，GitHub Release 是下载源之一；这里的 tag 和资产命名保持与旧下载地址约定一致。
- 每次构建上传的 Actions artifact 名为 `apk`，包含上述 APK 和 `SHA256SUMS`，保留 14 天。
- 构建后会执行并强制校验：
  - `apksigner verify --print-certs` 的签名证书 SHA-256 等于固定值 `65950737617a2c3ef99a1c5b852e6c673327251d93c5beae280c277c107a8f1f`；
  - release：`aapt dump badging` 中**不得**出现 `application-debuggable`；debug：必须出现 `application-debuggable`；
  - tag 必须与 APK 的 versionName 一致（`V<versionName>`）；资产命名、校验与 Release 说明使用从 APK 读取的 versionName / versionCode；
  - 校验和可复验。
- 证书输出和校验结果会写入构建 job 的 Summary。任一校验失败都会中止构建或发布。
- 两种构建类型都使用包名 `com.inkqilin.ledger` 与同一证书。versionCode 不降低时，release 与 debug 之间可以互相覆盖安装并保留数据；同一包名不能同时安装两个版本。切换构建类型不会改变签名，但降级安装会被 Android 拒绝。

## 公开 debug 签名

- keystore：`signing/public-debug.keystore`；alias：`androiddebugkey`；store 密码与 key 密码均为 `android`。
- 证书 SHA-256：`65950737617a2c3ef99a1c5b852e6c673327251d93c5beae280c277c107a8f1f`；有效期至 2056-04-09。
- 这是**公开**密钥，私钥随仓库公开，任何人都能获取并构造同签名安装包。请不要仅凭签名判断安装包可信，应核对来源和 `SHA256SUMS`。
- release 构建仅去掉 `application-debuggable` 和 debug 专属来源集组件，签名证书与 debug 包完全相同；它不是私有发布密钥。应用商店通常不接受 debug 证书，因此该产物面向 GitHub / Gitee 等渠道的直接分发。
- 若未来改用私有 release 密钥，现有由公开 debug 密钥签名的安装包无法覆盖升级，用户需要先备份，再卸载并重新安装新签名的包。

## 重新构建同一版本

- 已有公开 Release 时，普通模式会更新 APK 和 SHA256SUMS；勾选草稿时会先将该 Release 转为草稿，再更新附件。
- 已有草稿时，工作流会更新附件并保留草稿状态。标签尚未创建时，草稿关联的提交同步更新为本次实际构建的提交。
- 同一 tag 切换 `build_type` 会直接替换资产里的 APK 类型，但 versionName / versionCode 不一定变化。这适合修复同一版本的产物，不适合作为新版本分发给用户；需要用户升级时请使用新的 tag。
- 已有标签指向的提交需要包含公开签名、Unix Gradle Wrapper，以及 release buildType 的公开签名配置（`signingConfig = signingConfigs.getByName("debug")`）。不含该配置的旧标签不能通过 release 构建的签名校验；标签还必须与该提交默认的 `versionName` 一致。
- 同一标签的发布操作按顺序执行。若仓库启用了不可变 Release，已发布的附件需要通过新版本标签更新。

## 权限

- 工作流默认 `contents: read`，构建 job 也是 `contents: read`。
- 只有独立的发布 job 拥有 `contents: write`，用于创建/更新 Release 和上传资产。
- 使用 Action 自动注入的 `GITHUB_TOKEN`（`GH_TOKEN` 环境变量），不保存额外密钥。
