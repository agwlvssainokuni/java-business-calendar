from gen import emit, write

rows = [
 ("IN-1", "カレンダー名"),
 ("IN-1.1", "未定義の名前（\"nothing\"）"),
 ("IN-1.2", "null"),
 ("IN-2", "日付と有効範囲（2022-01-01〜2027-12-31）"),
 ("IN-2.1", "日付の引数が有効範囲の前日（isWorkday 2021-12-31）"),
 ("IN-2.2", "終点日が有効範囲の翌日（getNumberOfWorkday 2027-01-01〜2028-01-01）"),
 ("IN-2.3", "N営業日後が有効範囲を超える（getNextWorkday 2027-12-31, n=2）"),
 ("IN-2.4", "補正結果が有効範囲より前（adjust 2022-01-01（土）, PRECEDING）"),
 ("IN-2.5", "業務年の末日が有効範囲より後（lastDayOfYear 2027）"),
 ("IN-2.6", "業務年月そのものが有効範囲外（firstDayOfYearMonth 2030-01）"),
 ("IN-2.7", "有効範囲の末日ちょうどが締め日（lastDayOfYearMonth 2027-12）"),
 ("IN-2.8", "有効範囲の初日ちょうどが業務年月の初日（firstDayOfYearMonth 2022-01）"),
 ("IN-3", "不正な引数"),
 ("IN-3.1", "営業日数 n = 0（getNextWorkday）"),
 ("IN-3.2", "営業日数 n = -1（getPreviousWorkday、名前あり）"),
 ("IN-3.3", "日付が null（isWorkday）"),
 ("IN-3.4", "補正方法が null（adjust）"),
 ("IN-3.5", "業務年月が null（firstDayOfYearMonth）"),
 ("OU-1", "例外"),
 ("OU-1.1", "CalendarNotFoundException"),
 ("OU-1.2", "getCalendarName() が問い合わせた名前"),
 ("OU-1.3", "OutOfCoverageException"),
 ("OU-1.4", "getCalendarName()・getCoverageFrom()・getCoverageTo() がカレンダー名と有効範囲"),
 ("OU-1.5", "IllegalArgumentException"),
 ("OU-2", "正常値"),
 ("OU-2.1", "有効範囲の端ちょうどの日付を返す"),
]
cols = [
 ("C01", "`未定義のカレンダー名`", ["IN-1.1", "OU-1.1", "OU-1.2"]),
 ("C02", "`有効範囲外`（isWorkday 範囲前日）— 例外にカレンダー名と範囲", ["IN-2.1", "OU-1.3", "OU-1.4"]),
 ("C03", "`有効範囲外`（getNumberOfWorkday 終点が範囲外）", ["IN-2.2", "OU-1.3"]),
 ("C04", "`有効範囲外`（getNextWorkday 結果が範囲外）", ["IN-2.3", "OU-1.3"]),
 ("C05", "`有効範囲外`（adjust PRECEDING 結果が範囲外）", ["IN-2.4", "OU-1.3"]),
 ("C06", "`有効範囲外`（lastDayOfYear 2027）", ["IN-2.5", "OU-1.3"]),
 ("C07", "`有効範囲外`（firstDayOfYearMonth 2030-01）", ["IN-2.6", "OU-1.3"]),
 ("C08", "`有効範囲外`（lastDayOfYearMonth 2027-12）— 範囲末日を返す", ["IN-2.7", "OU-2.1"]),
 ("C09", "`有効範囲外`（firstDayOfYearMonth 2022-01）— 範囲初日を返す", ["IN-2.8", "OU-2.1"]),
 ("C10", "`不正な引数`（n = 0）", ["IN-3.1", "OU-1.5"]),
 ("C11", "`不正な引数`（n = -1）", ["IN-3.2", "OU-1.5"]),
 ("C12", "`不正な引数`（日付 null）", ["IN-3.3", "OU-1.5"]),
 ("C13", "`不正な引数`（カレンダー名 null）", ["IN-1.2", "OU-1.5"]),
 ("C14", "`不正な引数`（補正方法 null）", ["IN-3.4", "OU-1.5"]),
 ("C15", "`不正な引数`（業務年月 null）", ["IN-3.5", "OU-1.5"]),
]
memo = [
 "列の分割：`有効範囲外` は問い合わせごとに 8 列（C02〜C09）、`不正な引数` は引数ごとに 6 列（C10〜C15）に分割した。カレンダー名 null（C13）は `不正な引数` 内のケースだが、IN-1（カレンダー名）の行に置いた。",
 "C08・C09 は `有効範囲外` テスト内の「範囲の端ちょうどは答えられる」確認で、異常系ではなく境界値の正常系。",
 "OU-1.4（例外がカレンダー名と範囲を保持する）は C02 だけで確認している。他の列はクラスだけを確認。",
 "未網羅：CalendarNotFoundException の名前なし版（標準カレンダーは構築時に検証されるため到達しない）、`getNumberOfWorkday` の起点日が範囲外、`getPreviousWorkday` の結果が範囲外（InvariantTest C06 で網羅）、`adjust(NONE)` の範囲外、null の Year / LocalDate（業務年・業務年月の日付版）、`listener(null)`・ビルダーの必須項目（source / defaultCalendar）が null。",
 "`不正な引数` テストは null を渡すため `@SuppressWarnings(\"NullAway\")` を付けている。",
]
spec = [
 "対象: `DefaultBizcal` の問い合わせの異常系（仕様書「異常系」の表）と、有効範囲の端の境界値。",
 "定義: 標準フィクスチャ（有効範囲 2022-01-01〜2027-12-31、月〜金営業、jp-national、月末締め、4月開始）。",
]
write("ErrorHandlingTest.md", emit("問い合わせの異常系（ErrorHandlingTest）", "cherry.bizcal.ErrorHandlingTest", spec, rows, cols, memo))
