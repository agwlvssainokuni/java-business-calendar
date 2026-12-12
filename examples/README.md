# カレンダー定義の例

日本の会社でよく使う形のカレンダー定義です。そのまま使うことも、写して自社用に直すこともできます。
`ExamplesTest` が、この定義が読み込めることと代表的な日付の答えを確かめています。

```
examples/bizcal/
  calendars/
    jp-standard.yml      … 事務部門の標準（clock、月末締め、4 月始まり）
    jp-batch-20th.yml    … 日替わりバッチ（managed、20 日締め・前営業日補正、4 月始まり）
  holiday-sets/
    jp-national.yml      … 日本の国民の祝日・休日（2020〜2050 年）
    jp-year-end.yml      … 年末年始休暇（12/29〜1/3、2020〜2050 年）
```

```java
DefaultBizcal bizcal = DefaultBizcal.builder()
        .source(new YamlCalendarSource(Path.of("examples/bizcal")))
        .defaultCalendar("jp-standard")
        .businessDateStore(store)   // jp-batch-20th は managed のため必要
        .build();
```

定義の中身は、業務年 1 年分の表で確かめられます（[ユーザーガイド 13.1](../docs/user-guide.md#131-定義を可視化して確かめる)）。

```
./gradlew visualize --args="--calendar jp-batch-20th --year 2025"
```

出力例：[jp-standard の 2025 年度](visualized/jp-standard-2025.md)、[jp-batch-20th の 2025 年度](visualized/jp-batch-20th-2025.md)

## カレンダー

| id | 業務日付 | 休業日 | 業務年月 | 業務年 | 有効範囲 |
| --- | --- | --- | --- | --- | --- |
| `jp-standard` | clock（0 時に日替わり） | 土日・祝日・年末年始 | 月末締め | 4 月始まり | 2020-01-01〜2050-12-31 |
| `jp-batch-20th` | managed（日替わり処理が設定） | 土日・祝日・年末年始 | 20 日締め（休業日なら前営業日） | 4 月始まり | 2020-01-01〜2050-12-20 |

`jp-batch-20th` の有効範囲の末日が 2050-12-20 なのは、2051-01 の締め日が休日セットの有効範囲の外の
営業日に依存するためです（[ユーザーガイド 5.5](../docs/user-guide.md#55-有効範囲の決め方)）。

## 休日セット

### jp-national（日本の国民の祝日・休日）

`tools/gen_jp_holidays.py` で、「国民の祝日に関する法律」の規則から生成しています。手で編集せず、
スクリプトを直して再生成してください。

```
python3 examples/tools/gen_jp_holidays.py 2020 2050 > examples/bizcal/holiday-sets/jp-national.yml
```

- 振替休日（祝日が日曜日のとき、その後の最初の祝日でない日）と、国民の休日（前日と翌日が祝日の日）を含みます。
- 2020 年・2021 年の東京オリンピック・パラリンピック特措法による海の日・スポーツの日・山の日の移動を反映しています。
- 2020〜2027 年は、内閣府が公表している「国民の祝日」の CSV と日付・名称が一致することを確認しています
  （CSV では振替休日と国民の休日の名称が「休日」）。

**注意**

- 春分の日・秋分の日は近似式で計算しています。正式には前年 2 月の官報で公示されるため、2028 年以降は予測値です。
  公示されたら値を確認してください。
- 祝日法の改正（祝日の新設・移動）や、特別な法律による臨時の休日（2019 年の即位の日など）は、
  将来分を予測できません。決まったらスクリプトに反映して再生成してください。
- 2019 年以前には対応していません（祝日の規則が異なるため）。

### jp-year-end（年末年始休暇）

12/29〜12/31 と 1/2・1/3 です（1/1 は国民の祝日）。会社ごとに異なる休業日（夏季休業、創立記念日など）は、
同じ形の休日セットを別に作り、カレンダーの `holidaySets` に加えてください。
