from gen import emit, write

rows = [
 ("IN-1", "検査対象"),
 ("IN-1.1", "本体のクラス（cherry.bizcal 配下。テストのクラスは除く）"),
 ("IN-2", "規則を適用するクラス"),
 ("IN-2.1", "cherry.bizcal のサブパッケージ（definition / spi / yaml / internal）"),
 ("IN-2.2", "internal のクラス"),
 ("IN-2.3", "definition のクラス"),
 ("IN-2.4", "definition のトップレベルクラス（package-info を除く）"),
 ("IN-2.5", "spi のクラス"),
 ("IN-2.6", "yaml のクラス"),
 ("IN-2.7", "yaml 以外のクラス"),
 ("IN-2.8", "RuntimeException を継承するトップレベルクラス"),
 ("IN-2.9", "すべてのクラス"),
 ("OU-1", "依存関係"),
 ("OU-1.1", "サブパッケージ間に循環依存がない"),
 ("OU-1.2", "cherry.bizcal と internal 以外のクラスから使われない"),
 ("OU-1.3", "spi・yaml・internal に依存しない"),
 ("OU-1.4", "cherry.bizcal のクラスのうち、AdjustMethod 以外に依存しない"),
 ("OU-1.5", "yaml・internal に依存しない"),
 ("OU-1.6", "internal と DefaultBizcal に依存しない"),
 ("OU-1.7", "YAML ライブラリ（org.snakeyaml）に依存しない"),
 ("OU-1.8", "yaml パッケージに依存しない"),
 ("OU-2", "クラスの形と置き場所"),
 ("OU-2.1", "record または enum"),
 ("OU-2.2", "BizcalException を継承する"),
 ("OU-2.3", "cherry.bizcal パッケージに置かれる"),
 ("OU-3", "注釈・ライブラリ"),
 ("OU-3.1", "パッケージに @NullMarked が付いている"),
 ("OU-3.2", "System.Logger と java.util.logging に依存しない（ログは SLF4J）"),
]
B = ["IN-1.1"]
cols = [
 ("C01", "`サブパッケージ間に循環依存がない`", B + ["IN-2.1", "OU-1.1"]),
 ("C02", "`internalは公開APIの実装からだけ使う`", B + ["IN-2.2", "OU-1.2"]),
 ("C03", "`definitionは値の運び手で他の層に依存しない`（spi・yaml・internal）", B + ["IN-2.3", "OU-1.3"]),
 ("C04", "`definitionは値の運び手で他の層に依存しない`（公開 API は AdjustMethod だけ）", B + ["IN-2.3", "OU-1.4"]),
 ("C05", "`definitionはrecordかenumだけ`", B + ["IN-2.4", "OU-2.1"]),
 ("C06", "`spiは実装の詳細に依存しない`", B + ["IN-2.5", "OU-1.5"]),
 ("C07", "`yamlは公開APIの実装と内部に依存しない`", B + ["IN-2.6", "OU-1.6"]),
 ("C08", "`YAMLの解析はyamlパッケージだけが行う`（YAML ライブラリ）", B + ["IN-2.7", "OU-1.7"]),
 ("C09", "`YAMLの解析はyamlパッケージだけが行う`（yaml パッケージ）", B + ["IN-2.7", "OU-1.8"]),
 ("C10", "`実行時例外はBizcalExceptionを継承し公開APIのパッケージに置く`", B + ["IN-2.8", "OU-2.2", "OU-2.3"]),
 ("C11", "`すべてのパッケージがNullMarked`", B + ["IN-2.9", "OU-3.1"]),
 ("C12", "`ログはSLF4Jだけを使う`", B + ["IN-2.9", "OU-3.2"]),
]
memo = [
 "列の分割：`definitionは値の運び手で他の層に依存しない` と `YAMLの解析はyamlパッケージだけが行う` は、1 つの `@Test` で 2 つの規則を検査しているため、規則ごとに 2 列に分割した（C03・C04、C08・C09）。C10 は同じ対象への 2 つの条件（継承と置き場所）を 1 つの規則で検査しているため 1 列とした。",
 "C01 の対象はサブパッケージどうしだけ。`cherry.bizcal` と `definition` は互いに依存している（definition が AdjustMethod を使い、DefaultBizcal が定義のモデルを使う）ため、`cherry.bizcal` を含めた循環の検査はしていない。[要確認: AdjustMethod を definition へ移すなどして循環を解消し、検査対象に含めるか]",
 "C02 は `cherry.bizcal` のどのクラスからも internal を使える規則で、実際に使うのは DefaultBizcal だけ。DefaultBizcal に限定するかは [要確認]。",
 "規則が実際に違反を検出することは、導入時に一時的にコードを壊して確認した（definition から internal を参照 → C01・C03 が失敗、spi の @NullMarked を外す → C11 が失敗）。この確認はテストとしては残していない。",
 "ArchUnit の JUnit 5 用エンジン（archunit-junit5）は使わず、ArchUnit 本体と通常の `@Test` で検査する。JUnit 6 でエンジンが動くか未確認のため。",
 "未網羅：公開 API（Bizcal・spi・definition）のメソッドの引数・戻り値に internal の型が現れないこと、spi が definition と公開 API の例外以外に依存しないこと（現状は yaml・internal への依存だけを禁止）。",
]
spec = [
 "対象: 本体のパッケージ構成（cherry.bizcal / definition / spi / yaml / internal）の依存関係と、全体に共通する決まり。",
 "`ClassFileImporter` で本体のクラスだけ（`DO_NOT_INCLUDE_TESTS`）を読み込み、ArchUnit の規則を `check` で検査する。",
]
write("ArchitectureTest.md", emit("パッケージ構成と依存関係（ArchitectureTest）", "cherry.bizcal.ArchitectureTest", spec, rows, cols, memo))
