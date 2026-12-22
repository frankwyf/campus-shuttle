# 運用とセキュリティ

## ローカルデモ

Compose は API と Web をループバックにバインドし、架空のデータを作成します。生成された `.env` は Git に含まれません。認証情報を公開したり、他のシステムで再利用したりしないでください。デモ設定は評価用です。

## セルフホストの確認事項

1. アクセスを制限した MySQL と暗号化バックアップを準備します。API の起動時に Flyway が移行を実行します。
2. 通常の API プロファイルを使用し、秘密管理サービスから `SHUTTLE_DB_URL`、`SHUTTLE_DB_USER`、`SHUTTLE_DB_PASSWORD` を設定します。デモプロファイルは無効にします。
3. 空の DB の初回起動時のみ `SHUTTLE_BOOTSTRAP_USERNAME` と `SHUTTLE_BOOTSTRAP_PASSWORD` で最初の管理者を作成します。起動後に両設定を削除します。
4. 信頼できる入口で TLS を終端し、`SHUTTLE_WEB_ORIGIN` を Web のオリジンに設定します。DB のアクセスを制限し、複数 API インスタンスでは共有レート制限を導入します。
5. 実利用者の受け入れ前に監視、ログアクセス、保存期間、削除、事案対応を定めます。隔離環境で復元を試し、復元後はセッションを失効させます。

## セキュリティモデル

API は Bearer セッション、役割、予約の所有権、検札担当、閲覧許可を検証します。セッションは一時間で失効し、チケットは短時間のみ一度使用できます。監査表には操作主体と対象の識別子を記録します。現状では改ざん検知機能はありません。

車両位置は停留所の座標から模擬生成し、クライアントは端末 GPS を収集しません。モデル呼び出しにはサーバー設定と利用者の選択が必要です。[データの取扱い](../../privacy.md)と[セキュリティ対策](../../security.md)も確認してください。

## 障害調査と報告

ローカル起動時の問題は `docker compose logs server` で調査し、共有前にログを確認します。`.env` の変更では初期化済み DB のパスワードは変わりません。DB 管理者と調整してください。

脆弱性は [SECURITY.md](../../../SECURITY.md) の非公開窓口から報告してください。公開 Issue に個人情報や認証情報を記載しないでください。

詳細は[運用ガイド](../../operations.md)を参照してください。

## 試験導入時の更新と復元

V8 と V9 の適用前にバックアップを取得します。追加マイグレーションは便と予約の ID を
保持します。復元や旧 API への切り戻し前に書き込みを停止してください。
復元したセッションを失効させ、予約、乗車、閲覧許可、取消を確認してから
通信を再開します。復元演習は隔離環境で実施します。

管理者向け指標には上限付きの分布があります。[容量測定](../../operations-metrics.md)
で単位、制限、再現方法を確認できます。指標 API は管理ネットワークに制限します。

ログイン成功時に期限インデックスを使い、期限切れセッションを最大 100 件削除します。期限切れトークンは削除前でも無効です。

---

[English](../en/operations.md) · [简体中文](../zh-CN/operations.md) · [日本語](../ja/operations.md)

## アカウントと取消の管理

アカウントを無効化すると、セッション、共有許可、検札担当を失効させます。今後の確定予約を取り消して座席を解放し、未使用チケットを無効にします。乗車記録と監査履歴は保持します。パスワードの再設定ではセッションのみを失効させ、予約と共有許可は保持します。API から無効化を解除することはできません。

運行管理者は公開用の取消区分と内部メモを入力できます。公開 API は固定の説明を返します。旧形式の自由記述は一般的な運行障害として表示します。内部メモは運行管理者専用 API で確認できます。

## 単一インスタンスの TLS 試験導入

Docker Compose v2 と信頼できる TLS 証明書を用意します。非公開ディレクトリに `tls.crt` と `tls.key` を配置します。DB パスワードは `openssl rand -hex 24` などで個別に生成します。管理者パスワードは UTF-8 で 12～72 バイトにします。

保護された環境で `SHUTTLE_DB_ROOT_PASSWORD`、`SHUTTLE_MIGRATION_PASSWORD`、`SHUTTLE_DB_PASSWORD`、`SHUTTLE_TLS_DIR`、`SHUTTLE_WEB_ORIGIN`、初回のみ `SHUTTLE_BOOTSTRAP_USERNAME` と `SHUTTLE_BOOTSTRAP_PASSWORD` を設定します。実行用 DB パスワードは 32 文字以上の16進数にします。

```sh
docker compose -f ops/pilot/compose.yaml -f ops/pilot/migrate.yaml -f ops/pilot/bootstrap.yaml up -d --build --wait web
docker compose -f ops/pilot/compose.yaml up -d --wait web edge
unset SHUTTLE_BOOTSTRAP_USERNAME SHUTTLE_BOOTSTRAP_PASSWORD
```

入口はループバックの 8443 番にバインドします。外部公開には審査済みの入口を設定します。DB と API はホストポートを持たず、指標は入口で遮断します。移行資格情報は通常の API コンテナから除きます。Docker 管理者は環境変数を参照できます。実運用では秘密管理と暗号化バックアップを導入してください。

更新時は書き込みを停止し、検証済みバックアップを取得して移行用設定を実行します。切り戻しは隔離 DB に復元し、セッションを失効させます。v0.4 の起動前に内部取消メモを公開用の説明に置換し、原本は保護されたバックアップに保持します。予約、乗車、許可、監査を確認します。バックアップ後の変更は照合が必要で、失われる可能性があります。

`bash scripts/test-pilot-deployment.sh` と `bash scripts/test-mysql-recovery.sh /absolute/path/to/candidate.jar` で合成データの演習を実行できます。Docker、Java 21、Maven が必要です。演習用証明書は一時的な自己署名です。
