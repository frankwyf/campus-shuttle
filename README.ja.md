<p align="center">
  <img src="docs/images/hero.svg" alt="キャンパスシャトルの路線図" width="100%">
</p>

<h1 align="center">Campus Shuttle · キャンパス交通プラットフォーム</h1>
<p align="center">行程検索、座席予約、運行管理をまとめたセルフホスト型ワークスペース。</p>
<p align="center">
  <a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a>
</p>
<p align="center">
  <a href="https://github.com/frankwyf/campus-shuttle/actions/workflows/ci.yml"><img src="https://github.com/frankwyf/campus-shuttle/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://github.com/frankwyf/campus-shuttle/actions/workflows/security.yml"><img src="https://github.com/frankwyf/campus-shuttle/actions/workflows/security.yml/badge.svg" alt="セキュリティ"></a>
  <a href="https://github.com/frankwyf/campus-shuttle/releases"><img src="https://img.shields.io/github/v/release/frankwyf/campus-shuttle" alt="最新リリース"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT ライセンス"></a>
</p>

<p align="center"><a href="https://frankwyf.github.io/campus-shuttle/">インタラクティブ製品デモ ↗</a></p>

Campus Shuttle は乗客、運行管理者、検札担当者の作業をつなぎます。時刻表の確認、最早到着経路の検索、座席予約、有効期限付きチケットの検札を一つの流れで体験できます。Vue の Web 画面と Flutter の Android/iOS クライアントは同じ Spring Boot API を利用します。

![架空のデータを使った乗客ワークスペース](docs/images/workspace.png)

## 画面紹介

| 経路検索 | 運行管理 |
| --- | --- |
| ![経路検索結果](docs/images/planner.png) | ![運行管理画面](docs/images/operations.png) |
| 時刻表、徒歩区間、乗り換え時間を考慮します。 | 路線、運行カレンダー、通知、事案を管理します。 |

| 乗客アシスタント | 運行編集 |
| --- | --- |
| ![アシスタント画面](docs/images/assistant-workspace.png) | ![運行編集画面](docs/images/service-editor.png) |
| 公開時刻表について質問し、根拠を確認できます。 | 日付を指定して運行テンプレートを公開します。 |

| 予約画面 | インポートのプレビュー |
| --- | --- |
| ![予約画面](docs/images/reservation-workspace.png) | ![インポートのプレビュー](docs/images/import-preview.png) |

アシスタントは標準でローカルデータを使います。外部モデルはサーバー設定と利用者の明示的な選択がある場合に確認済みの公開時刻表の表示形式を選択します。到着予測と輸送能力の実験は合成データを使い、人による判断を支援します。

## ローカルで試す

Docker Compose、Python 3、Make を用意し、リポジトリのルートで実行します。

```sh
make demo
```

[ローカル画面](http://localhost:5173) を開きます。生成された `.env` の `SHUTTLE_DEMO_PASSWORD` と `passenger`、`dispatcher`、`inspector`、`observer` のいずれかでログインします。[OpenAPI](http://localhost:8080/openapi.json) で API を確認できます。サービスはループバックにバインドされます。

乗客として予約しチケットを取得した後、別のクライアントで担当の検札員として確認します。運行管理者は事案の確認や運行の公開ができます。閲覧者には有効な共有許可の対象だけが表示されます。`make stop` はデータベースを保持してサービスを停止します。

## ドキュメント

| 目的 | ガイド |
| --- | --- |
| 製品を知る | [製品概要](docs/guides/ja/index.md) · [役割別の操作](docs/guides/ja/workflows.md) |
| デモを起動する | [クイックスタート](docs/guides/ja/getting-started.md) |
| 構成を理解する | [アーキテクチャ](docs/guides/ja/architecture.md) · [業務フロー](docs/guides/ja/flows.md) |
| AI と経路検索 | [AI と評価](docs/guides/ja/ai.md) |
| 運用する | [運用とセキュリティ](docs/guides/ja/operations.md) |
| 開発に参加する | [開発ガイド](docs/guides/ja/contributing.md) · [リリース手順](docs/guides/ja/releases.md) |

![システム構成](docs/images/architecture.svg)

## 利用範囲

デモの停留所、アカウント、車両位置は架空です。実車の位置情報、決済、本番の外部認証、ストア配布には個別の連携が必要です。実利用前に[セキュリティ](docs/security.md)と[データ取扱い](docs/privacy.md)を確認してください。脆弱性の報告方法は [SECURITY.md](SECURITY.md) にあります。

## プロジェクト

[ロードマップ](docs/roadmap.md) · [貢献ガイド](CONTRIBUTING.md) · [行動規範](CODE_OF_CONDUCT.md) · [変更履歴](CHANGELOG.md) · [MIT ライセンス](LICENSE) · [第三者ライセンス](THIRD_PARTY.md)

[v0.3.0 評価ガイド](docs/releases/v0.3.0-guide-ja.md)

[v0.7.0 候補版の説明](docs/releases/v0.7.0-ja.md) · [時刻を含む目的と経路の根拠](docs/guides/ja/ai.md#時刻を含む目的と経路の根拠)

[v0.6.0 リリース説明](docs/releases/v0.6.0-ja.md) · [v0.4.0 試験導入候補の説明](docs/releases/v0.4.0-ja.md)

[運休と再予約](docs/guides/ja/flows.md#取消と再予約)
