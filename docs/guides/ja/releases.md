# リリースと開発手順

変更は専用ブランチと Pull Request を通じて反映します。既定ブランチには PR と成功したチェックが必要です。単独管理のため独立した承認は現在必須ではありません。

1. [開発ガイド](contributing.md)のチェックを実行して PR を作成します。
2. CI は API、MySQL 統合、Web、Android、iOS シミュレーター、実験を検証します。セキュリティ検査には依存関係レビュー、OSV、利用可能な CodeQL が含まれます。
3. チェック成功後にマージし、レビュー済みの main コミットに注釈付きタグを作成します。
4. **Prepare and publish release** を既存タグで手動実行します。履歴とバージョンを確認し、再構築とスキャン後に公開します。
5. 添付と SHA256SUMS を確認します。API JAR、Web アーカイブ、ソース、CycloneDX 一覧が含まれます。署名済みモバイル配布には別の認証情報が必要です。

**Publish showcase** は main の合成データ静的デモを GitHub Pages に配置します。運用責任は[運用ガイド](operations.md)にあります。一覧は Java と固定された Web、Dart 依存関係を対象とします。署名配布前にネイティブ依存関係の一覧を別途作成してください。

リリースには [Android ネイティブ依存関係一覧](../../native-dependencies.md)を含めます。CI は Android と iOS のシミュレーターで共通の予約と手入力による検札を実行します。署名配布とカメラ読み取りには別途検証が必要です。

---

[English](../en/releases.md) · [简体中文](../zh-CN/releases.md) · [日本語](../ja/releases.md)
