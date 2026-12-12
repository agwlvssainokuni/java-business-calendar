# PCL: 不変条件（InvariantTest）

- 対象テスト: `cherry.bizcal.InvariantTest`
- モード: JUNIT_TO_MATRIX（全列）

## 対象クラス・仕様メモ

- 対象: `DefaultBizcal`（計算済み構造 `CompiledCalendar` を含む）が、仕様書「不変条件」1〜6 を満たすこと。性質ベースの試験。
- 定義は YAML を経由せず、`cherry.bizcal.definition` のレコードを直接組み立て、ラムダの `CalendarSource` で渡す。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[乱数で生成する定義（seed = 0〜299）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.1 | └ 有効範囲：2020〜2021年の任意の日から 201〜1500 日 | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.2 | └ 休日セット 2 つ：約 5% の日が休日で、一方または両方に振り分ける。1 つ目の有効範囲はカレンダーの前後 0〜59 日広く（1/4 は余白なし）、2 つ目はさらに 0〜29 日広い | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.3 | └ 営業日の例外：約 1.25% の日（営業・休業は半々） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.4 | └ 営業曜日：各曜日 70%（最低 1 曜日） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.5 | └ 締め日の規則 1〜3 件（day 1〜31 または end、adjust は none / following / preceding） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.6 | └ 締め日の例外 0〜2 件（有効範囲の先頭から 1〜12 か月後の月の 8〜21 日） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-1.7 | └ 業務年の規則 1〜2 件（startMonth 1〜12） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[検証の結果]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.1 | └ 検証を通った定義 |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2.2 | └ 検証で弾かれた定義 | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3 | **[確認する日付・引数]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-3.1 | └ 有効範囲内のすべての日付 d |   |   | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |   |
| IN | IN-3.2 | └ 営業日数 n = 1〜4 |   |   |   |   | ◯ | ◯ |   |   |   |   |   |   |   |   |
| IN | IN-3.3 | └ 有効範囲の前日・翌日 |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-1 | **[検証]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.1 | └ 弾かれたときのエラーは months 項目（単調性・実在）だけ | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.2 | └ 検証を通った定義が全体の過半数（@AfterAll） |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2 | **[営業日（素朴な参照実装と突き合わせ）]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.1 | └ isWorkday(d) が参照実装の W(d)（休日セットの和集合）と一致 |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.2 | └ count(from, d)・count(d, to) が参照実装の累積と一致 |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.3 | └ next(d, n) は営業日・count(d, next) = n・前日まで n−1、範囲を超えれば OutOfCoverageException（不変条件 5） |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-2.4 | └ previous(d, n) は営業日・count(prev, d) = n・翌日から n−1、範囲を超えれば OutOfCoverageException（不変条件 5） |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| OU | OU-2.5 | └ adjust：NONE は d、営業日は不変、休業日は FOLLOWING / PRECEDING で営業日（不変条件 6） |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-3 | **[業務年月]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.1 | └ first(m) ≤ d ≤ last(m)、yearMonth(first) = yearMonth(last) = m、firstDayOfYearMonth(d) = first（不変条件 1・2） |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-3.2 | └ last(m−1) + 1 = first(m)、last(m) + 1 = first(m+1)（不変条件 3） |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-3.3 | └ 翌日の業務年月は m または m+1 |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-3.4 | └ 締め日 last(m) が参照実装の C(m) と一致（参照実装で計算できる場合） |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| OU | OU-3.5 | └ 境界が範囲外で OutOfCoverageException なら、yearMonth(from) / yearMonth(to) = m |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-4 | **[業務年]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-4.1 | └ S(Y) ≤ yearMonth(d) < S(Y+1) |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-4.2 | └ firstDayOfYear(Y) ≤ d ≤ lastDayOfYear(Y)、year(first) = year(last) = Y（不変条件 1・2） |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-4.3 | └ firstDayOfYear(Y) = firstDayOfYearMonth(S(Y))、lastDayOfYear(Y) = lastDayOfYearMonth(S(Y+1)−1)（不変条件 4） |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |
| OU | OU-4.4 | └ lastDayOfYear(Y−1) + 1 = firstDayOfYear(Y)（不変条件 3） |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-4.5 | └ 境界が範囲外で OutOfCoverageException なら、year(from) / year(to) = Y |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-5 | **[範囲外]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-5.1 | └ 有効範囲の前日の isWorkday・翌日の yearMonth は OutOfCoverageException |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `invariants`（検証で弾かれた seed）— エラーの種類の確認
- C02: `enoughCases`（@AfterAll）— 検証を通った件数
- C03: `invariants`（isWorkday）
- C04: `invariants`（getNumberOfWorkday）
- C05: `invariants`（getNextWorkday）
- C06: `invariants`（getPreviousWorkday）
- C07: `invariants`（adjust）
- C08: `invariants`（業務年月の分割・往復一致）
- C09: `invariants`（業務年月の連続）
- C10: `invariants`（締め日と参照実装の一致）
- C11: `invariants`（業務年の所属・往復一致）
- C12: `invariants`（業務年と業務年月の整合）
- C13: `invariants`（業務年の連続）
- C14: `invariants`（有効範囲の外側）

## 3. 変換メモ・抜け漏れ/要確認事項

- `invariants` は `@TestFactory` で seed ごとに 300 件の動的テストを生成し、1 件の中で全日付について全性質を確認する。PCL では seed を列にせず、確認する性質（不変条件）ごとに列を分けた。各列は 300 件の seed すべてに対して適用される（検証を通った定義のみ。直近の実行では 264 件）。
- 仕様書の不変条件との対応：1・2 → C08・C11、3 → C09・C13、4 → C12、5 → C05・C06、6 → C07。不変条件 7（参照のみ）と 8（並行安全）はこのテストでは扱わない（8 は ReloadTest C06 が担当）。
- 参照実装（`Model.workday` / `Model.closing`）は 1 つ目の休日セットの有効範囲（= 2 つの休日セットの有効範囲の共通部分）の外を「分からない」とし、その場合は締め日の突き合わせ（C10）を省略する。範囲外に依存する境界の扱いそのものは DefinitionValidationTest C26〜C28 が担当。
- C01 は「弾かれた場合のエラーが months 項目だけ」を確認するが、どの seed が弾かれるかは乱数次第で、特定の検証規則（単調性・実在）を狙って起こしてはいない。
- 対象外：カレンダーが複数ある場合（SpecExamplesTest C39〜C43 が担当）、業務日付（このテストでは使わない）。締め日の例外と規則の切り替え月の重なりは乱数任せで、狙って起こしてはいない。
- 乱数の seed は固定（0〜299）のため再現性がある。新しい不具合パターンを探すために seed の範囲を広げる運用は [要確認]。
