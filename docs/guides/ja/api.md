# API ガイド

API は HTTP で JSON を送受信します。[ローカルデモ](getting-started.md)を起動し、[OpenAPI](http://localhost:8080/openapi.json) で完全なスキーマを確認できます。ヘルスチェックとログイン以外には Bearer セッションが必要です。

| 領域 | エンドポイント | アクセス |
| --- | --- | --- |
| セッション | `POST /api/login`, `POST /api/logout`, `GET /api/me` | ログインで期限付き Bearer トークンを取得 |
| 時刻表 | `GET /api/stops`, `GET /api/trips`, `GET /api/journeys`, `GET /api/journeys/options` | 認証済み利用者 |
| 予約 | `GET/POST /api/bookings`, `DELETE /api/bookings/{id}`, `POST /api/bookings/{id}/ticket` | 乗客本人の予約 |
| 検札 | `POST /api/board` | 担当検札員 |
| 共有 | `GET/POST /api/grants`, `DELETE /api/grants/{observerId}`, `GET /api/observations` | 乗客が許可し、閲覧者が参照 |
| 運行管理 | `GET/POST /api/routes`, `/api/vehicles`, `/api/calendars`, `/api/templates` | 運行管理者 |
| 支援 | `POST /api/assistant` | 認証済み利用者、読み取り専用 |
| 事案 | `GET/POST /api/incidents`, `POST /api/incidents/{id}/acknowledge` | 乗客が報告し管理者が確認 |

便の検索には秒単位の Unix 時刻を `from` に指定します。行程検索は `origin`、`destination`、秒単位の `departure` を使います。新しい予約意図には新しい要求キーを使い、同じ意図の再試行時だけ再利用します。トークンやチケットコードを記録しないでください。

入力不正は 400、未認証や期限切れは 401、権限不足は 403、対象なしは 404、状態競合は 409 です。再試行前に応答を確認してください。[業務フロー](flows.md)も参照してください。

---

[English](../en/api.md) · [简体中文](../zh-CN/api.md) · [日本語](../ja/api.md)
