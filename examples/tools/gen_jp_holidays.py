"""日本の国民の祝日・休日の休日セット（jp-national.yml）を生成する。

「国民の祝日に関する法律」（祝日法）の規則で計算する。

- 固定日の祝日、ハッピーマンデー（第 n 月曜日）
- 春分の日・秋分の日：天文計算に基づく近似式（1980〜2099 年で有効）。
  正式には前年 2 月の官報で公示されるため、公示前の年は予測値。
- 振替休日：祝日が日曜日に当たるときは、その後の最初の祝日でない日
- 国民の休日：前日と翌日が祝日である祝日でない日（日曜日を除く）
- 2020 年・2021 年の東京オリンピック・パラリンピック特措法による移動

使い方: python3 examples/tools/gen_jp_holidays.py 2020 2050 > examples/bizcal/holiday-sets/jp-national.yml
"""
import sys
from datetime import date, timedelta


def nth_monday(year, month, n):
    d = date(year, month, 1)
    d += timedelta(days=(7 - d.weekday()) % 7)  # 最初の月曜日
    return d + timedelta(weeks=n - 1)


def vernal_equinox(year):
    return date(year, 3, int(20.8431 + 0.242194 * (year - 1980)) - (year - 1980) // 4)


def autumnal_equinox(year):
    return date(year, 9, int(23.2488 + 0.242194 * (year - 1980)) - (year - 1980) // 4)


def national_holidays(year):
    """国民の祝日（振替休日・国民の休日を除く）。2020 年以降の規則。"""
    if year < 2020:
        raise ValueError("2020 年以降だけに対応しています")
    h = {
        date(year, 1, 1): "元日",
        nth_monday(year, 1, 2): "成人の日",
        date(year, 2, 11): "建国記念の日",
        date(year, 2, 23): "天皇誕生日",
        vernal_equinox(year): "春分の日",
        date(year, 4, 29): "昭和の日",
        date(year, 5, 3): "憲法記念日",
        date(year, 5, 4): "みどりの日",
        date(year, 5, 5): "こどもの日",
        nth_monday(year, 9, 3): "敬老の日",
        autumnal_equinox(year): "秋分の日",
        date(year, 11, 3): "文化の日",
        date(year, 11, 23): "勤労感謝の日",
    }
    if year == 2020:      # 東京オリンピック・パラリンピック特措法
        h[date(2020, 7, 23)] = "海の日"
        h[date(2020, 7, 24)] = "スポーツの日"
        h[date(2020, 8, 10)] = "山の日"
    elif year == 2021:
        h[date(2021, 7, 22)] = "海の日"
        h[date(2021, 7, 23)] = "スポーツの日"
        h[date(2021, 8, 8)] = "山の日"
    else:
        h[nth_monday(year, 7, 3)] = "海の日"
        h[date(year, 8, 11)] = "山の日"
        h[nth_monday(year, 10, 2)] = "スポーツの日"
    return h


def holidays(year):
    """振替休日・国民の休日を含む休日。"""
    h = national_holidays(year)
    result = dict(h)
    # 振替休日
    for d in sorted(h):
        if d.weekday() == 6:
            s = d + timedelta(days=1)
            while s in result:
                s += timedelta(days=1)
            result[s] = "振替休日"
    # 国民の休日（前日と翌日が国民の祝日）
    for d in sorted(h):
        mid = d + timedelta(days=1)
        if mid not in result and (d + timedelta(days=2)) in h and mid.weekday() != 6:
            result[mid] = "国民の休日"
    return result


def main():
    first, last = int(sys.argv[1]), int(sys.argv[2])
    print("# 日本の国民の祝日・休日（振替休日・国民の休日を含む）")
    print(f"# examples/tools/gen_jp_holidays.py {first} {last} で生成。手で編集しないこと。")
    print("# 春分の日・秋分の日は近似式による。官報で公示される前の年は予測値なので、公示後に確認すること。")
    print("# 祝日法が改正された場合は、生成スクリプトを直して再生成すること。")
    print("id: jp-national")
    print(f"coverage: {{from: {first}-01-01, to: {last}-12-31}}")
    print("dates:")
    for year in range(first, last + 1):
        for d, name in sorted(holidays(year).items()):
            print(f"  - {{date: {d.isoformat()}, name: {name}}}")


if __name__ == "__main__":
    main()
