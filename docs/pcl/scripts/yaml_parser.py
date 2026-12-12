from gen import emit, write

CAL = [
 ("文書", [("文書が空", "", "定義が空です"), ("文書がリスト", "", "マッピングで指定してください"), ("文書が空白とコメントだけ", "", "定義が空です")]),
 ("id", [("id がリスト", "id", "単一の値で指定してください"), ("id が空（値なし `id:`）", "id", "値がありません"), ("id が空（空文字列）", "id", "値がありません")]),
 ("coverage", [("coverage が単一の値", "coverage", "マッピングで指定してください"), ("coverage.to がない", "coverage.to", "必須項目がありません")]),
 ("businessDate", [("businessDate がリスト", "businessDate", "マッピングで指定してください"), ("source が不正（system）", "businessDate.source", "clock または managed"),
                   ("source が空", "businessDate.source", "値がありません"), ("dayStart が実在しない時刻（25:00）", "businessDate.dayStart", "HH:mm")]),
 ("workdays", [("weekdays が単一の値", "workdays.weekdays", "リストで指定してください"), ("weekdays が空", "workdays.weekdays", "値がありません"),
               ("workdays に未知の項目", "workdays.holidays", "未知の項目です"), ("holidaySets の要素がリスト", "workdays.holidaySets[0]", "単一の値で指定してください"),
               ("exceptions の要素が単一の値", "workdays.exceptions[0]", "マッピングで指定してください"), ("exceptions の要素の workday が空", "workdays.exceptions[0].workday", "値がありません"), ("exceptions の要素に workday がない", "workdays.exceptions[0].workday", "必須項目がありません")]),
 ("months", [("months が単一の値", "months", "マッピングで指定してください"), ("months.rules の要素が単一の値", "months.rules[0]", "マッピングで指定してください"),
             ("months.rules の要素に closing がない", "months.rules[0].closing", "必須項目がありません"), ("months.rules の from が年月でない（2025/04）", "months.rules[1].from", "年月は 2025-04 の形式"),
             ("closing が単一の値", "months.rules[1].closing", "マッピングで指定してください"), ("closing.day が空", "months.rules[1].closing.day", "値がありません"),
             ("closing.adjust が空", "months.rules[0].closing.adjust", "値がありません"), ("months.exceptions の要素に closing がない", "months.exceptions[0].closing", "必須項目がありません")]),
 ("years", [("years がリスト", "years", "マッピングで指定してください"), ("years.rules の要素に startMonth がない", "years.rules[0].startMonth", "必須項目がありません"),
            ("years.rules の from が年でない（2025年）", "years.rules[1].from", "年は 2025 の形式"), ("years.rules の from が空", "years.rules[1].from", "値がありません"),
            ("startMonth が数字でない（four）", "years.rules[0].startMonth", "1〜12")]),
]
HS = [("文書が空", "", "定義が空です"), ("文書がリスト", "", "マッピングで指定してください"), ("dates が単一の値", "dates", "リストで指定してください"),
      ("dates の要素が単一の値", "dates[0]", "マッピングで指定してください"), ("name がリスト", "dates[0].name", "単一の値で指定してください"),
      ("dates の要素に未知の項目", "dates[0].kind", "未知の項目です"), ("id がファイル名と違う", "id", "ファイル名と一致しません")]

rows = [
 ("IN-1", "正しい定義"),
 ("IN-1.1", "全項目を使ったカレンダー定義・休日セット（期待する id を照合）"),
 ("IN-1.2", "期待する id を指定しない（null）"),
 ("IN-2", "カレンダー定義の構造の誤り"),
]
cols = [
 ("C01", "`正しい定義を解析できる`", ["IN-1.1", "OU-2.1"]),
 ("C02", "`期待するidを指定しなければ照合しない`", ["IN-1.2", "OU-2.1", "OU-2.2"]),
]
n = 2
for i, (grp, cases) in enumerate(CAL, 1):
    rows.append((f"IN-2.{i}", grp))
    for j, (label, item, msg) in enumerate(cases, 1):
        rid = f"IN-2.{i}.{j}"
        rows.append((rid, label))
        n += 1
        cols.append((f"C{n:02d}", f"`カレンダーの構造の誤り`（{label.split('（')[0]}）— 項目 `{item or '（文書全体）'}`、「{msg}」",
                     [rid, "OU-1.1", "OU-1.2", "OU-1.3", "OU-1.4"]))
