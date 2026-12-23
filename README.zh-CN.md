<p align="center">
  <img src="docs/images/hero.svg" alt="校园接驳线路示意图" width="100%">
</p>

<h1 align="center">Campus Shuttle · 校园接驳平台</h1>
<p align="center">面向校园交通的自托管行程规划、座位预约与运营工作台。</p>
<p align="center">
  <a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a>
</p>
<p align="center">
  <a href="https://github.com/frankwyf/campus-shuttle/actions/workflows/ci.yml"><img src="https://github.com/frankwyf/campus-shuttle/actions/workflows/ci.yml/badge.svg" alt="持续集成"></a>
  <a href="https://github.com/frankwyf/campus-shuttle/actions/workflows/security.yml"><img src="https://github.com/frankwyf/campus-shuttle/actions/workflows/security.yml/badge.svg" alt="安全检查"></a>
  <a href="https://github.com/frankwyf/campus-shuttle/releases"><img src="https://img.shields.io/github/v/release/frankwyf/campus-shuttle" alt="最新版本"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT 许可证"></a>
</p>

<p align="center"><a href="https://frankwyf.github.io/campus-shuttle/">互动产品展示 ↗</a></p>

Campus Shuttle 将乘客、调度员和核销员连接到同一条业务流程。查询班次、规划最早到达行程、预约座位并核销限时车票。Vue Web 工作台和 Flutter Android/iOS 客户端共用 Spring Boot API。

![使用合成数据的乘客工作台](docs/images/workspace.png)

## 产品展示

| 行程规划 | 运营工作台 |
| --- | --- |
| ![行程规划结果](docs/images/planner.png) | ![调度工作台](docs/images/operations.png) |
| 综合班次、步行连接与换乘时间。 | 管理路线、服务日历、公告和事件。 |

| 乘客助手 | 班表编辑 |
| --- | --- |
| ![助手工作台](docs/images/assistant-workspace.png) | ![服务编辑器](docs/images/service-editor.png) |
| 查询公开班表信息并查看来源。 | 按日期准备和发布服务模板。 |

| 预约工作台 | 导入预览 |
| --- | --- |
| ![预约工作台](docs/images/reservation-workspace.png) | ![导入预览](docs/images/import-preview.png) |

助手默认使用本地数据。用户主动选择且服务端配置后，外部模型可为已核对的公开班表选择展示样式。到达时间和运力实验使用合成数据，结果供人工参考。

## 快速体验

准备 Docker Compose、Python 3 和 Make，在仓库根目录运行

```sh
make demo
```

打开 [本地工作台](http://localhost:5173)，使用本地生成的 `.env` 中的 `SHUTTLE_DEMO_PASSWORD`，以 `passenger`、`dispatcher`、`inspector` 或 `observer` 登录。接口说明位于 [OpenAPI](http://localhost:8080/openapi.json)。服务仅绑定本机回环地址。

先以乘客身份预约并领取车票，再用另一个客户端以指定核销员身份验票。调度员可审核事件并发布服务。观察者只能查看有效授权覆盖的预订。运行 `make stop` 可停止服务并保留数据库。

## 文档导航

| 目标 | 指南 |
| --- | --- |
| 了解产品 | [产品概览](docs/guides/zh-CN/index.md) · [角色操作](docs/guides/zh-CN/workflows.md) |
| 启动演示 | [快速开始](docs/guides/zh-CN/getting-started.md) |
| 理解系统 | [架构](docs/guides/zh-CN/architecture.md) · [业务流程图](docs/guides/zh-CN/flows.md) |
| 了解 AI 与导航 | [AI 与评测](docs/guides/zh-CN/ai.md) |
| 自托管运维 | [运维与安全](docs/guides/zh-CN/operations.md) |
| 参与开发 | [开发指南](docs/guides/zh-CN/contributing.md) · [发布流程](docs/guides/zh-CN/releases.md) |

![系统架构](docs/images/architecture.svg)

## 使用边界

演示中的站点、账号和车辆位置均为虚构。真实遥测、支付、生产身份联合登录和应用商店分发需要单独集成。接入真实用户前请审阅[安全说明](docs/security.md)与[数据处理](docs/privacy.md)。漏洞报告方式见 [SECURITY.md](SECURITY.md)。

## 项目协作

[路线图](docs/roadmap.md) · [贡献指南](CONTRIBUTING.md) · [行为准则](CODE_OF_CONDUCT.md) · [变更记录](CHANGELOG.md) · [MIT 许可证](LICENSE) · [第三方声明](THIRD_PARTY.md)

[v0.3.0 评估指南](docs/releases/v0.3.0-guide-zh-CN.md)

[v0.7.0 候选说明](docs/releases/v0.7.0-zh-CN.md) · [时间目标与路线证据](docs/guides/zh-CN/ai.md#时间目标与路线证据)

[v0.6.0 发布说明](docs/releases/v0.6.0-zh-CN.md) · [v0.4.0 试点候选说明](docs/releases/v0.4.0-zh-CN.md)

[班次中断与改乘](docs/guides/zh-CN/flows.md#取消与改乘)
