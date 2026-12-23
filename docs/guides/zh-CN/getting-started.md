# 快速开始

## 启动本地演示

准备 Docker Compose、Python 3 和 Make，克隆公有仓并在根目录执行

```sh
git clone https://github.com/frankwyf/campus-shuttle.git
cd campus-shuttle
make demo
```

首次构建会下载镜像和依赖。命令生成含随机演示凭据的本地 `.env`，启动 MySQL、API 和 Web 工作台。请妥善保管该文件，已有配置会保留。

打开 [localhost:5173](http://localhost:5173)，使用本地文件中的 `SHUTTLE_DEMO_PASSWORD` 和下列账号登录。

| 账号 | 用途 |
| --- | --- |
| `passenger` | 规划、预约、取消和共享预订 |
| `dispatcher` | 管理服务并审核事件 |
| `inspector` | 核销已分配班次的车票 |
| `observer` | 查看有效共享覆盖的预订状态 |

[健康检查](http://localhost:8080/api/health)和 [OpenAPI](http://localhost:8080/openapi.json)可用于核对 API。端口仅绑定本机。

## 完成第一条旅程

1. 以 `passenger` 登录并打开 **Journey planner**。
2. 选择出发时间和两个站点，点击 **Find earliest arrival**。
3. 在 **My bookings** 选择班次和座位并预约。
4. 点击 **Get ticket**。在另一客户端用 `inspector` 登录，在 **Check in** 输入班次 ID 和车票代码。
5. 刷新乘客预订列表，核对核销状态。

更多角色操作见[角色指南](workflows.md)。

## 停止与重置

```sh
make stop
```

停止服务会保留演示数据库。种子班次相对首次启动时间生成，长期保留的数据库可能已无即将出发的班次。确认数据仅供丢弃的演示使用后，可执行 `docker compose down -v`，再运行 `make demo`。

## 常见问题

- **端口占用** · 停止冲突服务，或修改 `compose.yaml` 中的本机端口映射。
- **修改 .env 后登录失败** · 已初始化的数据库账户不会自动改密。请协调轮换，或重置可丢弃的演示卷。
- **没有即将出发的班次** · 检查保留的服务日期，或由调度员发布新日期。
- **启动失败** · 查看 `docker compose ps` 和 `docker compose logs server`。分享日志前先审查内容。

## 处理班次取消

调度员取消有已确认预约的未来班次后，乘客重新登录，在 **我的预约** 中选择 **查找替代方案**。可查看助手引用或在规划器中选择替代路线，逐段确认座位。确认前空座可能变化。参见[取消与改乘](flows.md#取消与改乘)。

---

[English](../en/getting-started.md) · [简体中文](../zh-CN/getting-started.md) · [日本語](../ja/getting-started.md)
