# 发布与协作流程

变更通过独立分支和 Pull Request 合入。默认分支要求 PR 和检查通过。单维护者项目目前不强制独立审批。

1. 按[开发指南](contributing.md)运行检查并创建 PR。
2. CI 检查 API、MySQL 集成、Web、Android、iOS 模拟器和实验。安全检查包含依赖审查、OSV 和可用的 CodeQL。
3. 检查通过后合并，在审核过的 main 提交上创建带注释的版本标签。
4. 手动运行 **Prepare and publish release** 并输入已有标签。流程验证提交关系和版本，重新构建并扫描产物后发布。
5. 核对发布附件及 SHA256SUMS。附件包含 API JAR、Web 压缩包、源码包和 CycloneDX 清单。签名移动应用需要单独的分发凭据。

**Publish showcase** 将 main 上的合成数据静态演示部署至 GitHub Pages。部署责任见[运维指南](operations.md)。清单覆盖打包的 Java 和锁定的 Web、Dart 依赖。签名分发前需另行生成原生移动依赖清单。

发布附件包含 [Android 原生依赖清单](../../native-dependencies.md)。CI 在 Android 和 iOS 模拟器上运行相同的预约和手动核销流程。签名分发及摄像头扫码需要单独验证。

---

[English](../en/releases.md) · [简体中文](../zh-CN/releases.md) · [日本語](../ja/releases.md)
