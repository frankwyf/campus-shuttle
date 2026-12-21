# API 指南

API 通过 HTTP 传输 JSON。启动[本地演示](getting-started.md)后，可在 [OpenAPI](http://localhost:8080/openapi.json) 查看完整结构。健康检查和登录以外的请求需要 Bearer 会话。

| 领域 | 接口 | 访问范围 |
| --- | --- | --- |
| 会话 | `POST /api/login`, `POST /api/logout`, `GET /api/me` | 登录返回限时 Bearer 令牌 |
| 班表 | `GET /api/stops`, `GET /api/trips`, `GET /api/journeys`, `GET /api/journeys/options` | 已登录用户 |
| 预订 | `GET/POST /api/bookings`, `DELETE /api/bookings/{id}`, `POST /api/bookings/{id}/ticket` | 乘客的本人预订 |
| 核销 | `POST /api/board` | 指定核销员 |
| 共享 | `GET/POST /api/grants`, `DELETE /api/grants/{observerId}`, `GET /api/observations` | 乘客授权，观察者按授权访问 |
| 运营 | `GET/POST /api/routes`, `/api/vehicles`, `/api/calendars`, `/api/templates` | 调度员 |
| 助手 | `POST /api/assistant` | 已登录用户，只读 |
| 事件 | `GET/POST /api/incidents`, `POST /api/incidents/{id}/acknowledge` | 乘客报告，调度员确认 |

班次查询的 `from` 使用秒级 Unix 时间戳。行程查询使用 `origin`、`destination` 和秒级 `departure`。每次预约意图使用新的请求键，同一次重试复用该键。不要记录令牌或车票代码。

校验失败返回 400，会话缺失或过期返回 401，权限不足返回 403，资源不存在返回 404，状态冲突返回 409。重试前先检查响应。参见[业务流程](flows.md)。

---

[English](../en/api.md) · [简体中文](../zh-CN/api.md) · [日本語](../ja/api.md)
