# 業務カレンダー ユーザーガイド

業務システムの日付計算を、暦と時計ではなく「業務上の暦」に従わせるためのライブラリの使い方をまとめたものです。

- [1. できること](#1-できること)
- [2. 導入](#2-導入)
- [3. クイックスタート](#3-クイックスタート)
- [4. 用語](#4-用語)
- [5. カレンダーを定義する](#5-カレンダーを定義する)
- [6. 休日セットを定義する](#6-休日セットを定義する)
- [7. 業務日付と業務日時](#7-業務日付と業務日時)
- [8. 問い合わせ](#8-問い合わせ)
- [9. 例外](#9-例外)
- [10. 読み込み・検証・読み直し](#10-読み込み検証読み直し)
- [11. 定義の供給元と業務日付の保存先を差し替える](#11-定義の供給元と業務日付の保存先を差し替える)
- [12. 試験での使い方](#12-試験での使い方)
- [13. 困ったときは](#13-困ったときは)
- [13.1 定義を可視化して確かめる](#131-定義を可視化して確かめる)
- [14. 対象外のこと](#14-対象外のこと)

---

## 1. できること

| 課題 | このライブラリでの解決 |
| --- | --- |
| 業務日付と実際の日付がずれる（日替わりバッチ、深夜 5 時までは前日扱い、試験での日付固定） | 業務日付を `clock`（時計＋日替わり時刻）または `managed`（日替わり処理が更新）で決める |
| 期間の区切りが暦月・暦年と一致しない（20 日締め、4 月始まりの年度、年末だけ締めを前倒し） | 締め日の規則と例外で業務年月を、開始月の規則で業務年を定義する |
| 営業日を数える（N 営業日後、前営業日、期間中の営業日数、休日の臨時営業） | 営業曜日・休日セット・例外で営業日を定義し、O(1) / O(log N) で計算する |
| カレンダーが複数あり一部を共有する（拠点ごとの休日、全拠点共通の祝日） | 休日セットを複数のカレンダーから参照する |
| 規則が時間とともに変わる（2025 年 4 月から月末締めに変更） | 規則に適用開始（`from`）を持たせる |
| 定義のない範囲を黙って計算してしまう | カレンダーに有効範囲を宣言させ、範囲外は例外にする |

問い合わせはすべて、読み込み時に計算済みの不変な構造だけを参照します。I/O を伴わず（`managed` 方式の業務日付の取得を除く）、複数のスレッドから同時に呼び出せます。

## 2. 導入

- Java 25 以上
- 依存ライブラリ：SnakeYAML Engine（YAML の読み込み）、SLF4J API（ログ）、JSpecify（null 注釈）

現時点では Maven リポジトリに公開していません。[GitHub のリリース](https://github.com/agwlvssainokuni/java-business-calendar/releases)から JAR を取得するか、
リポジトリを取得してビルドしてください。

```
./gradlew build
# build/libs/business-calendar-<バージョン>.jar（ソースと Javadoc の JAR も同じ場所にできる）
```

JAR だけを取得した場合は、依存ライブラリをアプリケーション側で追加してください。

```kotlin
dependencies {
    implementation(files("libs/business-calendar-0.0.1.jar"))
    implementation("org.snakeyaml:snakeyaml-engine:3.2")
    implementation("org.slf4j:slf4j-api:2.0.20")
    implementation("org.jspecify:jspecify:1.0.1")
}
```

ログは SLF4J に出力します。Logback などの SLF4J の実装は、アプリケーション側で用意してください。

## 3. クイックスタート

### 3.1 定義ファイルを置く

```
conf/bizcal/
  calendars/
    tokyo-head.yml
  holiday-sets/
    jp-national.yml
```

`conf/bizcal/holiday-sets/jp-national.yml`

```yaml
id: jp-national
coverage: {from: 2024-01-01, to: 2026-12-31}
dates:
  - {date: 2025-01-01, name: 元日}
  - {date: 2025-01-13, name: 成人の日}
  # …
```

`conf/bizcal/calendars/tokyo-head.yml`

```yaml
id: tokyo-head
timezone: Asia/Tokyo
coverage: {from: 2025-01-01, to: 2025-12-31}

businessDate:
  source: clock
  dayStart: "05:00"         # 4:59 までは前日を業務日付とする

workdays:
  weekdays: [MON, TUE, WED, THU, FRI]
  holidaySets: [jp-national]

months:
  rules:
    - {closing: {day: 20}}  # 20 日締め

years:
  rules:
    - {startMonth: 4}       # 4 月始まり
```

### 3.2 読み込んで問い合わせる

```java
import cherry.bizcal.AdjustMethod;
import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.yaml.YamlCalendarSource;
import java.nio.file.Path;
import java.time.LocalDate;

DefaultBizcal bizcal = DefaultBizcal.builder()
        .source(new YamlCalendarSource(Path.of("conf/bizcal")))
        .defaultCalendar("tokyo-head")
        .build();                     // 定義に誤りがあれば CalendarDefinitionException

LocalDate today = bizcal.today();                                   // 業務日付
var month = bizcal.yearMonth(LocalDate.of(2025, 4, 21));            // 2025-05（20 日締め）
var due = bizcal.getNextWorkday(LocalDate.of(2025, 5, 2), 3);       // 5/2 から数えて 3 番目の営業日
var payday = bizcal.adjust(LocalDate.of(2025, 5, 25), AdjustMethod.PRECEDING); // 休日なら前営業日
```

`DefaultBizcal` は `Bizcal` インターフェースの実装です。アプリケーションの中では `Bizcal` 型で受け渡すと、試験で差し替えやすくなります。アプリケーションの終了時には `close()` を呼んでください（一定間隔の変更確認を使う場合）。

## 4. 用語

| 用語 | 意味 |
| --- | --- |
| カレンダー | 業務上の暦の定義一式。英小文字・数字・ハイフンからなる識別子（`id`）で区別する |
| 標準カレンダー | 問い合わせでカレンダー名を省略したときに使うカレンダー。構築時に 1 つ指定する |
| 有効範囲 | カレンダーが答えられる日付の範囲（両端を含む）。範囲外の問い合わせは例外になる |
| 業務日付・業務日時 | 業務上の「今日」と「現在日時」。実際の日付・時刻と異なってよい |
| 営業曜日 | 原則として営業する曜日 |
| 休日セット | 複数のカレンダーで共有できる、名前付きの休日の集合（国の祝日、全社休日など） |
| 例外 | 1 つのカレンダーだけに適用する、日付単位の営業・休業の指定。最優先で適用する |
| 締め日 | 業務年月の最終日 |
| 業務年月 | 前月の締め日の翌日から当月の締め日までの期間。締め日の規則を適用した暦の年月を名前にする（例：20 日締めの 2025-05 = 2025/4/21〜5/20） |
| 業務年 | 開始月から次の開始月の前月までの業務年月を束ねた期間。最初の業務年月の年を名前にする（例：4 月開始の 2025 年度 = 業務年月 2025-04〜2026-03） |

## 5. カレンダーを定義する

カレンダー 1 つにつき、`calendars/{id}.yml` を 1 つ書きます。ファイル名（拡張子を除く）は `id` と一致させてください。拡張子は `.yml` だけを受け付けます（`.yaml` はエラー）。

### 5.1 項目一覧

| 項目 | 必須 | 内容 |
| --- | --- | --- |
| `id` | 必須 | `[a-z0-9-]+`。ファイル名と一致させる |
| `timezone` | 必須 | IANA のタイムゾーン名（例：`Asia/Tokyo`）。`JST` や `+09:00` は不可 |
| `coverage` | 必須 | 有効範囲 `{from: 日付, to: 日付}`（両端を含む。最大約 1000 年） |
| `businessDate.source` | 必須 | `clock` または `managed`（[7 章](#7-業務日付と業務日時)） |
| `businessDate.dayStart` | 任意 | 日替わり時刻 `"HH:mm"`。既定値 `00:00`。`clock` の場合だけ指定できる |
| `workdays.weekdays` | 必須 | 営業曜日のリスト（`MON`〜`SUN`、1 つ以上、重複不可） |
| `workdays.holidaySets` | 任意 | 参照する休日セットの `id` のリスト |
| `workdays.exceptions` | 任意 | 例外のリスト `{date: 日付, workday: true/false}` |
| `months.rules` | 必須 | 締め日の規則のリスト（1 つ以上） |
| `months.rules[].from` | 先頭以外は必須 | 適用開始の業務年月 `YYYY-MM`。先頭の規則には書かない。昇順 |
| `months.rules[].closing.day` | 必須 | `1`〜`31` または `end`（月末）。月の日数を超える日は月末になる |
| `months.rules[].closing.adjust` | 任意 | 締め日が休業日のときの補正 `none`（既定）/ `preceding`（前営業日）/ `following`（翌営業日） |
| `months.exceptions` | 任意 | 締め日の例外のリスト `{month: 業務年月, closing: 日付}`。補正はしない |
| `years.rules` | 必須 | 業務年の規則のリスト（1 つ以上） |
| `years.rules[].from` | 先頭以外は必須 | 適用開始の業務年 `YYYY`。先頭の規則には書かない。昇順 |
| `years.rules[].startMonth` | 必須 | 開始月 `1`〜`12` |

**値の書式**：日付は `2025-01-01`、年月は `2025-04`、年は `2025`、時刻は `05:00` の形式だけを受け付けます。YAML の暗黙の型変換は使わず、すべて文字列として読んでから解釈するので、日付が JVM のタイムゾーンに左右されることはありません。書かれていない項目（未知の項目）はエラーです。

### 5.2 営業日の決まり方

例外 → 休日セット → 営業曜日の順に判定し、最初に当てはまったもので決まります。

| 例外 | 休日セット | 営業曜日 | 判定 |
| --- | --- | --- | --- |
| 営業 | （問わない） | （問わない） | 営業日 |
| 休業 | （問わない） | （問わない） | 休業日 |
| なし | いずれかに含まれる | （問わない） | 休業日 |
| なし | どれにも含まれない | 含まれる | 営業日 |
| なし | どれにも含まれない | 含まれない | 休業日 |

```yaml
workdays:
  weekdays: [MON, TUE, WED, THU, FRI]
  holidaySets: [jp-national, company-common]
  exceptions:
    - {date: 2025-12-27, workday: true}    # 土曜だが臨時営業
    - {date: 2025-08-13, workday: false}   # 平日だが休業
```

### 5.3 締め日（業務年月）の書き方

| やりたいこと | 書き方 | 業務年月 2025-05 |
| --- | --- | --- |
| 20 日締め | `{closing: {day: 20}}` | 2025/4/21〜5/20 |
| 月末締め | `{closing: {day: end}}` | 2025/5/1〜5/31 |
| 25 日締め、休日なら前営業日 | `{closing: {day: 25, adjust: preceding}}` | 2025/4/26〜5/23（5/25 が日曜、5/24 が土曜のため） |
| 31 日締め（小の月は月末） | `{closing: {day: 31}}` | 2025/5/1〜5/31（4 月は 4/30 締め） |

**規則を途中で変える**：2 つ目以降の規則に `from` を書きます。切り替わる月は、期間の長さが通常と異なります。

```yaml
months:
  rules:
    - {closing: {day: 20}}                    # 2025-03 まで 20 日締め
    - {from: 2025-04, closing: {day: end}}    # 2025-04 から月末締め
# 2025-03 = 2/21〜3/20、2025-04 = 3/21〜4/30（41 日）
```

**特定の月だけ締め日を変える**：`months.exceptions` に書きます。補正はしません。

```yaml
months:
  rules:
    - {closing: {day: 20}}
  exceptions:
    - {month: 2025-12, closing: 2025-12-15}   # 年末だけ 15 日締め
```

**補正で締め日が翌月にずれる場合**：`following` で月末の締め日が翌月の日付になっても、業務年月の名前は規則を適用した月のままです（例：`{day: end, adjust: following}` で 2024/8/31（土）が 9/2 に補正されても、その期間は業務年月 2024-08）。

締め日は月ごとに厳密に増えなければなりません。例外などで前の月の締め日以前になる定義はエラーです。

### 5.4 業務年の書き方

```yaml
years:
  rules:
    - {startMonth: 4}                 # 4 月始まり
    - {from: 2026, startMonth: 1}     # 2026 年から 1 月始まりに変更
# 2025 年度 = 業務年月 2025-04〜2025-12（9 か月）
```

業務年の境界は必ず業務年月の境界と一致します。業務年に独自の例外はありません（締め日の例外がそのまま反映されます）。

### 5.5 有効範囲の決め方

- 有効範囲は、問い合わせに答えたい日付をすべて含むように決めます。
- 参照する休日セットの有効範囲は、カレンダーの有効範囲を覆っていなければなりません。
- 有効範囲の端の業務年月は、期間の一部が範囲外になることがあります。その業務年月の初日・末日のうち範囲外のものは問い合わせると例外になります（例：有効範囲が 2025-01-01 から始まり 20 日締めなら、業務年月 2025-01 の初日 2024-12-21 は範囲外）。
- `preceding` / `following` の補正で、締め日が有効範囲の外の営業日に依存し、範囲内の日付がどの業務年月に属するか決まらない場合は、定義エラーになります（[13 章](#13-困ったときは)）。休日セットの有効範囲をカレンダーより広く取ると避けられます。

## 6. 休日セットを定義する

休日セット 1 つにつき、`holiday-sets/{id}.yml` を 1 つ書きます。

| 項目 | 必須 | 内容 |
| --- | --- | --- |
| `id` | 必須 | `[a-z0-9-]+`。ファイル名と一致させる |
| `coverage` | 必須 | 有効範囲 `{from: 日付, to: 日付}`。この範囲の休日がすべて書かれていることを表す |
| `dates` | 任意 | 休日のリスト `{date: 日付, name: 名称}`（`name` は任意）。日付は有効範囲内で重複不可 |

国の祝日（毎年追加・振替される）は、年ごとに日付を追記し、`coverage.to` を延ばしてください。春分の日などの自動計算はしません。

日本の国民の祝日（2020〜2050 年、振替休日・国民の休日を含む）の休日セットと、その生成スクリプトを [examples](../examples/README.md) に用意しています。

## 7. 業務日付と業務日時

業務日付の決め方は、カレンダーごとに `businessDate.source` で選びます。どちらもカレンダーの `timezone` で計算し、JVM の既定タイムゾーンには依存しません。

| 方式 | 業務日付 `today()` | 業務日時 `now()` | 想定する用途 |
| --- | --- | --- | --- |
| `clock` | 現在時刻から `dayStart` を引いた日時の日付 | 現在日時 | 日替わりを時刻で決めてよい業務 |
| `managed` | `BusinessDateStore` が保持する日付 | 業務日付＋現在時刻の時刻部分 | 日替わりバッチで業務日付を進める業務 |

### 7.1 clock 方式

```yaml
businessDate:
  source: clock
  dayStart: "05:00"
```

- 2025/6/2 4:59 の業務日付は 6/1、5:00 からは 6/2 です。
- **夏時間のあるタイムゾーン**では、業務日付が時間とともに戻らないよう、実際に日替わりする瞬間で判定します。`dayStart` が 1 日に 2 回来る日（夏時間の終了）は 1 回目で、`dayStart` が存在しない日（夏時間の開始）は時計がその時刻を飛び越えた瞬間に日替わりします。業務日時 `now()` は壁時計の現在日時のままです。

### 7.2 managed 方式

```yaml
businessDate:
  source: managed
```

業務日付の保存先 `BusinessDateStore` を構築時に渡します。業務日付はアプリケーション（日替わり処理）が更新するまで変わりません。

```java
BusinessDateStore store = new InMemoryBusinessDateStore();   // 実運用では DB などに保存する実装を用意する
store.setBusinessDate("tokyo-head", LocalDate.of(2025, 3, 31));

Bizcal bizcal = DefaultBizcal.builder()
        .source(source)
        .defaultCalendar("tokyo-head")
        .businessDateStore(store)
        .build();

// 日替わり処理
store.setBusinessDate("tokyo-head", LocalDate.of(2025, 4, 1));
```

- `managed` のカレンダーがあるのに保存先を渡さないと、構築時に定義エラーになります。
- 保存先に業務日付がない、または取得に失敗した場合は `BusinessDateUnavailableException` になります。

### 7.3 時計

現在時刻は構築時に渡す `java.time.Clock` から取得します（既定値は `Clock.systemUTC()`）。タイムゾーンはカレンダーの定義に従うので、`Clock` のゾーンは結果に影響しません。

業務日付が有効範囲の外にあっても `today()` 自体は値を返します。その日付を使う他の問い合わせが範囲外の例外になります。

## 8. 問い合わせ

### 8.1 引数の省略

すべての問い合わせに、先頭引数 `String name`（カレンダー名）を取る版と取らない版があります。

1. カレンダー名を省略すると、標準カレンダーを使います。
2. 日付・起点日を省略すると、そのカレンダーの業務日付を使います（`today` / `now` を除く）。業務日付は 1 回の呼び出しの中で 1 回だけ取得します。
3. `getNumberOfWorkday` の終点日は省略できません。

```java
bizcal.yearMonth();                              // 標準カレンダー・業務日付
bizcal.yearMonth(date);                          // 標準カレンダー・指定日
bizcal.yearMonth("osaka");                       // osaka・osaka の業務日付
bizcal.yearMonth("osaka", date);                 // osaka・指定日
```

### 8.2 一覧

| 問い合わせ | 引数（省略可を除く） | 戻り値 |
| --- | --- | --- |
| `today` | なし | 業務日付 `LocalDate` |
| `now` | なし | 業務日時 `LocalDateTime` |
| `yearMonth` | 日付 | その日付を含む業務年月 `YearMonth` |
| `firstDayOfYearMonth` / `lastDayOfYearMonth` | 日付 または 業務年月 | 業務年月の初日 / 末日（締め日） |
| `year` | 日付 | その日付を含む業務年 `Year` |
| `firstDayOfYear` / `lastDayOfYear` | 日付 または 業務年 | 業務年の初日 / 末日 |
| `isWorkday` | 日付 | 営業日なら `true` |
| `adjust` | 日付、補正方法 | 補正した日付 |
| `getNumberOfWorkday` | 起点日、終点日 | 起点日から終点日まで（両端を含む）の営業日数 |
| `getNextWorkday` | 起点日、営業日数 n | 起点日から数えて n 番目の営業日 |
| `getPreviousWorkday` | 起点日、営業日数 n | 起点日から過去へ数えて n 番目の営業日 |

### 8.3 営業日の数え方

起点日も 1 日目として数えます。

| 問い合わせ | 起点日が営業日 | 起点日が休業日 |
| --- | --- | --- |
| `getNextWorkday(f, 1)` | f 自身 | 翌営業日 |
| `getNextWorkday(f, 2)` | 翌営業日 | 翌々営業日 |
| `getPreviousWorkday(f, 1)` | f 自身 | 前営業日 |
| `adjust(f, FOLLOWING)` | f 自身 | 翌営業日（= `getNextWorkday(f, 1)`） |
| `adjust(f, PRECEDING)` | f 自身 | 前営業日（= `getPreviousWorkday(f, 1)`） |
| `adjust(f, NONE)` | f 自身 | f 自身 |

「翌営業日」が欲しいときは、起点日が営業日なら `getNextWorkday(f, 2)`、休業日なら `getNextWorkday(f, 1)` です。「3 営業日後」の意味（起点日を含むか）は業務によって異なるので、上の表に合わせて n を決めてください。

`getNumberOfWorkday(f, t)` は、f > t なら 0、f = t なら営業日は 1・休業日は 0 です。

### 8.4 計算量

| 問い合わせ | 計算量 |
| --- | --- |
| `isWorkday`、`getNumberOfWorkday` | O(1) |
| `getNextWorkday`、`getPreviousWorkday`、`yearMonth`、`year` など | O(log N)（N は有効範囲の日数） |

有効範囲が 10 年なら、カレンダー 1 つあたりの計算済みの構造は、営業日のビット列が約 0.5 KB、営業日数の累積和が約 15 KB です。

## 9. 例外

| 状況 | 例外 |
| --- | --- |
| 未定義のカレンダー名 | `CalendarNotFoundException`（`getCalendarName()`） |
| 有効範囲外の日付、または結果が有効範囲外 | `OutOfCoverageException`（`getCalendarName()`、`getCoverageFrom()`、`getCoverageTo()`） |
| n < 1、null の引数 | `IllegalArgumentException` |
| `managed` の業務日付を取得できない | `BusinessDateUnavailableException`（`getCalendarName()`、原因の例外） |
| 定義の誤り（構築時） | `CalendarDefinitionException`（`getErrors()` ですべてのエラー） |

いずれも `BizcalException`（`RuntimeException` のサブクラス）を継承しています。まとめて扱う場合は `BizcalException` を捕捉してください。

## 10. 読み込み・検証・読み直し

### 10.1 構築時の検証

`build()` は定義を読み込み、書式と意味を検証し、有効範囲分の計算を済ませます。1 件でもエラーがあれば `CalendarDefinitionException` を送出し、アプリケーションの起動を失敗させてください。エラーはすべて、ファイル名と項目つきで報告されます。

```
カレンダー定義にエラーがあります (2件)
  - calendars/tokyo-head.yml: workdays.weekdays[1]: 曜日は MON〜SUN で指定してください: Tuesday
  - holiday-sets/jp-national.yml: dates[3].date: 日付が重複しています: 2025-01-13
```

書式のエラー（YAML の解析、必須項目、未知の項目、値の形式）があると、意味の検証（参照・単調性など）には進みません。書式のエラーを直すと、次の読み込みで意味のエラーが報告されることがあります。

### 10.2 運用中の読み直し

```java
DefaultBizcal bizcal = DefaultBizcal.builder()
        .source(new YamlCalendarSource(Path.of("conf/bizcal")))
        .defaultCalendar("tokyo-head")
        .reloadInterval(Duration.ofMinutes(5))          // 一定間隔で変更を確認する（任意）
        .listener(result -> {                            // 読み直しの結果の通知（任意）
            if (result.status() == ReloadResult.Status.FAILED) {
                alert("業務カレンダーの読み直しに失敗: " + result.errors());
            }
        })
        .build();

ReloadResult result = bizcal.reload();   // 明示的に読み直す
```

| 結果 `ReloadResult.status()` | 意味 |
| --- | --- |
| `APPLIED` | 新しい定義に差し替えた |
| `UNCHANGED` | 変更がないため差し替えなかった |
| `FAILED` | 失敗したため、直前の定義を使い続ける（`errors()`、`cause()`） |

- 変更の有無は、`YamlCalendarSource` では全ファイルの名前と内容から判定します。
- 差し替えは不可分で、読み直し中も問い合わせは止まりません。1 回の問い合わせは、途中で差し替えが起きても、最初に取得した定義だけで計算します。
- 読み直しの結果は SLF4J（ロガー名 `cherry.bizcal.engine.DefaultBizcal`）にも出力します。
- リスナーは読み直しを行ったスレッドで呼ばれます。リスナーが例外を送出しても、読み直しの結果には影響しません。
- `close()` で一定間隔の変更確認を止めます。

## 11. 定義の供給元と業務日付の保存先を差し替える

### 11.1 CalendarSource（定義の供給元）

YAML ファイル以外（DB など）から定義を読む場合は、`CalendarSource` を実装します。`cherry.bizcal.definition` のレコードで定義を返してください。値の範囲・参照・単調性などの意味の検証は、読み込む側（`DefaultBizcal`）が行います。

```java
public final class DbCalendarSource implements CalendarSource {

    @Override
    public CalendarDefinitions load() {
        List<CalendarDefinition> calendars = /* DB から組み立てる */;
        List<HolidaySetDefinition> holidaySets = /* DB から組み立てる */;
        return new CalendarDefinitions(calendars, holidaySets);
    }

    @Override
    public Optional<String> fingerprint() {
        // 版を表す値（例：最終更新日時）。前回と同じなら読み直しを省略する。
        // 返さない（Optional.empty()）場合は、毎回 load() して内容を比較する。
        return Optional.of(queryMaxUpdatedAt().toString());
    }
}
```

- 書式の誤りは、見つかったものをまとめて `CalendarDefinitionException` で送出してください。
- 各定義の `origin`（出所）はエラー報告に使われます。`"db:calendar/tokyo-head"` のように、どこを直せばよいか分かる値にしてください。
- 締め日の月末は `ClosingDay.END`、日の指定は `ClosingDay.of(20)` で表します（`ClosingDay.of(0)` は月末ではなく範囲外の日としてエラーになります）。

YAML の文字列を DB に保存している場合は、`YamlDefinitionParser.parseCalendar(origin, expectedId, yaml)` / `parseHolidaySet(...)` で解析できます。`expectedId` に `null` を渡すと、id とファイル名の照合をしません。

### 11.2 BusinessDateStore（業務日付の保存先）

`managed` 方式の業務日付を DB などに保存する場合は、`BusinessDateStore` を実装します。複数のスレッドから同時に呼ばれます。

```java
public final class DbBusinessDateStore implements BusinessDateStore {

    @Override
    public Optional<LocalDate> getBusinessDate(String calendarId) {
        return /* SELECT business_date FROM ... WHERE calendar_id = ? */;
    }

    @Override
    public void setBusinessDate(String calendarId, LocalDate date) {
        /* UPDATE ... */
    }
}
```

`getBusinessDate` は問い合わせのたびに呼ばれます（日付を省略した問い合わせ・`today`・`now`）。負荷が気になる場合は、実装の中でキャッシュしてください。

## 12. 試験での使い方

**日付を固定する**：固定の `Clock` を渡します。

```java
Clock clock = Clock.fixed(Instant.parse("2025-06-01T03:00:00Z"), ZoneOffset.UTC); // 東京 12:00
Bizcal bizcal = DefaultBizcal.builder()
        .source(source)
        .defaultCalendar("tokyo-head")
        .clock(clock)
        .build();
```

**業務日付を自由に変える**：`managed` 方式にして、`InMemoryBusinessDateStore` を使います。

**定義をコードで組み立てる**：`CalendarSource` はラムダで書けます。

```java
CalendarDefinitions definitions = new CalendarDefinitions(List.of(calendar), List.of(holidaySet));
Bizcal bizcal = DefaultBizcal.builder()
        .source(() -> definitions)
        .defaultCalendar(calendar.id())
        .build();
```

アプリケーションのコードは `Bizcal` インターフェースに依存させておくと、試験ではモックや別の実装に差し替えられます。

## 13. 困ったときは

| メッセージ（抜粋） | 原因と対処 |
| --- | --- |
| `id がファイル名と一致しません` | `id` とファイル名（拡張子を除く）を揃える |
| `未知の項目です` | 項目名の綴り、字下げ（入れ子の位置）を確認する |
| `IANA のタイムゾーン名で指定してください` | `Asia/Tokyo` のような名前にする（`JST` は不可） |
| `休日セット … の有効範囲 … がカレンダーの有効範囲 … を覆っていません` | 休日セットの `coverage` を延ばす（祝日を追記する）か、カレンダーの `coverage` を縮める |
| `業務年月 … の締め日が、有効範囲外の営業日に依存するため確定できません（候補: …）` | 補正（`preceding` / `following`）の結果が有効範囲の外の営業日に左右される。休日セットの有効範囲をカレンダーより前後に広く取るか、`months.exceptions` でその月の締め日を指定する |
| `締め日が厳密に増加していません` | 締め日の例外が前の月の締め日以前になっていないか確認する |
| `締め日を補正する営業日が … 日以内に見つかりません` | 営業曜日・休日・例外の組み合わせで、補正先の営業日が 1 年以上ない。定義を見直す |
| `source が managed ですが、BusinessDateStore が設定されていません` | `businessDateStore(...)` を渡す |
| `dayStart は source が clock の場合だけ指定できます` | `managed` では `dayStart` を書かない |
| `標準カレンダーが定義されていません` | `defaultCalendar(...)` に、定義済みのカレンダーの `id` を渡す |
| 問い合わせで `OutOfCoverageException` | 日付または結果が有効範囲外。カレンダーの `coverage` を延ばす（休日セットも合わせて延ばす） |
| `BusinessDateUnavailableException` | `managed` の業務日付が保存先にない。日替わり処理で設定されているか確認する |

### 13.1 定義を可視化して確かめる

定義を書いたら、業務年 1 年分を Markdown の表に出力して、締め日・休業日・営業日数を目で確かめられます。
表示する営業日・締め日・業務年月は、ライブラリで計算した結果そのものです。

```
./gradlew visualize --args="--calendar jp-standard --year 2025"
./gradlew visualize --args="--dir conf/bizcal --calendar tokyo-head --year 2025 --out build/tokyo-head-2025.md"
```

| 引数 | 内容 |
| --- | --- |
| `--calendar` | 可視化するカレンダーの id（必須） |
| `--year` | 業務年（既定：今日を含む業務年） |
| `--dir` | 定義のディレクトリ（既定：`examples/bizcal`） |
| `--out` | 出力ファイル（既定：標準出力） |

出力の内容：

- 定義の概要（タイムゾーン、有効範囲、業務日付、営業曜日、休日セット、締め日と業務年の規則）
- 業務年月の一覧（初日、締め日、日数、営業日数）
- 月ごとのカレンダー（休業日は取り消し線、締め日に ◆）と、休業日・例外の理由（どの休日セットの何の休日か）

出力例は [examples/visualized](../examples/visualized) にあります。

## 14. 対象外のこと

- 時刻単位の営業時間（何時から何時まで営業か）
- 祝日の自動算出（春分の日・秋分の日、振替休日など）。休日セットに日付を書いてください
- カレンダー間のタイムゾーン変換
