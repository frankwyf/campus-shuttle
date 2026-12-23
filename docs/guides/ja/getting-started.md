# クイックスタート

## ローカルデモの起動

Docker Compose、Python 3、Make を用意します。公開リポジトリをクローンし、ルートで実行します。

```sh
git clone https://github.com/frankwyf/campus-shuttle.git
cd campus-shuttle
make demo
```

初回はイメージと依存関係をダウンロードします。ランダムなデモ用認証情報を含むローカルの `.env` を作成し、MySQL、API、Web 画面を起動します。既存の設定は保持されます。ファイルは公開しないでください。

[localhost:5173](http://localhost:5173) を開き、`.env` の `SHUTTLE_DEMO_PASSWORD` と次のユーザー名でログインします。

| ユーザー名 | 用途 |
| --- | --- |
| `passenger` | 経路検索、予約、取消、共有 |
| `dispatcher` | 運行管理と事案確認 |
| `inspector` | 担当便の検札 |
| `observer` | 有効な共有対象の予約状況確認 |

[ヘルスチェック](http://localhost:8080/api/health)と [OpenAPI](http://localhost:8080/openapi.json) で API を確認できます。ポートはローカルホストに限定されます。

## 最初の予約

1. `passenger` でログインし、**Journey planner** を開きます。
2. 出発時刻と二つの停留所を選び、**Find earliest arrival** を実行します。
3. **My bookings** で便と座席を選び、予約します。
4. **Get ticket** でコードを取得します。別のクライアントで `inspector` としてログインし、**Check in** に便 ID とコードを入力します。
5. 予約一覧を更新して乗車状態を確認します。

共有と運行公開の手順は[役割別ガイド](workflows.md)を参照してください。

## 停止とリセット

```sh
make stop
```

停止後もデータベースは残ります。デモ便は初回起動時刻を基準に作成されるため、古いボリュームには出発前の便がない場合があります。破棄可能なデモデータだけであることを確認してから `docker compose down -v` と `make demo` を実行してください。

## トラブルシューティング

- **ポートが使用中** · 競合するサービスを停止するか、`compose.yaml` のループバックのポートを変更します。
- **.env 変更後にログインできない** · 初期化済みの DB アカウントは自動更新されません。担当者と認証情報を変更するか、破棄可能なデモ環境をリセットします。
- **今後の便がない** · 保存された日付を確認し、新しい運行日を公開します。
- **起動に失敗** · `docker compose ps` と `docker compose logs server` を確認します。ログの共有前に内容を確認してください。

## 運休後の再予約

運行管理者が予約済みの将来便を取り消したら、乗客として再ログインし、**予約一覧**から代替経路を検索します。アシスタントの参照元や経路検索を確認し、区間ごとに座席を確定します。確定前に空席が変わる場合があります。[取消と再予約](flows.md#取消と再予約)を参照してください。

---

[English](../en/getting-started.md) · [简体中文](../zh-CN/getting-started.md) · [日本語](../ja/getting-started.md)
