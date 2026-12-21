# Campus Shuttle · 校园接驳平台

<p align="center">
  <img src="docs/images/hero.svg" alt="校园接驳线路示意图" width="100%">
</p>

[English](README.md) · [产品指南](docs/product.md) · [架构](docs/architecture.md) · [安全说明](docs/security.md) · [许可证](LICENSE)

一个可自托管的校园交通工作台。乘客规划行程和预约座位，核销员验证车票，调度员管理班表和服务。Vue Web 与 Flutter Android/iOS 客户端使用同一套 Spring Boot API。

![合成数据的乘客工作台](docs/images/workspace.png)

## 本地体验

准备 Docker Compose、Python 3 和 Make，在仓库根目录运行

```sh
make demo
```

打开 [本地工作台](http://localhost:5173)，从本地生成的 `.env` 读取 `SHUTTLE_DEMO_PASSWORD`，使用 `passenger`、`dispatcher`、`inspector` 或 `observer` 登录。API 描述位于 [OpenAPI](http://localhost:8080/openapi.json)。

先以乘客身份预订并领取车票，再使用核销员账号验证。调度员可发布服务日、公告并处理事件。观察者只能查看有效授权覆盖的预订状态。运行 `make stop` 停止服务并保留数据库。

## 产品展示

| 最早到达规划 | 运营工作台 |
| --- | --- |
| ![行程规划结果](docs/images/planner.png) | ![调度工作台](docs/images/operations.png) |
| 综合班次、步行和换乘时间。 | 管理路线、车辆、日历和事件。 |

![系统架构](docs/images/architecture.svg)

![只读助手数据流](docs/images/assistant.svg)

助手默认使用本地班表。外部模型需服务端配置和用户主动选择。ETA 与运力实验使用合成数据，结果供人工参考。

## 阅读入口

- [角色与操作](docs/product.md) · [业务流程图](docs/flows.md)
- [架构与技术决策](docs/architecture.md) · [AI 评测](docs/ai.md)
- [开发环境](docs/development.md) · [测试](docs/testing.md) · [AI 辅助开发约定](AGENTS.md)
- [安全](docs/security.md) · [数据处理](docs/privacy.md) · [运维](docs/operations.md)
- [发布流程](docs/release.md) · [路线图](docs/roadmap.md) · [贡献指南](CONTRIBUTING.md)

演示使用虚构账号、站点和模拟车辆位置。真实遥测、支付、应用商店分发及生产身份联合登录需要单独集成。公开部署前应配置 TLS、密钥管理和共享限流，并完成部署安全审查。项目采用 [MIT](LICENSE) 许可证，第三方声明见 [THIRD_PARTY.md](THIRD_PARTY.md)。
