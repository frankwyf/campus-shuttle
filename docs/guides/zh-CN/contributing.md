# 开发指南

## 本地工具

使用 Java 21、Maven 3.9、Node.js 22、Python 3 和 Flutter 3.50.3。Android 构建需要 Android SDK，iOS 模拟器构建需要 macOS 和 Xcode。Docker Compose 提供 MySQL 演示环境。

从仓库根目录分别在终端执行

```sh
cd server && mvn -B -ntp verify
```

```sh
cd web && npm ci && npm test && npm run build && npm audit --audit-level=high
```

```sh
cd mobile && flutter pub get --enforce-lockfile && flutter analyze && flutter test
```

也可在根目录运行 `make check`。Android 模拟器通过 `10.0.2.2` 访问宿主 API，iOS 模拟器使用 `127.0.0.1`。其他地址可用 `--dart-define=API_BASE_URL=https://your-api.example/api` 配置。发布构建要求 HTTPS。

## 修改流程

1. 创建聚焦的分支，为行为和授权边界添加测试。
2. 已发布的数据库迁移不可修改。结构变更应新增迁移。
3. API 变更时更新 `scripts/generate-openapi.py`，执行 `make openapi` 并审查差异。
4. 运行检查、更新相关文档并提交 PR。CI 覆盖隔离 MySQL、Android、iOS 模拟器及离线实验。

## 文档与发布

使用 `python3 scripts/generate-diagrams.py` 重新生成流程图。在全新合成演示上运行 `node scripts/capture-workspace.mjs` 可截取截图。提交前审查图片与制品，排除敏感路径和数据。

[发布流程](../../release.md)说明标签、校验值、SBOM 和手动发布。Release 与 Pages 需维护者主动执行。另见[贡献指南](../../../CONTRIBUTING.md)和 [AGENTS.md](../../../AGENTS.md)。

---

[English](../en/contributing.md) · [简体中文](../zh-CN/contributing.md) · [日本語](../ja/contributing.md)
