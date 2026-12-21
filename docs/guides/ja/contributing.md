# 開発ガイド

## ローカル環境

Java 21、Maven 3.9、Node.js 22、Python 3、Flutter 3.50.3 を使用します。Android のビルドには Android SDK、iOS シミュレーターには macOS と Xcode が必要です。MySQL デモは Docker Compose で起動します。

リポジトリのルートから各コマンドを別のシェルで実行します。

```sh
cd server && mvn -B -ntp verify
```

```sh
cd web && npm ci && npm test && npm run build && npm audit --audit-level=high
```

```sh
cd mobile && flutter pub get --enforce-lockfile && flutter analyze && flutter test
```

ルートの `make check` でまとめて確認できます。Android エミュレーターは `10.0.2.2`、iOS シミュレーターは `127.0.0.1` でホスト API に接続します。別の接続先は `--dart-define=API_BASE_URL=https://your-api.example/api` で指定します。リリースビルドには HTTPS が必要です。

## 変更手順

1. 作業単位のブランチを作り、動作と認可の境界をテストします。
2. 公開済みの DB 移行は変更せず、新しい移行を追加します。
3. API 変更時は `scripts/generate-openapi.py` を更新し、`make openapi` の差分を確認します。
4. チェックと関連文書の更新後に PR を作成します。CI は隔離 MySQL、Android、iOS シミュレーター、オフライン実験を確認します。

## 文書とリリース

図は `python3 scripts/generate-diagrams.py` で再生成します。スクリーンショットは新しい合成デモから `node scripts/capture-workspace.mjs` で取得します。コミット前に機密情報やローカルパスがないか確認します。

[リリース手順](../../release.md)ではタグ、チェックサム、SBOM、手動公開を説明します。Release と Pages はメンテナーが実行します。[貢献ガイド](../../../CONTRIBUTING.md)と [AGENTS.md](../../../AGENTS.md) も参照してください。

---

[English](../en/contributing.md) · [简体中文](../zh-CN/contributing.md) · [日本語](../ja/contributing.md)
