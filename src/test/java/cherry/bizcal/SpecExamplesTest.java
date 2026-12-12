/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cherry.bizcal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.bizcal.engine.DefaultBizcal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 仕様書に書かれた例をそのまま確かめる。 */
class SpecExamplesTest {

    @TempDir
    Path dir;

    private DefaultBizcal bizcal(String months, String years) {
        YamlFixture f = new YamlFixture(dir)
                .holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .calendar("test", YamlFixture.calendar("test", months, years));
        return DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build();
    }

    private static final String START_APRIL = "rules:\n  - {startMonth: 4}";

    @Test
    void 締め日20日() {
        var b = bizcal("rules:\n  - {closing: {day: 20}}", START_APRIL);
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-04-21");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-20");
        assertThat(b.yearMonth(LocalDate.of(2024, 4, 21))).isEqualTo(YearMonth.of(2024, 5));
        assertThat(b.yearMonth(LocalDate.of(2024, 4, 20))).isEqualTo(YearMonth.of(2024, 4));
    }

    @Test
    void 月末締め() {
        var b = bizcal("rules:\n  - {closing: {day: end}}", START_APRIL);
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-01");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-31");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 2))).isEqualTo("2024-02-29");
    }

    @Test
    void 締め日25日_前営業日補正() {
        var b = bizcal("rules:\n  - {closing: {day: 25, adjust: preceding}}", START_APRIL);
        // 2024/5/25 は土曜
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-04-26");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-24");
    }

    @Test
    void 締め日31日は月の日数を超えると末日() {
        var b = bizcal("rules:\n  - {closing: {day: 31}}", START_APRIL);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 4))).isEqualTo("2024-04-30");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2023, 2))).isEqualTo("2023-02-28");
    }

    @Test
    void 規則の切り替え() {
        var b = bizcal("""
                rules:
                  - {closing: {day: 20}}
                  - {from: 2025-04, closing: {day: end}}
                """, START_APRIL);
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2025, 3))).isEqualTo("2025-02-21");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2025, 3))).isEqualTo("2025-03-20");
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2025, 4))).isEqualTo("2025-03-21");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2025, 4))).isEqualTo("2025-04-30");
    }

    @Test
    void 締め日の例外() {
        var b = bizcal("""
                rules:
                  - {closing: {day: 20}}
                exceptions:
                  - {month: 2024-12, closing: 2024-12-15}
                """, START_APRIL);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 12))).isEqualTo("2024-12-15");
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2025, 1))).isEqualTo("2024-12-16");
        assertThat(b.yearMonth(LocalDate.of(2024, 12, 18))).isEqualTo(YearMonth.of(2025, 1));
    }

    @Test
    void 業務年_4月開始() {
        var b = bizcal("rules:\n  - {closing: {day: 20}}", START_APRIL);
        assertThat(b.firstDayOfYear(Year.of(2024))).isEqualTo("2024-03-21");
        assertThat(b.lastDayOfYear(Year.of(2024))).isEqualTo("2025-03-20");
        assertThat(b.year(LocalDate.of(2025, 3, 20))).isEqualTo(Year.of(2024));
        assertThat(b.year(LocalDate.of(2025, 3, 21))).isEqualTo(Year.of(2025));
        assertThat(b.year(LocalDate.of(2024, 3, 20))).isEqualTo(Year.of(2023));
        assertThat(b.firstDayOfYear(LocalDate.of(2024, 12, 1))).isEqualTo("2024-03-21");
    }

    @Test
    void 業務年_開始月の切り替え() {
        var b = bizcal("rules:\n  - {closing: {day: 20}}", """
                rules:
                  - {startMonth: 4}
                  - {from: 2025, startMonth: 1}
                """);
        // 2024年度は 2024-04〜2024-12 の9か月
        assertThat(b.firstDayOfYear(Year.of(2024))).isEqualTo("2024-03-21");
        assertThat(b.lastDayOfYear(Year.of(2024))).isEqualTo("2024-12-20");
        assertThat(b.firstDayOfYear(Year.of(2025))).isEqualTo("2024-12-21");
        assertThat(b.year(LocalDate.of(2024, 12, 21))).isEqualTo(Year.of(2025));
    }

    @Test
    void 営業日数と前後の営業日() {
        var b = bizcal("rules:\n  - {closing: {day: end}}", START_APRIL);
        LocalDate thu = LocalDate.of(2024, 5, 2); // 木曜。5/3〜5/6 は祝日・土日・振替休日
        assertThat(b.isWorkday(thu)).isTrue();
        assertThat(b.isWorkday(LocalDate.of(2024, 5, 3))).isFalse();
        assertThat(b.isWorkday(LocalDate.of(2024, 5, 4))).isFalse();

        // 起点が営業日なら n=1 は自分自身、翌営業日は n=2
        assertThat(b.getNextWorkday(thu, 1)).isEqualTo(thu);
        assertThat(b.getNextWorkday(thu, 2)).isEqualTo("2024-05-07");
        assertThat(b.getPreviousWorkday(LocalDate.of(2024, 5, 7), 2)).isEqualTo(thu);
        // 起点が休業日なら n=1 で翌営業日・前営業日
        assertThat(b.getNextWorkday(LocalDate.of(2024, 5, 4), 1)).isEqualTo("2024-05-07");
        assertThat(b.getPreviousWorkday(LocalDate.of(2024, 5, 4), 1)).isEqualTo(thu);

        assertThat(b.getNumberOfWorkday(LocalDate.of(2024, 5, 1), LocalDate.of(2024, 5, 31))).isEqualTo(21);
        assertThat(b.getNumberOfWorkday(thu, thu)).isEqualTo(1);
        assertThat(b.getNumberOfWorkday(LocalDate.of(2024, 5, 4), LocalDate.of(2024, 5, 4))).isZero();
        assertThat(b.getNumberOfWorkday(LocalDate.of(2024, 5, 31), LocalDate.of(2024, 5, 1))).isZero();

        assertThat(b.adjust(LocalDate.of(2024, 5, 4), AdjustMethod.NONE)).isEqualTo("2024-05-04");
        assertThat(b.adjust(LocalDate.of(2024, 5, 4), AdjustMethod.FOLLOWING)).isEqualTo("2024-05-07");
        assertThat(b.adjust(LocalDate.of(2024, 5, 4), AdjustMethod.PRECEDING)).isEqualTo(thu);
        assertThat(b.adjust(thu, AdjustMethod.FOLLOWING)).isEqualTo(thu);
    }

    @Test
    void 営業日の判定の優先順位() {
        YamlFixture f = new YamlFixture(dir)
                .holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .holidaySet("company", """
                        id: company
                        coverage: {from: 2022-01-01, to: 2027-12-31}
                        dates:
                          - {date: 2024-08-13}
                          - {date: 2024-08-14}
                        """)
                .calendar("test", """
                        id: test
                        timezone: Asia/Tokyo
                        coverage: {from: 2023-01-01, to: 2025-12-31}
                        businessDate: {source: clock}
                        workdays:
                          weekdays: [MON, TUE, WED, THU, FRI]
                          holidaySets: [jp-national, company]
                          exceptions:
                            - {date: 2024-01-01, workday: true}   # 祝日だが営業
                            - {date: 2024-08-14, workday: true}   # 全社休日だが営業
                            - {date: 2024-12-28, workday: true}   # 土曜だが営業
                            - {date: 2024-08-15, workday: false}  # 平日だが休業
                        months:
                          rules: [{closing: {day: end}}]
                        years:
                          rules: [{startMonth: 4}]
                        """);
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build();
        assertThat(b.isWorkday(LocalDate.of(2024, 1, 1))).isTrue();
        assertThat(b.isWorkday(LocalDate.of(2024, 1, 8))).isFalse();   // 祝日
        assertThat(b.isWorkday(LocalDate.of(2024, 8, 13))).isFalse();  // 全社休日
        assertThat(b.isWorkday(LocalDate.of(2024, 8, 14))).isTrue();
        assertThat(b.isWorkday(LocalDate.of(2024, 8, 15))).isFalse();
        assertThat(b.isWorkday(LocalDate.of(2024, 8, 16))).isTrue();
        assertThat(b.isWorkday(LocalDate.of(2024, 12, 28))).isTrue();
        assertThat(b.isWorkday(LocalDate.of(2024, 12, 29))).isFalse();
    }

    @Test
    void 仕様書のカレンダー定義の例を読み込める() {
        YamlFixture f = new YamlFixture(dir)
                .holidaySet("jp-national", """
                        id: jp-national
                        coverage: {from: 2020-01-01, to: 2027-12-31}
                        dates:
                          - {date: 2025-01-01, name: 元日}
                          - {date: 2025-01-13, name: 成人の日}
                        """)
                .holidaySet("company-common", """
                        id: company-common
                        coverage: {from: 2020-01-01, to: 2027-12-31}
                        dates: []
                        """)
                .calendar("tokyo-head", """
                        id: tokyo-head
                        timezone: Asia/Tokyo
                        coverage: {from: 2020-01-01, to: 2027-12-31}

                        businessDate:
                          source: clock            # clock | managed
                          dayStart: "05:00"        # clock の場合のみ。既定値 00:00

                        workdays:
                          weekdays: [MON, TUE, WED, THU, FRI]
                          holidaySets: [jp-national, company-common]
                          exceptions:
                            - {date: 2024-12-28, workday: true}
                            - {date: 2025-08-13, workday: false}

                        months:
                          rules:
                            - {closing: {day: 20}}                                   # 先頭は適用開始なし
                            - {from: 2025-04, closing: {day: end, adjust: preceding}}
                          exceptions:
                            - {month: 2024-12, closing: 2024-12-15}

                        years:
                          rules:
                            - {startMonth: 4}
                        """);
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("tokyo-head").build();
        assertThat(b.yearMonth("tokyo-head", LocalDate.of(2024, 12, 16))).isEqualTo(YearMonth.of(2025, 1));
        // 2025/5/31 は土曜なので前営業日 5/30 が締め日
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2025, 5))).isEqualTo("2025-05-30");
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2025, 4))).isEqualTo("2025-03-21");
        // 有効範囲の先頭の業務年月の初日は範囲外
        assertThatThrownBy(() -> b.firstDayOfYearMonth(YearMonth.of(2020, 1)))
                .isInstanceOf(OutOfCoverageException.class);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2020, 1))).isEqualTo("2020-01-20");
    }

    @Test
    void 月末締め_翌営業日補正() {
        var b = bizcal("rules:\n  - {closing: {day: end, adjust: following}}", START_APRIL);
        // 2024/8/31 は土曜なので翌営業日 9/2 が締め日
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 8))).isEqualTo("2024-09-02");
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2024, 9))).isEqualTo("2024-09-03");
        assertThat(b.yearMonth(LocalDate.of(2024, 9, 2))).isEqualTo(YearMonth.of(2024, 8));
    }

    @Test
    void 月末締め_前営業日補正_月末が祝日() {
        var b = bizcal("rules:\n  - {closing: {day: end, adjust: preceding}}", START_APRIL);
        // 2024/12/31（火）は試験用の休日なので、前営業日 12/30（月）が締め日
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 12))).isEqualTo("2024-12-30");
        assertThat(b.firstDayOfYearMonth(YearMonth.of(2025, 1))).isEqualTo("2024-12-31");
    }

    @Test
    void 日付を指定した業務年月と業務年の初日と末日() {
        var b = bizcal("rules:\n  - {closing: {day: 20}}", START_APRIL);
        LocalDate d = LocalDate.of(2024, 5, 10);
        assertThat(b.firstDayOfYearMonth(d)).isEqualTo("2024-04-21");
        assertThat(b.lastDayOfYearMonth(d)).isEqualTo("2024-05-20");
        assertThat(b.lastDayOfYear(d)).isEqualTo("2025-03-20");
    }

    @Test
    void 複数のカレンダーが休日セットを共有する() {
        YamlFixture f = new YamlFixture(dir)
                .holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .holidaySet("osaka-local", """
                        id: osaka-local
                        coverage: {from: 2022-01-01, to: 2027-12-31}
                        dates: [{date: 2024-05-07, name: 拠点休日}]
                        """)
                .calendar("tokyo", YamlFixture.calendar("tokyo", "rules: [{closing: {day: end}}]", START_APRIL))
                .calendar("osaka", """
                        id: osaka
                        timezone: Asia/Tokyo
                        coverage: {from: 2022-01-01, to: 2027-12-31}
                        businessDate: {source: clock}
                        workdays:
                          weekdays: [MON, TUE, WED, THU, FRI, SAT]
                          holidaySets: [jp-national, osaka-local]
                        months:
                          rules: [{closing: {day: 20}}]
                        years:
                          rules: [{startMonth: 1}]
                        """);
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("tokyo").build();

        // 共有する国の祝日は両方で休業
        assertThat(b.isWorkday("tokyo", LocalDate.of(2024, 5, 3))).isFalse();
        assertThat(b.isWorkday("osaka", LocalDate.of(2024, 5, 3))).isFalse();
        // 拠点固有の休日は参照するカレンダーだけで休業
        assertThat(b.isWorkday("tokyo", LocalDate.of(2024, 5, 7))).isTrue();
        assertThat(b.isWorkday("osaka", LocalDate.of(2024, 5, 7))).isFalse();
        // 営業曜日の違い（2024/5/11 は土曜）
        assertThat(b.isWorkday("tokyo", LocalDate.of(2024, 5, 11))).isFalse();
        assertThat(b.isWorkday("osaka", LocalDate.of(2024, 5, 11))).isTrue();
        assertThat(b.getNextWorkday("osaka", LocalDate.of(2024, 5, 3), 1)).isEqualTo("2024-05-04");
        assertThat(b.getNextWorkday("tokyo", LocalDate.of(2024, 5, 3), 1)).isEqualTo("2024-05-07");
        // 業務年月・業務年の違い
        assertThat(b.yearMonth("osaka", LocalDate.of(2024, 5, 25))).isEqualTo(YearMonth.of(2024, 6));
        assertThat(b.yearMonth("tokyo", LocalDate.of(2024, 5, 25))).isEqualTo(YearMonth.of(2024, 5));
        assertThat(b.year("osaka", LocalDate.of(2024, 3, 1))).isEqualTo(Year.of(2024));
        assertThat(b.year("tokyo", LocalDate.of(2024, 3, 1))).isEqualTo(Year.of(2023));
        // 名前を省略すると標準カレンダー（tokyo）
        assertThat(b.isWorkday(LocalDate.of(2024, 5, 11))).isFalse();
        assertThat(b.yearMonth(LocalDate.of(2024, 5, 25))).isEqualTo(YearMonth.of(2024, 5));
    }
}
