# 変更履歴

## 0.0.2（2026-12-18）

### 内部

- ビルド時のツールを更新：Error Prone 2.54.0、PIT 1.31.0。実行時の依存ライブラリは変わらない
- Error Prone の新しいチェック（`MixedMutabilityReturnType`）に合わせ、`YamlCalendarSource` の内部メソッドが常に変更できないリストを返すようにした

## 0.0.1（2026-12-13）

### 変更

- `BusinessDateStore` の実装が `Optional` の代わりに `null` を返した場合、`BusinessDateUnavailableException` のメッセージを「保存先からの取得に失敗しました」とし、原因に `NullPointerException` を持たせるようにした（以前は「保存先に業務日付がありません」）。例外の型は変わらない

### 内部

- IDE の警告を解消（`getFirst`/`getLast`、`@Serial`、未使用パラメーターの `_` など）。テストのパッケージも `@NullMarked` にした
- テストを追加：保存先の実装が `null` を返す場合

## 0.0.0（2026-12-13）

最初のリリース。

### 機能

- 窓口 `Bizcal` と標準実装 `DefaultBizcal`：業務日付・業務日時、業務年月・業務年、営業日の判定・補正・計数・N営業日後・前の問い合わせ（カレンダー名・日付の省略に対応した 56 メソッド）
- 業務日付：`clock`（日替わり時刻、夏時間の境目で業務日付が戻らない）と `managed`（`BusinessDateStore` が保持）
- 営業日：営業曜日・複数カレンダーで共有できる休日セット・例外
- 業務年月：締め日の規則（`day` 1〜31 / `end`、`adjust` none / preceding / following）、規則の適用開始、締め日の例外
- 業務年：開始月の規則と適用開始
- 有効範囲：範囲外の問い合わせは `OutOfCoverageException`。範囲外の営業日に依存して締め日が確定しない定義は読み込み時にエラー
- 定義の読み込み：YAML（`YamlCalendarSource`）。書式と意味を検証し、全エラーをファイル名と項目つきで報告
- 計算済みの不変スナップショット：営業日の判定・営業日数 O(1)、N営業日後・前と業務年月・業務年 O(log N)
- 読み直し：`reload()` と一定間隔の変更確認。失敗時は直前の定義を使い続け、ログ（SLF4J）とリスナーで通知
- 拡張点：`CalendarSource`（DB など）、`BusinessDateStore`、`java.time.Clock`

### 付属

- ユーザーガイド（`docs/user-guide.md`）
- 定義例：日本の国民の祝日・休日（2020〜2050 年）と生成スクリプト、年末年始、典型的なカレンダー 2 種（`examples/`）
- 可視化ツール：業務年 1 年分を Markdown に出力（`./gradlew visualize`）

### 動作環境

- Java 25 以上
- 依存：SnakeYAML Engine 3.2、SLF4J API 2.0.20、JSpecify 1.0.1
