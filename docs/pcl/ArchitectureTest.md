# PCL: パッケージ構成と依存関係（ArchitectureTest）

- 対象テスト: `cherry.bizcal.ArchitectureTest`
- モード: JUNIT_TO_MATRIX（全列）

## 対象クラス・仕様メモ

- 対象: 本体のパッケージ構成（cherry.bizcal / definition / spi / yaml / internal / engine）の依存関係と、全体に共通する決まり。
- `ClassFileImporter` で本体のクラスだけ（`DO_NOT_INCLUDE_TESTS`）を読み込み、ArchUnit の規則を `check` で検査する。

## 1. マトリクス型PCL

| 区分 | パターンID | 条件(IN) / 確認事項(OU) | C01 | C02 | C03 | C04 | C05 | C06 | C07 | C08 | C09 | C10 | C11 | C12 | C13 | C14 |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| IN | IN-1 | **[検査対象]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-1.1 | └ 本体のクラス（cherry.bizcal 配下。テストのクラスは除く） | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ | ◯ |
| IN | IN-2 | **[規則を適用するクラス]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.1 | └ cherry 配下のすべてのパッケージ（cherry.bizcal 自身と definition / spi / yaml / internal / engine） | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.10 | └ cherry.bizcal（公開 API）のクラス |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| IN | IN-2.2 | └ internal のクラス |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.11 | └ engine 以外のクラス |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| IN | IN-2.3 | └ definition のクラス |   |   | ◯ | ◯ |   |   |   |   |   |   |   |   |   |   |
| IN | IN-2.4 | └ definition のトップレベルクラス（package-info を除く） |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| IN | IN-2.5 | └ spi のクラス |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| IN | IN-2.6 | └ yaml のクラス |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| IN | IN-2.7 | └ yaml 以外のクラス |   |   |   |   |   |   |   | ◯ | ◯ |   |   |   |   |   |
| IN | IN-2.8 | └ RuntimeException を継承するトップレベルクラス |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| IN | IN-2.9 | └ すべてのクラス |   |   |   |   |   |   |   |   |   |   | ◯ | ◯ |   |   |
| OU | OU-1 | **[依存関係]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.1 | └ パッケージ間に循環依存がない | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.9 | └ definition・spi・yaml・internal・engine のどれにも依存しない |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |
| OU | OU-1.2 | └ engine と internal 以外のクラスから使われない |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.10 | └ engine に依存しない |   |   |   |   |   |   |   |   |   |   |   |   |   | ◯ |
| OU | OU-1.3 | └ spi・yaml・internal・engine に依存しない |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.4 | └ cherry.bizcal のクラスのうち、AdjustMethod 以外に依存しない |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |   |
| OU | OU-1.5 | └ yaml・internal・engine に依存しない |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |
| OU | OU-1.6 | └ internal・engine に依存しない |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |   |
| OU | OU-1.7 | └ YAML ライブラリ（org.snakeyaml）に依存しない |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |   |
| OU | OU-1.8 | └ yaml パッケージに依存しない |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |   |
| OU | OU-2 | **[クラスの形と置き場所]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-2.1 | └ record または enum |   |   |   |   | ◯ |   |   |   |   |   |   |   |   |   |
| OU | OU-2.2 | └ BizcalException を継承する |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| OU | OU-2.3 | └ cherry.bizcal パッケージに置かれる |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |   |
| OU | OU-3 | **[注釈・ライブラリ]** |   |   |   |   |   |   |   |   |   |   |   |   |   |   |
| OU | OU-3.1 | └ パッケージに @NullMarked が付いている |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |   |
| OU | OU-3.2 | └ System.Logger と java.util.logging に依存しない（ログは SLF4J） |   |   |   |   |   |   |   |   |   |   |   | ◯ |   |   |

## 2. 列（チェック項目）とJUnitテストの対応表

- C01: `パッケージ間に循環依存がない`
- C02: `internalは標準実装からだけ使う`
- C03: `definitionは値の運び手で他の層に依存しない`（spi・yaml・internal）
- C04: `definitionは値の運び手で他の層に依存しない`（公開 API は AdjustMethod だけ）
- C05: `definitionはrecordかenumだけ`
- C06: `spiは実装の詳細に依存しない`
- C07: `yamlは標準実装と内部に依存しない`
- C08: `YAMLの解析はyamlパッケージだけが行う`（YAML ライブラリ）
- C09: `YAMLの解析はyamlパッケージだけが行う`（yaml パッケージ）
- C10: `実行時例外はBizcalExceptionを継承し公開APIのパッケージに置く`
- C11: `すべてのパッケージがNullMarked`
- C12: `ログはSLF4Jだけを使う`
- C13: `公開APIのパッケージは他のパッケージに依存しない`
- C14: `標準実装はどこからも使わない`

## 3. 変換メモ・抜け漏れ/要確認事項

- 列の分割：`definitionは値の運び手で他の層に依存しない` と `YAMLの解析はyamlパッケージだけが行う` は、1 つの `@Test` で 2 つの規則を検査しているため、規則ごとに 2 列に分割した（C03・C04、C08・C09）。C10 は同じ対象への 2 つの条件（継承と置き場所）を 1 つの規則で検査しているため 1 列とした。
- 変更履歴：`DefaultBizcal` を `cherry.bizcal` から `cherry.bizcal.engine` へ移し、`cherry.bizcal` ↔ `definition`、`cherry.bizcal` ↔ `internal` の循環を解消した。これに合わせて C01 の対象に `cherry.bizcal` 自身を含め（スライスは `cherry.(**)`）、C02 で internal を使えるのを engine に限定し、C13・C14 を追加した。
- C01 が `cherry.bizcal` を含めた循環を検出することは、`AdjustMethod` から `definition` のクラスを参照する変更を一時的に入れて確認した（C01・C13 が失敗）。
- 行の並び：追加した行（IN-2.10・IN-2.11・OU-1.9・OU-1.10）は、既存のパターン ID を変えないよう末尾の番号で採番し、関連する行の近くに置いた。
- 規則が実際に違反を検出することは、導入時に一時的にコードを壊して確認した（definition から internal を参照 → C01・C03 が失敗、spi の @NullMarked を外す → C11 が失敗）。この確認はテストとしては残していない。
- ArchUnit の JUnit 5 用エンジン（archunit-junit5）は使わず、ArchUnit 本体と通常の `@Test` で検査する。JUnit 6 でエンジンが動くか未確認のため。
- 未網羅：公開 API（Bizcal・spi・definition）のメソッドの引数・戻り値に internal の型が現れないこと（C13・C03・C06 で依存自体を禁止しているため実質的には担保される）、spi が definition と公開 API の例外以外に依存しないこと（現状は yaml・internal への依存だけを禁止）。
