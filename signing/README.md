# 公开调试签名

本目录中的 `public-debug.keystore` 是现有 Android Debug 密钥库的固定副本，提交到仓库供本地构建和 GitHub Actions 共同使用。历史调试包已由这把密钥签名，继续使用相同应用 ID、证书和不降低的 versionCode，可以覆盖安装。

- Alias 为 `androiddebugkey`。
- Store password 和 key password 均为 `android`。
- 证书 SHA-256 为 `65950737617a2c3ef99a1c5b852e6c673327251d93c5beae280c277c107a8f1f`。

此密钥库及私钥公开，任何人都能用它签署同应用 ID 的安装包。请从你信任的发布页面安装。

每个 Android APK 都有签名。此前使用的是 Android 自动生成的 debug 签名。固定当前证书后，CI 不会再生成一把不同的临时密钥。已比对 GitHub 的 V1.7.2 发布包、当前 ADB 手机旧包和新构建的证书，三者一致，并已在手机上实测覆盖安装。其他历史构建只有使用相同证书时才能覆盖。
