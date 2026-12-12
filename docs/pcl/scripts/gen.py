"""マトリクス型 PCL の Markdown を生成する共通処理。

rows: [(パターンID, 文言)]。ドットの数で階層を表す（IN-1 / IN-1.1 / IN-1.1.1）。
cols: [(列ID, 対応表の説明, [◯を付けるパターンID])]。

検査: ◯は末端行にだけ付ける。◯が1つもない末端行があればエラーにする。
"""
from pathlib import Path

OUT_DIR = Path(__file__).resolve().parent.parent

MARK = "◯"

def depth(pid):
    return pid.count('.')

def label(pid, text):
    d = depth(pid)
    if d == 0:
        return f"**[{text}]**"
    return ("&nbsp;" * (d - 1) * 2) + "└ " + text

def emit(title, target, spec, rows, cols, memo):
    out = [f"# PCL: {title}", "", f"- 対象テスト: `{target}`", f"- モード: JUNIT_TO_MATRIX（全列）", ""]
    if spec:
        out += ["## 対象クラス・仕様メモ", ""] + [f"- {s}" for s in spec] + [""]
    ids = {r[0] for r in rows}
    leaves = {r[0] for r in rows if not any(o[0].startswith(r[0] + ".") for o in rows)}
    for c in cols:
        for i in c[2]:
            if i not in ids:
                raise SystemExit(f"{title}: {c[0]} unknown row {i}")
            if i not in leaves:
                raise SystemExit(f"{title}: {c[0]} marks non-leaf {i}")
    out += ["## 1. マトリクス型PCL", ""]
    out.append("| 区分 | パターンID | 条件(IN) / 確認事項(OU) | " + " | ".join(c[0] for c in cols) + " |")
    out.append("| :--- | :--- | :--- | " + " | ".join(":---:" for _ in cols) + " |")
    for pid, text in rows:
        kind = pid.split('-')[0]
        cells = [MARK if pid in c[2] else " " for c in cols]
        out.append(f"| {kind} | {pid} | {label(pid, text)} | " + " | ".join(cells) + " |")
    # 未使用のリーフ行
    used = {i for c in cols for i in c[2]}
    unused = [r for r in rows if r[0] in leaves and r[0] not in used]
    if unused:
        raise SystemExit(f"{title}: unused leaves {unused}")
    out += ["", "## 2. 列（チェック項目）とJUnitテストの対応表", ""]
    out += [f"- {c[0]}: {c[1]}" for c in cols]
    out += ["", "## 3. 変換メモ・抜け漏れ/要確認事項", ""] + [f"- {m}" for m in memo] + [""]
    return "\n".join(out)


def write(filename, content):
    """docs/pcl/ に書き出す。"""
    (OUT_DIR / filename).write_text(content, encoding="utf-8")
    print(f"wrote {OUT_DIR / filename}")
