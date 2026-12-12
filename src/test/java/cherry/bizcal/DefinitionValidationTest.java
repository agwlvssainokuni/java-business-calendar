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
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.yaml.YamlCalendarSource;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 読み込み時の検証。 */
class DefinitionValidationTest {

    @TempDir
    Path dir;

    private static final YamlText VALID = YamlText.of("""
            id: test
            timezone: Asia/Tokyo
            coverage: {from: 2024-01-01, to: 2025-12-31}
            businessDate: {source: clock}
            workdays:
              weekdays: [MON, TUE, WED, THU, FRI]
              holidaySets: [jp-national]
            months:
              rules: [{closing: {day: 20}}]
            years:
              rules: [{startMonth: 4}]
            """);

    private List<DefinitionError> errors(YamlFixture f) {
        CalendarDefinitionException e = catchThrowableOfType(CalendarDefinitionException.class,
                () -> DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build());
        assertThat(e).as("CalendarDefinitionException が送出されること").isNotNull();
        return e.getErrors();
    }

    private YamlFixture fixture(YamlText calendar) {
        return new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar);
    }

    @Test
    void 正しい定義は読み込める() {
        var b = DefaultBizcal.builder().source(fixture(VALID).source()).defaultCalendar("test").build();
        assertThat(b).isNotNull();
    }

    @Test
    void 未知の項目と必須項目() {
        var errors = errors(fixture(VALID.replace("businessDate: {source: clock}", "businessDate: {sauce: clock}")));
        assertThat(errors).extracting(DefinitionError::item)
                .containsExactlyInAnyOrder("businessDate.sauce", "businessDate.source");
        assertThat(errors).allSatisfy(e -> assertThat(e.origin()).isEqualTo("calendars/test.yml"));
    }

    @Test
    void idとファイル名の不一致() {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .calendar("other", VALID);
        assertThat(errors(f)).extracting(DefinitionError::origin, DefinitionError::item)
                .contains(org.assertj.core.groups.Tuple.tuple("calendars/other.yml", "id"));
    }

    @Test
    void 値の書式() {
        var errors = errors(fixture(YamlText.of("""
                id: test
                timezone: Tokyo
                coverage: {from: 2024-1-1, to: 2025-12-31}
                businessDate: {source: clock, dayStart: "5:00"}
                workdays:
                  weekdays: [MON, Tuesday]
                  exceptions:
                    - {date: 2024-02-30, workday: yes}
                months:
                  rules: [{closing: {day: 32, adjust: nearest}}]
                  exceptions:
                    - {month: 2024-13, closing: 2024-12-15}
                years:
                  rules: [{startMonth: 13}]
                """)));
        assertThat(errors).extracting(DefinitionError::item).containsExactlyInAnyOrder(
                "timezone", "coverage.from", "businessDate.dayStart", "workdays.weekdays[1]",
                "workdays.exceptions[0].date", "workdays.exceptions[0].workday",
                "months.rules[0].closing.day", "months.rules[0].closing.adjust",
                "months.exceptions[0].month", "years.rules[0].startMonth");
    }

    @Test
    void 全ファイルのエラーをまとめて報告する() {
        var f = fixture(VALID.replace("timezone: Asia/Tokyo", "timezone: Nowhere/City"))
                .holidaySet("broken", "id: broken\ncoverage: {from: 2024-01-01}\n")
                .calendar("second", VALID.replace("id: test", "id: second").replace("[MON, TUE, WED, THU, FRI]", "[XYZ]"));
        var errors = errors(f);
        assertThat(errors).extracting(DefinitionError::origin).contains(
                "calendars/test.yml", "calendars/second.yml", "holiday-sets/broken.yml");
    }

    @Test
    void 休日セットの参照() {
        var errors = errors(fixture(VALID.replace("[jp-national]", "[jp-national, unknown, jp-national]")));
        assertThat(errors).extracting(DefinitionError::item)
                .containsExactlyInAnyOrder("workdays.holidaySets[1]", "workdays.holidaySets[2]");
    }

    @Test
    void 休日セットの有効範囲がカレンダーを覆わない() {
        var errors = errors(fixture(VALID.replace("to: 2025-12-31", "to: 2031-12-31")));
        assertThat(errors).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("workdays.holidaySets[0]");
            assertThat(e.message()).contains("覆っていません");
        });
    }

    @Test
    void 営業曜日が空() {
        var errors = errors(fixture(VALID.replace("[MON, TUE, WED, THU, FRI]", "[]")));
        assertThat(errors).extracting(DefinitionError::item).containsExactly("workdays.weekdays");
    }

    @Test
    void 同じ日付の例外() {
        var errors = errors(fixture(VALID.replace("holidaySets: [jp-national]", """
                holidaySets: [jp-national]
                  exceptions:
                    - {date: 2024-05-01, workday: true}
                    - {date: 2024-05-01, workday: false}""")));
        assertThat(errors).extracting(DefinitionError::item).containsExactly("workdays.exceptions[1].date");
    }

    @Test
    void 規則のfrom() {
        var errors = errors(fixture(VALID
                .replace("rules: [{closing: {day: 20}}]", """
                        rules:
                            - {from: 2023-01, closing: {day: 20}}
                            - {closing: {day: 20}}
                            - {from: 2025-04, closing: {day: end}}
                            - {from: 2025-04, closing: {day: 25}}""")
                .replace("rules: [{startMonth: 4}]", """
                        rules:
                            - {startMonth: 4}
                            - {from: 2025, startMonth: 1}
                            - {from: 2024, startMonth: 4}""")));
        assertThat(errors).extracting(DefinitionError::item).containsExactlyInAnyOrder(
                "months.rules[0].from", "months.rules[1].from", "months.rules[3].from", "years.rules[2].from");
    }

    @Test
    void 締め日が増加しない() {
        var errors = errors(fixture(VALID.replace("rules: [{closing: {day: 20}}]", """
                rules: [{closing: {day: 20}}]
                  exceptions:
                    - {month: 2024-06, closing: 2024-05-19}""")));
        assertThat(errors).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("months");
            assertThat(e.message()).contains("厳密に増加");
        });
    }

    @Test
    void 同じ年月の締め日の例外() {
        var errors = errors(fixture(VALID.replace("rules: [{closing: {day: 20}}]", """
                rules: [{closing: {day: 20}}]
                  exceptions:
                    - {month: 2024-06, closing: 2024-06-18}
                    - {month: 2024-06, closing: 2024-06-19}""")));
        assertThat(errors).extracting(DefinitionError::item).containsExactly("months.exceptions[1].month");
    }

    @Test
    void 有効範囲外の営業日に依存して締め日が確定しない() {
        // 休日セットの有効範囲がカレンダーと同じで、2026-01 の締め日（1/20 から前営業日補正）が
        // 有効範囲外の営業日に依存する。12/31 は休日なので、締め日の候補が範囲内にかかる。
        var f = new YamlFixture(dir)
                .holidaySet("short", """
                        id: short
                        coverage: {from: 2024-01-01, to: 2025-12-31}
                        dates: [{date: 2025-12-31}]
                        """)
                .calendar("test", VALID.replace("[jp-national]", "[short]")
                        .replace("{day: 20}", "{day: 20, adjust: preceding}"));
        var errors = errors(f);
        assertThat(errors).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("months");
            assertThat(e.message()).contains("2026-01").contains("確定できません");
        });
    }

    @Test
    void 有効範囲外の営業日に依存しても範囲内の答えが変わらなければよい() {
        // 2025-12-31 は営業日なので、2026-01 の締め日は必ず 2025-12-31 以降
        var f = new YamlFixture(dir)
                .holidaySet("short", """
                        id: short
                        coverage: {from: 2024-01-01, to: 2025-12-31}
                        dates: []
                        """)
                .calendar("test", VALID.replace("[jp-national]", "[short]")
                        .replace("{day: 20}", "{day: end, adjust: preceding}"));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build();
        assertThat(b.yearMonth(java.time.LocalDate.of(2024, 1, 1))).isEqualTo(java.time.YearMonth.of(2024, 1));
        // 2023-12 の締め日は範囲外の営業日に依存するので、2024-01 の初日は答えられない
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> b.firstDayOfYearMonth(java.time.YearMonth.of(2024, 1)))
                .isInstanceOf(OutOfCoverageException.class);
    }

    @Test
    void YAMLの暗黙の型に変換しない() {
        // 引用符なしの日付・数値・真偽値も文字列として読み、書式どおりに解釈する
        var f = fixture(VALID.replace("businessDate: {source: clock}", "businessDate: {source: clock, dayStart: 05:00}"));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build();
        assertThat(b).isNotNull();
    }

    @Test
    void managedでdayStartは指定できない() {
        var errors = errors(fixture(VALID.replace("businessDate: {source: clock}",
                "businessDate: {source: managed, dayStart: \"05:00\"}")));
        assertThat(errors).extracting(DefinitionError::item).contains("businessDate.dayStart");
    }

    @Test
    void 標準カレンダーが未定義() {
        var e = catchThrowableOfType(CalendarDefinitionException.class,
                () -> DefaultBizcal.builder().source(fixture(VALID).source()).defaultCalendar("main").build());
        assertThat(e.getErrors()).singleElement().extracting(DefinitionError::item).isEqualTo("defaultCalendar");
    }

    @Test
    void YAMLの構文エラーと重複キー() {
        var errors = errors(fixture(VALID.append("id: again\n")).calendar("bad", "id: [bad\n"));
        assertThat(errors).extracting(DefinitionError::origin)
                .containsExactlyInAnyOrder("calendars/test.yml", "calendars/bad.yml");
    }

    @Test
    void 拡張子yamlはエラー() {
        var f = fixture(VALID).write("calendars/extra.yaml", VALID.text());
        assertThat(errors(f)).extracting(DefinitionError::origin).containsExactly("calendars/extra.yaml");
    }

    @Test
    void 休日セットの値の検証() {
        var f = fixture(VALID)
                .holidaySet("JP", "id: JP\ncoverage: {from: 2024-01-01, to: 2024-12-31}\n")
                .holidaySet("reversed", "id: reversed\ncoverage: {from: 2025-01-01, to: 2024-01-01}\n")
                .holidaySet("dup", """
                        id: dup
                        coverage: {from: 2024-01-01, to: 2024-12-31}
                        dates: [{date: 2024-05-01}, {date: 2024-05-01}]
                        """)
                .holidaySet("outside", """
                        id: outside
                        coverage: {from: 2024-01-01, to: 2024-12-31}
                        dates: [{date: 2025-01-01}]
                        """);
        assertThat(errors(f)).extracting(DefinitionError::origin, DefinitionError::item).containsExactlyInAnyOrder(
                tuple("holiday-sets/JP.yml", "id"),
                tuple("holiday-sets/reversed.yml", "coverage"),
                tuple("holiday-sets/dup.yml", "dates[1].date"),
                tuple("holiday-sets/outside.yml", "dates[0].date"));
    }

    @Test
    void 休日セットの必須項目() {
        var f = fixture(VALID).holidaySet("empty", "dates: []\n");
        assertThat(errors(f)).extracting(DefinitionError::origin, DefinitionError::item).containsExactlyInAnyOrder(
                tuple("holiday-sets/empty.yml", "coverage"),
                tuple("holiday-sets/empty.yml", "id"));
    }

    @Test
    void 有効範囲の前後が逆() {
        var errors = errors(fixture(VALID.replace("from: 2024-01-01, to: 2025-12-31", "from: 2026-01-01, to: 2025-12-31")));
        assertThat(errors).extracting(DefinitionError::item).containsExactly("coverage");
    }

    @Test
    void 有効範囲が長すぎる() {
        var errors = errors(fixture(VALID
                .replace("from: 2024-01-01, to: 2025-12-31", "from: 1000-01-01, to: 2025-12-31")
                .replace("holidaySets: [jp-national]", "holidaySets: []")));
        assertThat(errors).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("coverage");
            assertThat(e.message()).contains("長すぎます");
        });
    }

    @Test
    void calendarsディレクトリがない() {
        CalendarDefinitionException e = catchThrowableOfType(CalendarDefinitionException.class,
                () -> DefaultBizcal.builder().source(new YamlCalendarSource(dir.resolve("none")))
                        .defaultCalendar("test").build());
        assertThat(e.getErrors()).extracting(DefinitionError::origin).containsExactly("calendars/");
    }

    @Test
    void カレンダーのidの書式() {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .calendar("Test", VALID.replace("id: test", "id: Test"));
        CalendarDefinitionException e = catchThrowableOfType(CalendarDefinitionException.class,
                () -> DefaultBizcal.builder().source(f.source()).defaultCalendar("Test").build());
        assertThat(e.getErrors()).extracting(DefinitionError::origin, DefinitionError::item)
                .containsExactly(tuple("calendars/Test.yml", "id"));
    }

    @Test
    void 規則が空() {
        var errors = errors(fixture(VALID
                .replace("rules: [{closing: {day: 20}}]", "rules: []")
                .replace("rules: [{startMonth: 4}]", "rules: []")));
        assertThat(errors).extracting(DefinitionError::item).containsExactlyInAnyOrder("months.rules", "years.rules");
    }

    @Test
    void 締め日の補正で営業日が見つからない() {
        // 月曜だけが営業曜日で、2022〜2026年の月曜をすべて休業にする
        StringBuilder exceptions = new StringBuilder();
        for (LocalDate d = LocalDate.of(2022, 1, 3); d.getYear() <= 2026; d = d.plusWeeks(1)) {
            exceptions.append("\n    - {date: ").append(d).append(", workday: false}");
        }
        var errors = errors(fixture(VALID
                .replace("[MON, TUE, WED, THU, FRI]", "[MON]")
                .replace("holidaySets: [jp-national]", "holidaySets: []\n  exceptions:" + exceptions)
                .replace("{day: 20}", "{day: 20, adjust: preceding}")));
        assertThat(errors).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("months");
            assertThat(e.message()).contains("営業日が").contains("見つかりません");
        });
    }

    @Test
    void 値の範囲の端は受け付ける() {
        var b = DefaultBizcal.builder().source(fixture(VALID
                .replace("{day: 20}", "{day: 1}")
                .replace("rules: [{startMonth: 4}]", "rules: [{startMonth: 12}]")).source())
                .defaultCalendar("test").build();
        assertThat(b.lastDayOfYearMonth(java.time.YearMonth.of(2024, 5))).isEqualTo("2024-05-01");
        assertThat(b.firstDayOfYear(java.time.Year.of(2024))).isEqualTo("2024-11-02");
    }

    @Test
    void 営業曜日の重複() {
        var errors = errors(fixture(VALID.replace("[MON, TUE, WED, THU, FRI]", "[MON, TUE, MON]")));
        assertThat(errors).extracting(DefinitionError::item).containsExactly("workdays.weekdays[2]");
    }

    @Test
    void 業務年の規則のfrom() {
        var errors = errors(fixture(VALID.replace("rules: [{startMonth: 4}]", """
                rules:
                    - {from: 2023, startMonth: 4}
                    - {startMonth: 1}
                    - {from: 2025, startMonth: 1}
                    - {from: 2025, startMonth: 4}""")));
        assertThat(errors).extracting(DefinitionError::item).containsExactlyInAnyOrder(
                "years.rules[0].from", "years.rules[1].from", "years.rules[3].from");
    }

    @Test
    void 締め日が有効範囲の初日より前に戻る() {
        // 2024-01・2024-02 の締め日は範囲内にあるのに、2024-03 の締め日が範囲の前に戻る
        var errors = errors(fixture(VALID.replace("rules: [{closing: {day: 20}}]", """
                rules: [{closing: {day: 20}}]
                  exceptions:
                    - {month: 2024-03, closing: 2023-12-01}""")));
        assertThat(errors).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("months");
            assertThat(e.message()).contains("厳密に増加").contains("2024-02").contains("2024-03");
        });
    }

    @Test
    void 有効範囲の前の営業日に依存して締め日が確定しない() {
        // 休日セットの有効範囲がカレンダーと同じ 2024-01-01 から。2023-12 の締め日は 12/31 から翌営業日へ補正するが、
        // 12/31 が営業日かは分からず、1/1 は休日なので、締め日の候補 12/31〜1/2 が範囲内にかかる
        var f = new YamlFixture(dir)
                .holidaySet("short", """
                        id: short
                        coverage: {from: 2024-01-01, to: 2025-12-31}
                        dates: [{date: 2024-01-01}]
                        """)
                .calendar("test", VALID.replace("[jp-national]", "[short]")
                        .replace("{day: 20}", "{day: end, adjust: following}"));
        assertThat(errors(f)).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("months");
            assertThat(e.message()).contains("2023-12").contains("2023-12-31〜2024-01-02");
        });
    }

    @Test
    void エラーのメッセージの書式() {
        var f = fixture(VALID.replace("to: 2025-12-31", "to: 2031-12-31")).calendar("bad", "id: [bad\n");
        CalendarDefinitionException e = catchThrowableOfType(CalendarDefinitionException.class,
                () -> DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build());
        // 書式エラーがあるので意味の検証には進まない。項目のないエラーは「出所: メッセージ」
        assertThat(e.getMessage()).contains("(1件)").contains("\n  - calendars/bad.yml: YAML として解析できません");

        var f2 = new YamlFixture(dir.resolve("second")).holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .calendar("test", VALID.replace("to: 2025-12-31", "to: 2031-12-31"));
        CalendarDefinitionException e2 = catchThrowableOfType(CalendarDefinitionException.class,
                () -> DefaultBizcal.builder().source(f2.source()).defaultCalendar("test").build());
        // 項目のあるエラーは「出所: 項目: メッセージ」。有効範囲は「from〜to」で示す
        assertThat(e2.getMessage()).contains("calendars/test.yml: workdays.holidaySets[0]: 休日セット jp-national の有効範囲 "
                + "2020-01-01〜2030-12-31 がカレンダーの有効範囲 2024-01-01〜2031-12-31 を覆っていません");
    }
}
