# 运维与安全

## 本地演示

Compose 将 API 和 Web 端口绑定到回环地址，并写入虚构数据。生成的 `.env` 不进入 Git，请保密且不要在其他系统复用其凭据。演示配置适合评估。

## 自托管检查清单

1. 准备限制访问的 MySQL 数据库和加密备份。API 启动时通过 Flyway 执行迁移。
2. 使用正常配置运行 API，从密钥管理服务注入 `SHUTTLE_DB_URL`、`SHUTTLE_DB_USER` 和 `SHUTTLE_DB_PASSWORD`，关闭演示配置。
3. 仅在空库首次启动时设置 `SHUTTLE_BOOTSTRAP_USERNAME` 与 `SHUTTLE_BOOTSTRAP_PASSWORD` 创建首位调度员。启动后移除两项设置。
4. 在可信入口终止 TLS，将 `SHUTTLE_WEB_ORIGIN` 配置为目标 Web 来源。限制数据库网络访问，多实例部署需共享限流。
5. 接入真实用户前确定监控、日志访问、保留、删除和事件响应流程。在隔离环境验证备份恢复，恢复后撤销会话。

## 安全模型

API 校验会话、角色、预订所有权、核销员分配和观察授权。会话一小时过期，车票限时且只能使用一次。审计表保存操作者和资源标识，当前不具备防篡改能力。

车辆位置由站点坐标模拟，客户端不采集设备 GPS。模型调用需要服务端配置和用户主动选择。详见[数据处理](../../privacy.md)和[安全控制](../../security.md)。

## 排障与报告

使用 `docker compose logs server` 排查本地启动问题，分享前审查日志。修改 `.env` 不会自动轮换已初始化数据库的账户密码，请与数据库负责人协调。

按照 [SECURITY.md](../../../SECURITY.md) 使用私有渠道报告漏洞。不要在公开议题中粘贴个人资料或凭据。

更多说明见[运维文档](../../operations.md)。

---

[English](../en/operations.md) · [简体中文](../zh-CN/operations.md) · [日本語](../ja/operations.md)
