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

## 试点升级与恢复

V8 和 V9 迁移前备份数据库。迁移追加取消记录并保留班次和预约 ID。恢复备份或回滚
旧版 API 前停止写入。撤销恢复出的会话，核对预约、核销、观察授权及取消记录，
再恢复流量。演练应使用隔离环境。

调度指标接口提供有界操作分布。[容量测量指南](../../operations-metrics.md)
说明单位、限流与复现方法。将指标接口限制在管理网络。

成功登录时通过过期时间索引清理最多 100 条过期会话。过期令牌立即失效，清理可在后续登录时完成。

---

[English](../en/operations.md) · [简体中文](../zh-CN/operations.md) · [日本語](../ja/operations.md)

## 账号与取消生命周期

停用账号会撤销会话、共享授权和核销任务。未来已确认预约会取消并释放座位，未使用票据失效。已登车记录和审计历史保留。重置密码仅撤销会话，保留预约和授权。现有 API 不提供恢复已停用账号的操作。

调度员可选择公开取消类别并填写内部说明。公开接口返回固定描述，旧自由文本统一映射为服务中断。内部说明仅通过调度员专用接口查询。

## 单实例 TLS 试点

准备 Docker Compose v2 和可信 TLS 证书。在私有目录放置 `tls.crt` 和 `tls.key`。用 `openssl rand -hex 24` 分别生成数据库密码。调度账号密码须为 12–72 个 UTF-8 字节。

通过受保护的环境设置 `SHUTTLE_DB_ROOT_PASSWORD`、`SHUTTLE_MIGRATION_PASSWORD`、`SHUTTLE_DB_PASSWORD`、`SHUTTLE_TLS_DIR`、`SHUTTLE_WEB_ORIGIN`，首次启动还需设置 `SHUTTLE_BOOTSTRAP_USERNAME` 和 `SHUTTLE_BOOTSTRAP_PASSWORD`。运行账号密码须为至少 32 位十六进制字符。

```sh
docker compose -f ops/pilot/compose.yaml -f ops/pilot/migrate.yaml -f ops/pilot/bootstrap.yaml up -d --build --wait web
docker compose -f ops/pilot/compose.yaml up -d --wait web edge
unset SHUTTLE_BOOTSTRAP_USERNAME SHUTTLE_BOOTSTRAP_PASSWORD
```

入口默认绑定本机 8443。远程访问需配置经过审查的入口。数据库和 API 无宿主机端口，入口屏蔽指标。迁移凭据不会进入常驻 API 容器。Docker 管理员可以查看容器环境变量，真实部署应使用平台的秘密管理和加密备份。

升级前停止写入，备份并验证，再单独运行迁移配置。回滚时停止写入，恢复到隔离数据库并撤销会话。启动 v0.4 前将运行副本中的内部取消说明替换为公开描述，原文仅保留在受保护备份中。核对预约、登车、授权和审计。备份之后的变更需要协调，可能丢失。

使用 `bash scripts/test-pilot-deployment.sh` 和 `bash scripts/test-mysql-recovery.sh /absolute/path/to/candidate.jar` 运行合成演练。需要 Docker、Java 21 和 Maven。部署演练使用临时自签名证书，恢复演练记录就绪耗时。

## 中断运力预演

在运营页面输入已取消班次 ID、本地服务日期、最多 16 个候选班次 ID，以及可选的额外班次 ID。候选班次须与原班次起终点一致，出发时间不早于原班次并位于所选日期内。日期采用浏览器本地时区。预演比较现有候选与增加额外班次后的空座分配，显示受影响的取消预约数。同一座位池仅计算一次，结果会随预约变化。

仅调度员可访问。预演不会预约座位或修改班表。请另行核实车辆和驾驶员可用性，经批准后使用现有发布与取消流程。