rows.append(("IN-3", "休日セットの構造の誤り"))
for j, (label, item, msg) in enumerate(HS, 1):
    rid = f"IN-3.{j}"
    rows.append((rid, label))
    n += 1
    cols.append((f"C{n:02d}", f"`休日セットの構造の誤り`（{label}）— 項目 `{item or '（文書全体）'}`、「{msg}」",
                 [rid, "OU-1.1", "OU-1.2", "OU-1.3", "OU-1.4"]))
rows += [
 ("IN-4", "YamlCalendarSource"),
 ("IN-4.1", "calendars に隠しファイル・別の拡張子のファイル・.yml という名前のディレクトリがある"),
 ("IN-4.2", "休日セットの内容を変える"),
 ("IN-4.3", "休日セットのファイルを追加する"),
 ("OU-1", "誤りの報告"),
 ("OU-1.1", "CalendarDefinitionException（エラーはちょうど 1 件）"),
 ("OU-1.2", "出所がファイル名"),
 ("OU-1.3", "項目パスが期待どおり（文書全体なら空）"),
 ("OU-1.4", "メッセージが期待どおり"),
 ("OU-2", "解析結果"),
 ("OU-2.1", "定義のモデルが得られる（規則の件数・休日の名称など）"),
 ("OU-2.2", "出所は指定した値（例: db:calendar/1）のまま"),
 ("OU-3", "供給元"),
 ("OU-3.1", "定義ファイル以外を読み飛ばし、定義だけを返す"),
 ("OU-3.2", "同じ内容なら版の値（fingerprint）は同じ"),
 ("OU-3.3", "内容の変更・ファイルの追加で版の値が変わる"),
]
n += 1
cols.append((f"C{n:02d}", "`定義ファイル以外は読み飛ばす`", ["IN-4.1", "OU-3.1"]))
n += 1
cols.append((f"C{n:02d}", "`版の値は内容が変わると変わる`", ["IN-4.2", "IN-4.3", "OU-3.2", "OU-3.3"]))

memo = [
 "`カレンダーの構造の誤り`・`休日セットの構造の誤り` は `@ParameterizedTest` で、引数の 1 件を 1 列とした。各列は「エラーがちょうど 1 件で、出所・項目・メッセージが期待どおり」をまとめて確かめる。",
 "C20（exceptions の要素の workday が空）はミューテーションテスト（PIT）で生き残った変更から追加した。",
 "このテストの追加で、2 つの不具合が見つかり修正した。(1) 空のファイルで SnakeYAML の NullPointerException がそのまま送出されていた（C03）。(2) 空の値（`id:`）が項目ごとの「値がありません」にならず、文書全体の解析エラーになっていた（C07）。原因はどちらも FailsafeSchema に null の構築方法がないことで、null の構築方法を登録して修正した。",
 "あわせて、`parseCalendar` / `parseHolidaySet` の `expectedId` が Javadoc では null 可なのに `@Nullable` が付いていなかったのを、C02 の追加時に NullAway が検出し修正した。",
 "未網羅：項目名が文字列でないマッピング（FailsafeSchema と非スカラーのキーの禁止により、通常は解析エラーになるため到達しない）、ファイルの読み込みの I/O 例外。",
 "値の書式の誤り（日付・曜日・真偽値など）と意味の検証は DefinitionValidationTest が担当する。",
]
spec = [
 "対象: `YamlDefinitionParser`（YAML の構造と値の解釈）と `YamlCalendarSource`（ファイルの選択と版の値）。",
 "解析器を直接呼び、正しい定義の一部を書き換えた YAML を渡す。",
]
write("YamlDefinitionParserTest.md", emit("YAML の解析（YamlDefinitionParserTest）", "cherry.bizcal.YamlDefinitionParserTest", spec, rows, cols, memo))
