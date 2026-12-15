# GitHub Actions 构建与发布说明

工作流文件：[`.github/workflows/android-debug.yml`](workflows/android-debug.yml)。

该工作流只构建和发布 **debug APK**，使用仓库内公开的 debug 签名，不需要额外 Secrets。

## 发布一个新版本

合并改动后，在要发布的提交上打一个新标签并推送。

```bash
git tag V1.7.3
git push origin V1.7.3
```

在 Actions 查看构建状态，成功后从该标签的 Release 下载 Debug APK 和校验文件。

## 自动触发

| 事件 | 行为 |
| --- | --- |
| Pull request 到 `main` / push 到 `main` | 运行 `testDebugUnitTest` 和 `assembleDebug`，上传 artifact `debug-apk`（APK + `SHA256SUMS`），不发布 Release |
| push tag `V*`（大写） | 同样单测并构建 debug APK；成功后发布该 tag 的 GitHub Release |
| push tag `v*`（小写） | 会触发校验并明确失败，不会发布；现有客户端只认大写 `V`，请改用大写标签 |
| Actions 页面手动 `Run workflow` | 用已存在的 tag 重新构建并更新 Release，不移动 tag |

## 版本规则

- `versionName`：tag 去掉开头的大写 `V`，例如 `V1.7.3` → `1.7.3`。只接受大写 `V` 开头的 tag（原因见下文）。普通 CI（PR / push main）使用默认 `1.7.2`。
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

## 手动重新发包（workflow_dispatch）

前提：目标 tag 已存在，且指向包含本工作流、Unix `gradlew`、公开 debug 签名和 `appVersionName` / `appVersionCode` 支持的提交。

1. 打开 **Actions → Android debug APK → Run workflow**。
2. 推荐做法：`Use workflow from` 选 `main`，在 `tag` 输入框填完整 tag（如 `V1.7.3`）。输入优先于页面顶部选择。
3. 另一种做法：`Use workflow from` 直接选这个 tag，把 `tag` 输入框留空。这要求该 tag 本身已经包含本工作流；改造前的旧 tag 上不存在工作流，无法用这种方式启动。需要重发时仍推荐从 `main` 启动。
4. 输入会校验格式 `^V[0-9]+\.[0-9]+\.[0-9]+([.-][A-Za-z0-9.-]+)?$`（如 `V1.7.2`、`V1.7.3-beta.1`）；小写 `v` 或不符合格式的输入会立即失败。随后 checkout 该 tag（不存在的 tag 会在 checkout 阶段失败），构建前还会用 `git rev-parse` 复核 tag 存在且指向当前提交。
5. 构建 job 输出实际构建的 commit；发布 job 会再次 checkout 并比较 tag 当前 commit 与构建 commit，不一致时拒绝发布。

### 首次启用与旧 tag

工作流在发布前会检查 tag 提交中是否存在 `gradlew`、`signing/public-debug.keystore` 以及 `appVersionName` / `appVersionCode` 支持；缺少时会在前置步骤明确失败，不会进入构建或发包。

因此：

- 首次发布必须对**包含本工作流及签名/版本改造的新提交**打新 tag（如 `V1.7.3`）。
- 改造前已存在的旧 tag（例如当前的 `V1.7.2`）不满足这些条件，不能用来重发，也不要把旧 tag 移到新提交上。
- 之后的手动重发只适用于这些改造之后的 tag。

## Release 行为与幂等

- push 新 tag 自动运行一次。工作流不监听 `release` 事件，且用内置 `GITHUB_TOKEN` 创建 Release 不会再次触发 push 工作流，因此不会出现“创建 Release 又触发一遍”的重复运行。
- 同一个 run 的 **Re-run** 复用 `run_number`，versionCode 不变。已存在 Release 时只会用 `gh release upload --clobber` 替换 APK 与 `SHA256SUMS`；不存在时才执行 `gh release create --verify-tag`。
- 手动重新触发会产生新 run：versionCode 增大，但 APK 资产文件名不变，会覆盖同一 Release 中的同名资产；标题和正文不会被改写（只替换资产）。
- 同一 tag 的发布 job 通过 `concurrency` 串行执行，避免并发创建/覆盖冲突。
- 若仓库启用了不可变 Release（immutable releases），已发布资产无法被覆盖；此时需要改发到新的 tag。

## 权限

- 工作流默认 `contents: read`，构建 job 也是 `contents: read`。
- 只有独立的发布 job 拥有 `contents: write`，用于创建/更新 Release 和上传资产。
- 使用 Action 自动注入的 `GITHUB_TOKEN`（`GH_TOKEN` 环境变量），不保存额外密钥。
