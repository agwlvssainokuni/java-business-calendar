# プログラムチェックリスト（PCL）

JUnit テストを、縦軸に条件（IN）と確認事項（OU）、横軸にチェック項目（C01〜）を並べたマトリクス型 PCL に翻訳したもの。
テストクラスごとに1ファイル。各ファイルの「2. 対応表」で列とテストメソッドの対応を、「3. 変換メモ」で列の分割方針・未網羅・要確認事項を示す。

| PCL | テストクラス | 列数 | 主な対象 |
| --- | --- | ---: | --- |
| [SpecExamplesTest.md](SpecExamplesTest.md) | `SpecExamplesTest` | 43 | 仕様書の例（業務年月・業務年・営業日・判定の優先順位・複数カレンダー） |
| [BusinessDateTest.md](BusinessDateTest.md) | `BusinessDateTest` | 22 | 業務日付・業務日時（clock / managed）、日付の省略 |
| [ErrorHandlingTest.md](ErrorHandlingTest.md) | `ErrorHandlingTest` | 28 | 問い合わせ・ビルダーの異常系、有効範囲の端 |
| [DefinitionValidationTest.md](DefinitionValidationTest.md) | `DefinitionValidationTest` | 55 | 読み込み時の検証（書式・参照・重複・単調性・実在） |
| [ReloadTest.md](ReloadTest.md) | `ReloadTest` | 14 | 読み直し・通知・並行性・供給元の失敗・close |
| [InvariantTest.md](InvariantTest.md) | `InvariantTest` | 14 | 不変条件 1〜6 の性質ベース試験 |
| [ArchitectureTest.md](ArchitectureTest.md) | `ArchitectureTest` | 14 | パッケージ構成と依存関係、@NullMarked、例外の継承、ログ |
| [OverloadTest.md](OverloadTest.md) | `OverloadTest` | 42 | 56 個の問い合わせメソッドの名前の振り分けと業務日付の使い方 |
| [YamlDefinitionParserTest.md](YamlDefinitionParserTest.md) | `YamlDefinitionParserTest` | 43 | YAML の構造の誤り、定義ファイルの選択、版の値 |
| [RecordSourceValidationTest.md](RecordSourceValidationTest.md) | `RecordSourceValidationTest` | 12 | YAML 以外の供給元から届く値の検証 |
| [DaylightSavingTimeTest.md](DaylightSavingTimeTest.md) | `DaylightSavingTimeTest` | 14 | 夏時間のあるタイムゾーンでの業務日付・業務日時 |
| [PerformanceTest.md](PerformanceTest.md) | `PerformanceTest` | 8 | 計算量とメモリ量 |
| [ExamplesTest.md](ExamplesTest.md) | `ExamplesTest` | 5 | 定義例（日本の祝日・年末年始・典型的なカレンダー） |

各ファイルの「3. 変換メモ」で、未網羅や `[要確認]` を挙げている。

## 再生成

PCL は `scripts/` の Python スクリプト（標準ライブラリのみ）から生成する。テストを変えたら、該当するスクリプトの
`rows`（IN / OU 行）・`cols`（列と◯）・`memo` を直してから再生成する。Markdown を直接編集しないこと。

```
python3 docs/pcl/scripts/generate_all.py        # すべて
python3 docs/pcl/scripts/reload.py              # 1ファイルだけ
```

| スクリプト | 生成するファイル |
| --- | --- |
| `gen.py` | 共通処理（表の組み立てと検査。◯は末端行だけ、◯のない末端行はエラー） |
| `spec_examples.py` | `SpecExamplesTest.md` |
| `business_date.py` | `BusinessDateTest.md` |
| `error_handling.py` | `ErrorHandlingTest.md` |
| `definition_validation.py` | `DefinitionValidationTest.md` |
| `reload.py` | `ReloadTest.md` |
| `invariant.py` | `InvariantTest.md` |
| `architecture.py` | `ArchitectureTest.md` |
| `overload.py` | `OverloadTest.md` |
| `yaml_parser.py` | `YamlDefinitionParserTest.md` |
| `record_source.py` | `RecordSourceValidationTest.md` |
| `daylight_saving.py` | `DaylightSavingTimeTest.md` |
| `performance.py` | `PerformanceTest.md` |
| `examples.py` | `ExamplesTest.md` |
