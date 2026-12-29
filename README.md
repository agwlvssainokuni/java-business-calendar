# business-calendar

[![CI](https://github.com/agwlvssainokuni/java-business-calendar/actions/workflows/ci.yml/badge.svg)](https://github.com/agwlvssainokuni/java-business-calendar/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/agwlvssainokuni/java-business-calendar)](https://github.com/agwlvssainokuni/java-business-calendar/releases/latest)
[![License](https://img.shields.io/github/license/agwlvssainokuni/java-business-calendar)](LICENSE)
[![Java](https://img.shields.io/badge/Java-25%2B-blue)](https://openjdk.org/projects/jdk/25/)

業務システムの日付計算を「業務上の暦」に従わせるための Java ライブラリです。
業務日付・業務日時、締め日で区切る業務年月、開始月で区切る業務年、営業日の判定と計算を、
1つの窓口 `cherry.bizcal.Bizcal` に集約します。

- Java 25 以上
- 最新のリリースと変更履歴：[GitHub のリリース](https://github.com/agwlvssainokuni/java-business-calendar/releases)、[CHANGELOG](CHANGELOG.md)
- ビルド: Gradle Wrapper（`./gradlew build`）。依存のバージョンは `gradle/libs.versions.toml`（バージョンカタログ）で管理します。Error Prone + NullAway で null 安全性を検査します
- null 注釈: [JSpecify](https://jspecify.dev/)。全パッケージが `@NullMarked`（null を取りうる箇所だけ `@Nullable`）
- 依存: [SnakeYAML Engine](https://bitbucket.org/snakeyaml/snakeyaml-engine)（YAML の読み込み）、[SLF4J](https://www.slf4j.org/) API（ログ）

## 使い方

定義ファイルの書き方、業務日付の決め方、問い合わせの意味、読み直し、拡張点、困ったときの対処は
[ユーザーガイド](docs/user-guide.md) にまとめています。
日本の祝日（2020〜2050 年）と典型的なカレンダーの定義例は [examples](examples/README.md) にあります。
定義を業務年 1 年分の表に可視化するツールもあります（`./gradlew visualize --args="--calendar jp-standard --year 2025"`）。

```java
import cherry.bizcal.engine.DefaultBizcal;

DefaultBizcal bizcal = DefaultBizcal.builder()
        .source(new YamlCalendarSource(Path.of("conf/bizcal")))  // 定義の供給元
        .defaultCalendar("tokyo-head")                            // 標準カレンダー
        .businessDateStore(store)                                 // managed 方式を使う場合
        .clock(Clock.systemUTC())                                 // 試験では Clock.fixed(...)
        .reloadInterval(Duration.ofMinutes(5))                    // 一定間隔の変更確認（任意）
        .listener(result -> { /* 読み直しの通知 */ })
        .build();                                                 // 定義エラーなら CalendarDefinitionException

bizcal.today();                                        // 業務日付
bizcal.yearMonth(LocalDate.of(2024, 4, 21));           // 業務年月
bizcal.lastDayOfYearMonth("osaka", YearMonth.of(2024, 5));
bizcal.getNextWorkday(3);                              // 業務日付から数えて3番目の営業日
bizcal.adjust(date, AdjustMethod.FOLLOWING);

bizcal.reload();   // 明示的な読み直し（変更がなければ何もしない）
bizcal.close();    // 一定間隔の変更確認を止める
```

すべての問い合わせに、カレンダー名を取る版と取らない版があります。日付・起点日を省略すると、
そのカレンダーの業務日付を使います（`getNumberOfWorkday` の終点日は省略できません）。

## パッケージ構成

| パッケージ | 内容 |
| --- | --- |
| `cherry.bizcal` | 窓口 `Bizcal`、`AdjustMethod`、例外、読み直しの結果と通知。他のパッケージに依存しない |
| `cherry.bizcal.engine` | 標準実装 `DefaultBizcal`（定義の読み込み・検証・スナップショットの管理と問い合わせ） |
| `cherry.bizcal.spi` | 拡張点 `CalendarSource`、`BusinessDateStore`（と `InMemoryBusinessDateStore`） |
| `cherry.bizcal.definition` | 定義のモデル（record）。`CalendarSource` はこのモデルで定義を返す |
| `cherry.bizcal.yaml` | YAML ファイルの供給元 `YamlCalendarSource` と解析器 |
| `cherry.bizcal.internal` | 検証と計算済み構造（公開 API ではない。`engine` からだけ使う） |

依存は一方向で、循環はありません（`ArchitectureTest` で検査）。A → B は「A が B を使う」を表します。

- `definition` → `cherry.bizcal`
- `spi` → `definition`
- `yaml` → `spi`、`definition`、`cherry.bizcal`
- `internal` → `definition`、`cherry.bizcal`
- `engine` → `internal`、`spi`、`definition`、`cherry.bizcal`（どこからも使われない）

## 定義ファイル

```
{basedir}/
  calendars/     … カレンダー定義（{id}.yml）
  holiday-sets/  … 休日セット（{id}.yml）
```

書式は仕様書どおりです。例は `src/test/java/cherry/bizcal/SpecExamplesTest.java` にあります。

## 実装上の判断

仕様書に明記がない点は次のように決めました。

- **有効範囲の外の営業日に依存する締め日**  
  締め日の補正（`preceding` / `following`）が有効範囲外の日付に及ぶ場合、営業日かどうかは
  参照する休日セットの有効範囲の共通部分（休日セットを参照しなければ無制限）の中で判定します。
  それでも分からない日付は「営業日かもしれないし、そうでないかもしれない」として、締め日の取りうる範囲を求めます。
  - 範囲内の日付がどの業務年月に属するかが確定しない場合は、定義エラー（仕様書の「実在」）にします。
    メッセージで、有効範囲の調整か `months.exceptions` での締め日の指定を促します。
  - 確定はするが値が分からない境界（例: 有効範囲の先頭の業務年月の初日）を問い合わせると、
    `OutOfCoverageException` になります。
- **結果が有効範囲外になる問い合わせ**  
  `firstDayOfYearMonth` などの結果が有効範囲の外になる場合も `OutOfCoverageException` にします
  （例: 有効範囲が 2020-01-01 から始まり 20日締めなら、業務年月 2020-01 の初日 2019-12-21 は範囲外）。
- **補正で締め日が翌月にずれる場合の業務年月の名前**  
  業務年月の名前は、締め日の規則を適用した暦の年月とします。例えば `day: end, adjust: following` で
  2024/8/31（土）が 9/2 に補正されても、その区間の業務年月は 2024-08 です（9/2 を含む暦の年月 9 月ではありません）。
- **夏時間の境目の業務日付（`clock` 方式）**  
  業務日付は「現在時刻から日替わり時刻 `dayStart` を引いた日時の日付」ですが、壁時計の時刻だけで計算すると、
  夏時間の終了で `dayStart` が1日に2回来る日に、業務日付が一時的に前日へ戻ります。業務日付が時間とともに
  戻らないよう、実際に日替わりする瞬間で判定します。
  - `dayStart` が2回ある日（夏時間の終了）は、1回目で日替わりします。
  - `dayStart` が存在しない日（夏時間の開始）は、時計がその時刻を飛び越えた瞬間に日替わりします。
  - 業務日時 `now` は壁時計の現在日時のままです。
- **`managed` 方式での `dayStart`** は定義エラーにします（仕様書の「clock の場合のみ」）。
  `managed` のカレンダーがあるのに `BusinessDateStore` を設定していない場合も定義エラーです。
- **先頭の規則の `from`** は指定できません（定義エラー）。
- **変更の判定**  
  `CalendarSource.fingerprint()` が前回と同じなら読み込みを省略します。`YamlCalendarSource` は
  全ファイルの名前と内容の SHA-256 を返します。fingerprint を持たない供給元では、読み込んだ定義を前回と比較します。
  `reload()` も同じ判定を使い、変更がなければ `UNCHANGED` を返します。
- **書式エラーと意味のエラー**  
  書式エラー（YAML の解析、必須項目、未知の項目など）は全ファイル分をまとめて報告します。
  書式エラーがあると意味の検証（参照、単調性など）には進みません。書式エラーのあるファイルからは定義を作れず、
  それを参照する定義の検証も誤ったエラー（例：「休日セットが定義されていません」）になるためです。
  仕様書の「全エラーを報告」は「その段階で検出できるエラーをすべて報告する」と解釈します。
- **`.yaml` 拡張子**のファイルは黙って無視せず、定義エラーにします。
- **ログ**は SLF4J（ロガー名 `cherry.bizcal.engine.DefaultBizcal`）に出力します。実装（Logback など）はアプリケーション側で用意してください。

## 試験

```
./gradlew test    # 試験とカバレッジのレポート（build/reports/jacoco/test/html/index.html）
./gradlew check   # 上記に加えて、カバレッジの下限（行 95%・分岐 90%）を検証
./gradlew pitest  # ミューテーションテスト（build/reports/pitest/index.html）。数分かかるため check には含めない
```

- カバレッジは JaCoCo で測定します。
- GitHub Actions で、プッシュとプルリクエストのたびに `./gradlew build` を実行します（`.github/workflows/ci.yml`）。
  ミューテーションテストは毎週月曜と手動で実行し、結果の要約を実行結果のページに表示します（`.github/workflows/pitest.yml`）。
- ミューテーションテストは PIT で行います。実装をわざと少し変えた版（ミュータント）に対してテストが失敗するかを調べ、
  テストの強さを測ります。実行時間を抑えるため、`InvariantTest` の乱数の定義は 40 件に減らします
  （system property `bizcal.invariant.cases`）。
- `PerformanceTest` が、仕様書の計算量とメモリ量を確かめます。メモリ量は計算済み構造の大きさから決定的に
  （有効範囲 10 年でビット列 464 バイト・累積和 14,616 バイト）、計算量は同じ問い合わせを有効範囲 1 年と
  1000 年のカレンダーで比べ、実行時間の比が 10 倍未満であることで確かめます（O(N) なら約 1000 倍）。
- `OverloadTest` が、56 個の問い合わせメソッドすべてについて、名前の振り分けと業務日付の使い方を確かめます。
- `ArchitectureTest` が ArchUnit で、パッケージ間の依存関係（`internal` は `engine` からだけ使う、
  YAML の解析は `yaml` パッケージだけ、パッケージ間に循環がない、など）と、全パッケージが `@NullMarked` であること、
  実行時例外が `BizcalException` を継承することを検査します。

仕様書の例の確認に加え、`InvariantTest` が乱数で作った定義について、有効範囲内のすべての日付で
不変条件（分割・往復一致・連続・年と月の整合・営業日の整合・補正）が成り立つこと、
営業日の計算が素朴な参照実装と一致することを確かめます。
