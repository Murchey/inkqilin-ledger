# GitHub Actions 构建与发布说明

工作流文件：[`.github/workflows/android-debug.yml`](workflows/android-debug.yml)。

该工作流只构建和发布 **debug APK**，使用仓库内公开的 debug 签名，不需要额外 Secrets。

## 手动构建和发布

工作流仅通过 **Actions → Android debug APK → Run workflow** 触发。提交、PR 和推送标签都不会触发构建。

1. 在 **Use workflow from** 选择分支（通常是 main），填写大写 V 开头的版本标签，例如 V1.7.3。也可以直接选择含本工作流的标签并留空。
2. 如需先审核，在表单中勾选 **构建后保存为 Release 草稿（稍后手动发布）**。可以填写尚未创建的标签，工作流会使用所选分支的提交构建，并将草稿关联到该提交。若标签已存在，则构建标签指向的提交。
3. 如需直接发布，使用已推送的标签并保持草稿选项关闭。运行成功后在 **Releases** 下载 APK 和校验文件。草稿可在同一页面打开，确认后点击 **Publish release**。

每次构建也会在 Actions 运行页上传 debug-apk artifact，包含 APK 和 SHA256SUMS。

## 版本规则

- `versionName`：tag 去掉开头的大写 `V`，例如 `V1.7.3` → `1.7.3`。只接受大写 `V` 开头的 tag（原因见下文）。
- `versionCode`：`3 + github.run_number`。`run_number` 每次新运行递增，首轮为 1，所以最小 versionCode 是 4；同一个 run 的 **Re-run** 复用同一 `run_number`（versionCode 不变），手动重新触发属于新 run，versionCode 会继续增大。
- 两者通过 `-PappVersionName` / `-PappVersionCode` 显式传入，不需要修改 `app/build.gradle.kts`。

## 产物与兼容性

- Release 资产固定为：
  - `InkQilin-ledgerV<versionName>.apk`（debug 包）
  - `SHA256SUMS`（`sha256sum -c SHA256SUMS` 可校验）
- tag 必须使用大写 `V` 开头（与历史 tag `V1.7.2` 一致）。现有客户端下载逻辑硬编码了 `releases/download/V<versionName>/InkQilin-ledgerV<versionName>.apk`；工作流会**拒绝小写 `v` 标签**，避免发布出旧客户端无法下载的 Release。
- 客户端的“检查更新”仍读取 Gitee 最新 Release，GitHub Release 是下载源之一；这里的 tag 和资产命名保持与旧下载地址约定一致。
- 构建后会执行并强制校验：
  - `apksigner verify --print-certs` 的签名证书 SHA-256 等于固定值 `65950737617a2c3ef99a1c5b852e6c673327251d93c5beae280c277c107a8f1f`；
  - `aapt dump badging` 中存在 `application-debuggable`；
  - APK 的 versionName / versionCode 与本次传入值一致；
  - 校验和可复验。
- 证书输出和校验结果会写入构建 job 的 Summary。任一校验失败都会中止构建或发布。

## 公开 debug 签名

- keystore：`signing/public-debug.keystore`；alias：`androiddebugkey`；store 密码与 key 密码均为 `android`。
- 证书 SHA-256：`65950737617a2c3ef99a1c5b852e6c673327251d93c5beae280c277c107a8f1f`。
- 这是**公开**密钥，私钥随仓库公开，任何人都能获取并构造同签名安装包。请不要仅凭签名判断安装包可信，应核对来源和 `SHA256SUMS`。
- 发布的 APK 保留 debug 构建属性（`aapt` 标记 `application-debuggable`）并使用上述公开 debug 签名，这是本仓库 debug 发布包的已知性质。
- 包名仍为 `com.inkqilin.ledger`。继续使用原有公开 debug 签名，已安装同签名旧版本时可直接覆盖安装；若设备上是其它签名的安装包，需要先卸载（注意先备份数据）。

## 重新构建同一版本

- 已有公开 Release 时，普通模式会更新 APK 和 SHA256SUMS；勾选草稿时会先将该 Release 转为草稿，再更新附件。
- 已有草稿时，工作流会更新附件并保留草稿状态。标签尚未创建时，草稿关联的提交同步更新为本次实际构建的提交。
- 已有标签指向的提交需要包含公开签名、Unix Gradle Wrapper 和版本参数支持。改造前的旧标签（例如 V1.7.2）缺少这些文件。
- 同一标签的发布操作按顺序执行。若仓库启用了不可变 Release，已发布的附件需要通过新版本标签更新。

## 权限

- 工作流默认 `contents: read`，构建 job 也是 `contents: read`。
- 只有独立的发布 job 拥有 `contents: write`，用于创建/更新 Release 和上传资产。
- 使用 Action 自动注入的 `GITHUB_TOKEN`（`GH_TOKEN` 环境变量），不保存额外密钥。
