# 安全说明

## 支持的版本

只对**最新 Release** 提供安全更新。旧版本（包括 v0.1.0 这个 debug 签名版本）不再维护。

## 如何确认你装的是官方包

1. 只从本仓库 [Releases](../../releases) 下载，不要使用网盘、群文件或第三方站点的转存包。
2. 校验哈希（每个 Release 都带 `SHA256SUMS.txt`）：

   ```bash
   sha256sum -c SHA256SUMS.txt
   ```

3. 校验签名证书（v0.1.1 起固定）：

   ```bash
   apksigner verify --print-certs PocketScan-<版本>.apk
   ```

   证书 SHA-256 应为：

   ```
   e6b52e8541ac67cc4cebe5aec9ec8adbee3733458be485b746a3db261f4a59fc
   ```

   哈希或证书对不上，说明文件被改动过，请立即停止安装并删除。

## 报告安全问题

如果你发现以下情况，请通过 [Issues](../../issues) 或仓库的 Security Advisories 私下报告：

- 安装包被篡改、签名不一致，或有人冒充分发；
- App 出现未声明的网络请求或权限；
- 可能导致扫描件泄露的缺陷。

报告时请**不要附带真实的身份证件、合同、票据等扫描件**，用脱敏样例或文字描述即可。

## 我们不会做的事

- 不会要求你关闭手机的安全防护、纯净模式或“未知来源”限制之外的任何保护；
- 不会提供“破解版”“去限制版”“加速版”；
- 不会通过私聊、群文件单独发安装包；
- 不会索要你的扫描件用于排查问题。

## 构建与密钥

- release 包由 GitHub Actions 从公开源码构建，构建流程见 [`.github/workflows/release.yml`](.github/workflows/release.yml)。
- 签名密钥只保存在维护者本地和 GitHub Actions Secrets 中，不进入仓库。
- 如果密钥泄露或需要轮换，会在 Release 说明中公告，并说明旧版本无法直接覆盖升级。
