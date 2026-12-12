from gen import emit, write

# (API, [(バリエーション, 問い合わせのラベル, 日付省略版か)])
APIS = [
 ("today", [("引数なし", "today()", False)]),
 ("now", [("引数なし", "now()", False)]),
 ("yearMonth", [("日付を省略", "yearMonth()", True), ("日付を指定（2024-06-25）", "yearMonth(date)", False)]),
 ("firstDayOfYearMonth", [("日付を省略", "firstDayOfYearMonth()", True), ("日付を指定（2024-06-25）", "firstDayOfYearMonth(date)", False), ("業務年月を指定（2024-06）", "firstDayOfYearMonth(yearMonth)", False)]),
 ("lastDayOfYearMonth", [("日付を省略", "lastDayOfYearMonth()", True), ("日付を指定（2024-06-25）", "lastDayOfYearMonth(date)", False), ("業務年月を指定（2024-06）", "lastDayOfYearMonth(yearMonth)", False)]),
 ("year", [("日付を省略", "year()", True), ("日付を指定（2024-05-10）", "year(date)", False)]),
 ("firstDayOfYear", [("日付を省略", "firstDayOfYear()", True), ("日付を指定（2024-05-10）", "firstDayOfYear(date)", False), ("業務年を指定（2024）", "firstDayOfYear(year)", False)]),
 ("lastDayOfYear", [("日付を省略", "lastDayOfYear()", True), ("日付を指定（2024-05-10）", "lastDayOfYear(date)", False), ("業務年を指定（2024）", "lastDayOfYear(year)", False)]),
 ("isWorkday", [("日付を省略", "isWorkday()", True), ("日付を指定（2024-06-16 日）", "isWorkday(date)", False)]),
 ("adjust", [("日付を省略、FOLLOWING", "adjust(method)", True), ("日付を指定（2024-06-14 金）、FOLLOWING", "adjust(date, method)", False)]),
 ("getNumberOfWorkday", [("起点日を省略（終点 2024-06-30）", "getNumberOfWorkday(to)", True), ("起点日・終点日を指定（2024-06-10〜06-15）", "getNumberOfWorkday(from, to)", False)]),
 ("getNextWorkday", [("起点日を省略、n=2", "getNextWorkday(n)", True), ("起点日を指定（2024-06-14）、n=1", "getNextWorkday(from, n)", False)]),
 ("getPreviousWorkday", [("起点日を省略、n=1", "getPreviousWorkday(n)", True), ("起点日を指定（2024-06-15）、n=1", "getPreviousWorkday(from, n)", False)]),
]
EXPECTED = [
 ("today()", "2024-06-12", "2024-06-22"), ("now()", "2024-06-12T12:00", "2024-06-22T12:00"),
 ("yearMonth()", "2024-06", "2024-07"), ("firstDayOfYearMonth(yearMonth)", "2024-06-01", "2024-05-21"),
 ("lastDayOfYearMonth(date)", "2024-06-30", "2024-07-20"), ("year()", "2024", "2023"),
 ("firstDayOfYear(year)", "2024-04-01", "2024-09-21"), ("lastDayOfYear(year)", "2025-03-31", "2025-09-20"),
 ("isWorkday(date)", "false", "true"), ("adjust(method)", "2024-06-12", "2024-06-23"),
 ("getNumberOfWorkday(from, to)", "5", "4"), ("getNumberOfWorkday(to)", "13", "6"),
 ("getNextWorkday(n)", "2024-06-13", "2024-06-24"), ("getPreviousWorkday(from, n)", "2024-06-14", "2024-06-13"),
]

rows = [
 ("IN-1", "インスタンス（同じ定義から2つ構築）"),
 ("IN-1.1", "標準カレンダーを alpha にしたインスタンス"),
 ("IN-1.2", "標準カレンダーを beta にしたインスタンス"),
 ("IN-2", "問い合わせ（名前なし版・名前あり版の組）"),
]
ids = {}
for i, (api, variants) in enumerate(APIS, 1):
    rows.append((f"IN-2.{i}", api))
    for j, (v, label, _) in enumerate(variants, 1):
        rid = f"IN-2.{i}.{j}"
        rows.append((rid, v))
        ids[label] = rid
rows += [
 ("OU-1", "振り分け"),
 ("OU-1.1", "alpha と beta で結果が異なる（振り分けの誤りを検出できる前提）"),
 ("OU-1.2", "名前あり版は、標準カレンダーに関係なく指定したカレンダーで計算する"),
 ("OU-1.3", "名前なし版は、標準カレンダーで計算する"),
 ("OU-1.4", "日付を省略した版は、そのカレンダーの業務日付を指定した版と同じ結果"),
 ("OU-2", "期待値"),
 ("OU-2.1", "alpha・beta それぞれの結果が手計算の値と一致する"),
]
cols = []
n = 0
for api, variants in APIS:
    for v, label, omitted in variants:
        n += 1
        marks = ["IN-1.1", "IN-1.2", ids[label], "OU-1.1", "OU-1.2", "OU-1.3"] + (["OU-1.4"] if omitted else [])
        cols.append((f"C{n:02d}", f"`オーバーロードの振り分け`（{label}）", marks))
for label, a, b in EXPECTED:
    n += 1
    cols.append((f"C{n:02d}", f"`期待値`（{label}）— alpha {a}、beta {b}", ["IN-1.1", ids[label], "OU-2.1"]))

memo = [
 "`オーバーロードの振り分け` は `@TestFactory` で問い合わせの種類ごとに 28 件の動的テストを作る。1 件で名前なし版・名前あり版の組（計 56 メソッド）を確かめるため、PCL でも 1 件を 1 列とした（C01〜C28）。",
 "2 つのカレンダーは、すべての問い合わせで結果が異なるように作った（業務日付の方式・業務日付・営業曜日・締め日・開始月をすべて変えている）。OU-1.1 が成り立たないと他の確認が無意味になるため、毎回確かめる。",
 "`期待値`（C29〜C42）は、振り分けの確認とは別に、代表的な問い合わせの値が手計算と一致することを確かめる。期待値の確認は名前あり版で行う（振り分けは C01〜C28 で確認済み）。",
 "名前あり版の 1 つを誤って標準カレンダーで計算するように壊すと、該当する列（振り分けと期待値）が失敗することを確認した。",
 "期待値の列は IN-1.1（標準 alpha のインスタンス）だけを使う。",
]
spec = [
 "対象: `DefaultBizcal` の 56 個の問い合わせメソッド（名前あり・なし、日付の省略・指定のすべての組み合わせ）が、正しいカレンダーと業務日付で計算すること。",
 "alpha: clock 方式（業務日付 2024-06-12 水）、月〜金営業、月末締め、4月開始。beta: managed 方式（業務日付 2024-06-22 土）、日〜木営業、20日締め、10月開始。休日セットはどちらも参照しない。",
]
write("OverloadTest.md", emit("オーバーロードの振り分け（OverloadTest）", "cherry.bizcal.OverloadTest", spec, rows, cols, memo))
