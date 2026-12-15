# 参与贡献

感谢你愿意改进墨麒麟记账。无论是 Bug 反馈、功能建议、文档修正还是代码 PR，都同样重要。

English version: [CONTRIBUTING_EN.md](CONTRIBUTING_EN.md)

## 总则

- **先 Issue，再代码**：除极小的文档错别字外，请先创建或认领 Issue，再开始实现。
- **一个 PR 聚焦一件事**：把重构、功能、格式化拆开，降低审阅成本。
- **保持本地优先与隐私优先**：不要引入广告 SDK、统计埋点、开发者侧账号或未经说明的数据上传。
- **互相尊重**：就问题论事，不人身攻击；不发布他人的真实账单、联系人、卡号或 API Key。
- **许可证**：项目使用 GPL-3.0。你的贡献会以相同许可证发布；DCO 签署不转移版权。

## 1. 先创建 Issue

使用 [固定 Issue 模板](https://github.com/Murchey/inkqilin-ledger/issues/new/choose)：

| 模板 | 适用场景 |
| --- | --- |
| Bug 反馈 | 可复现的异常、闪退、数据错误或界面问题 |
| 功能建议 | 新功能、体验优化或产品想法 |
| 使用咨询 | 配置、导入导出、备份恢复等使用问题 |
| 文档修正 | README、贡献指南、注释或发布说明的错漏与改进 |

Issue 中请尽量提供：

- 应用版本（设置 → 关于）、设备型号和 Android/兼容层版本；
- 运行模式（基础版 / 智能版）与相关功能开关；
- 可复现的操作步骤、期望结果和实际结果；
- 脱敏后的截图、录屏或日志。

较大的功能、数据库结构变更、依赖升级或界面重做，请等待维护者确认方向后再开始实现，避免做完后因方案不同而返工。Gitee 当前仅作为代码镜像且未启用 Issue，问题反馈请使用 GitHub Issue。

## 2. Fork、分支与开发

### 准备分支

~~~bash
git clone https://github.com/<你的用户名>/inkqilin-ledger.git
cd inkqilin-ledger
git remote add upstream https://github.com/Murchey/inkqilin-ledger.git
git fetch upstream
git switch -c fix/issue-123 upstream/main
~~~

分支名建议使用 `fix/`、`feat/`、`docs/`、`refactor/` 前缀。请始终从最新的 `upstream/main` 开始。

### 开发环境

- Android Studio Hedgehog（2023.1.1）或更高版本
- JDK 17
- Android SDK Platform 34，build-tools 34.0.0
- Android 8.0（API 26）或更高版本的设备/模拟器

### 构建与测试

~~~bash
# 单元测试
./gradlew testDebugUnitTest

# 构建 debug APK
./gradlew assembleDebug

# 安装到连接的设备
./gradlew installDebug
~~~

Windows 下把 `./gradlew` 换成 `.\gradlew.bat`。也可以运行 `build_debug_apk.bat`，产物在 `dist/`。

如果改动涉及手机通知、系统相机、导入导出、备份恢复、Widget 或兼容层，请尽量在真机上验证，并在 PR 中写明设备、系统版本和结果。只验证了模拟器时，请明确说明。

### 代码与数据约定

- 遵循 Kotlin 官方代码风格和仓库现有结构；不要顺手格式化无关文件。
- Compose 界面请复用现有组件、色彩 token 和 Materials，确认浅色/深色、自定义主题色和窄屏布局。
- 修改 Room 实体时递增数据库版本，并在 `RoomMigrations` 中提供可回滚的迁移；不要使用破坏性迁移。旧备份应尽量保持可恢复。
- 新增 DataStore 配置时提供默认值并兼容旧数据，不要随意删除或重命名已有 key。
- 涉及金额、币种、记账月、导入导出和备份格式的改动，请补充或更新单元测试；优先把计算逻辑从 Compose 中抽离。
- 新增权限、网络请求或隐私相关行为时，必须在 PR 中说明用途；不要新增第三方统计、广告或静默上传。
- 不要提交 `local.properties`、API Key、私钥、真实账单/联系人、带个人信息的截图或构建产物。
- 如使用 AI 辅助生成代码，请自行理解、审查并测试，对最终提交负责。
- 用户界面文案以中文为主，请保持现有产品术语一致；重要数据操作要给出明确的成功/失败反馈。

新增或修改功能后，请同步检查 README、`docs/`、设置中的使用引导和 PR 模板提示是否需要更新。

## 3. 签名提交（必须）

项目要求每个进入 `main` 的提交同时满足：

1. **DCO 签署**：提交信息包含 `Signed-off-by: 姓名 <邮箱>`；
2. **密码学签名**：使用 GPG 或 SSH 签名，GitHub 显示 **Verified**。

两者可以一次完成：

~~~bash
git commit -s -S -m "fix: 修复编辑账单后返回月份错误"
~~~

`-s` 添加 DCO 签署，`-S` 创建加密签名。作者身份应为可联系到你的真实姓名/常用邮箱，不要伪造他人的签署。

### 配置 GPG 签名

1. 生成或使用已有 GPG 密钥：

   ~~~bash
   gpg --full-generate-key
   gpg --list-secret-keys --keyid-format=long
   ~~~

2. 把公钥添加到 GitHub：**Settings → SSH and GPG keys → New GPG key**。可用下面的命令导出公钥：

   ~~~bash
   gpg --armor --export <KEY_ID>
   ~~~

3. 配置 Git：

   ~~~bash
   git config --global user.signingkey <KEY_ID>
   git config --global commit.gpgsign true
   ~~~

### 配置 SSH 签名

1. 如已有 SSH 密钥可跳过；否则生成：

   ~~~bash
   ssh-keygen -t ed25519 -C "you@example.com"
   ~~~

2. 把公钥添加到 GitHub，并把 Key type 选为 **Signing Key**（不是仅 Authentication Key）：

   **Settings → SSH and GPG keys → New SSH key → Key type: Signing Key**

3. 配置 Git（`user.signingkey` 指向公钥文件）：

   ~~~bash
   git config --global gpg.format ssh
   git config --global user.signingkey ~/.ssh/id_ed25519.pub
   git config --global commit.gpgsign true
   ~~~

4. 可选：为了在本地验证 SSH 签名，配置 allowed signers：

   ~~~bash
   git config --global gpg.ssh.allowedSignersFile ~/.config/git/allowed_signers
   ~~~

   在 `allowed_signers` 中加入一行 `you@example.com ssh-ed25519 <公钥内容>`（邮箱需与提交作者一致）。

Windows 上请把密钥路径写成 Git 能识别的路径（例如 `C:/Users/you/.ssh/id_ed25519.pub`）。上面的 `~/.ssh/...` 在 Git Bash 中也可使用。

### 验证签名

~~~bash
# 查看最近一次提交的签名与 DCO 行
git log -1 --show-signature

# 查看签名状态（G = good，U = good but untrusted，N = 无签名）
git log -1 --format="%h %G? %GS %s"

# 检查当前分支相对上游的全部提交
git log --show-signature upstream/main..HEAD
~~~

在 GitHub 的提交列表或 PR 的 Commits 标签中，每个提交都应显示 **Verified**。使用 GPG 时，`%G?` 通常应为 `G`；SSH 签名没有 GPG 的信任模型，请以本地验证结果和 GitHub Verified 标记为准。

### amend、rebase 与多次提交

- 修改最近一次提交：`git commit --amend -s -S --no-edit`；
- rebase 后请重新签名，例如 `git rebase --gpg-sign upstream/main`；
- 逐个检查：`git log --show-signature upstream/main..HEAD`。

对已签名的提交做 amend、rebase 或 cherry-pick 后，原签名会失效或被改写。请重新签名并确认所有提交都带 `Signed-off-by`。如果暂时无法配置 GPG/SSH，请先在 Issue 中说明，不要用未签名的 PR 绕过要求。

## 4. 提交 Pull Request

推送分支后，向 `Murchey/inkqilin-ledger` 的 `main` 分支提交 PR：

~~~bash
git push -u origin fix/issue-123
~~~

请在 PR 描述中完成模板要求：

- 写明解决的 Issue（例如 `Closes #123`）和改动范围；
- 列出实际运行的测试/构建命令与结果；
- 界面、交互或性能改动请附测试机截图/录屏；
- 说明是否更新了文档、数据库迁移或备份兼容性；
- 确认每个提交都有 GPG/SSH 签名与 DCO 签署；
- 确认没有提交密钥、真实账单、联系人或其他隐私数据。

维护者可能要求拆分 PR、补充测试或调整实现。合并方式由维护者根据改动大小决定；如需 rebase 或 squash，请配合重新验证签名与提交信息。

## 5. 安全与隐私问题

如果问题涉及可被利用的安全漏洞、密钥泄露或隐私风险，请不要在公开 Issue 中粘贴完整利用细节或真实数据。请使用 GitHub 仓库的 **Security → Report a vulnerability** 私密报告；维护者确认后，再决定公开说明的范围。

公开 Issue 和 PR 中也请只使用脱敏后的示例数据、截图和日志。

## 6. 开发者文档

- [README.md](README.md)：项目介绍与使用说明（中文）
- [README_EN.md](README_EN.md)：English overview
- [发布说明](.github/RELEASING.md)：GitHub Actions 手动构建和 Release 流程
- [界面/设计说明](docs/compose/spec)：部分已有功能的设计与实现记录

再次感谢你的贡献。提交前多跑一次测试、多写一句上下文，都会让审阅更快。
