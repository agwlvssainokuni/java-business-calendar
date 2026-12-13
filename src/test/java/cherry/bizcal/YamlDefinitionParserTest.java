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
import static org.junit.jupiter.params.provider.Arguments.arguments;

import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.yaml.YamlCalendarSource;
import cherry.bizcal.yaml.YamlDefinitionParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** YAML の構造の誤り（型違い・空の値・入れ子の必須項目など）の検出。 */
class YamlDefinitionParserTest {

    private static final YamlText CALENDAR = YamlText.of("""
            id: test
            timezone: Asia/Tokyo
            coverage: {from: 2024-01-01, to: 2025-12-31}
            businessDate: {source: clock, dayStart: "05:00"}
            workdays:
              weekdays: [MON, TUE, WED, THU, FRI]
              holidaySets: [jp-national]
              exceptions: [{date: 2024-05-01, workday: true}]
            months:
              rules:
                - {closing: {day: 20, adjust: none}}
                - {from: 2025-04, closing: {day: end}}
              exceptions: [{month: 2024-12, closing: 2024-12-15}]
            years:
              rules:
                - {startMonth: 4}
                - {from: 2025, startMonth: 1}
            """);

    private static final YamlText HOLIDAY_SET = YamlText.of("""
            id: hs
            coverage: {from: 2024-01-01, to: 2025-12-31}
            dates:
              - {date: 2024-01-01, name: 元日}
            """);

    private static DefinitionError singleCalendarError(YamlText yaml) {
        var e = catchThrowableOfType(CalendarDefinitionException.class,
                () -> YamlDefinitionParser.parseCalendar("calendars/test.yml", "test", yaml.text()));
        assertThat(e).as("CalendarDefinitionException が送出されること").isNotNull();
        assertThat(e.getErrors()).hasSize(1);
        return e.getErrors().getFirst();
    }

    private static DefinitionError singleHolidaySetError(YamlText yaml) {
        var e = catchThrowableOfType(CalendarDefinitionException.class,
                () -> YamlDefinitionParser.parseHolidaySet("holiday-sets/hs.yml", "hs", yaml.text()));
        assertThat(e).as("CalendarDefinitionException が送出されること").isNotNull();
        assertThat(e.getErrors()).hasSize(1);
        return e.getErrors().getFirst();
    }

    @Test
    void 正しい定義を解析できる() {
        var cal = YamlDefinitionParser.parseCalendar("calendars/test.yml", "test", CALENDAR.text());
        assertThat(cal.id()).isEqualTo("test");
        assertThat(cal.months().rules()).hasSize(2);
        assertThat(cal.years().rules()).hasSize(2);
        var hs = YamlDefinitionParser.parseHolidaySet("holiday-sets/hs.yml", "hs", HOLIDAY_SET.text());
        assertThat(hs.dates()).singleElement().satisfies(h -> assertThat(h.name()).isEqualTo("元日"));
    }

    @Test
    void 期待するidを指定しなければ照合しない() {
        var cal = YamlDefinitionParser.parseCalendar("db:calendar/1", null, CALENDAR.text());
        assertThat(cal.id()).isEqualTo("test");
        assertThat(cal.origin()).isEqualTo("db:calendar/1");
    }

    static Stream<Arguments> calendarErrors() {
        return Stream.of(
                // 文書
                arguments("文書が空", YamlText.of(""), "", "定義が空です"),
                arguments("文書がリスト", YamlText.of("- a\n"), "", "マッピングで指定してください"),
                // 値の型
                arguments("id がリスト", CALENDAR.replace("id: test", "id: [test]"), "id", "単一の値で指定してください"),
                arguments("id が空（値なし）", CALENDAR.replace("id: test", "id:"), "id", "値がありません"),
                arguments("id が空（空文字列）", CALENDAR.replace("id: test", "id: \"\""), "id", "値がありません"),
                arguments("文書が空白とコメントだけ", YamlText.of("# メモ\n\n"), "", "定義が空です"),
                arguments("coverage が単一の値", CALENDAR.replace("coverage: {from: 2024-01-01, to: 2025-12-31}", "coverage: 2024"),
                        "coverage", "マッピングで指定してください"),
                arguments("coverage.to がない", CALENDAR.replace(", to: 2025-12-31", ""), "coverage.to", "必須項目がありません"),
                arguments("businessDate がリスト", CALENDAR.replace("businessDate: {source: clock, dayStart: \"05:00\"}", "businessDate: [clock]"),
                        "businessDate", "マッピングで指定してください"),
                arguments("source が不正", CALENDAR.replace("source: clock", "source: system"),
                        "businessDate.source", "clock または managed"),
                arguments("source が空", CALENDAR.replace("source: clock", "source: \"\""),
                        "businessDate.source", "値がありません"),
                arguments("dayStart が実在しない時刻", CALENDAR.replace("\"05:00\"", "\"25:00\""),
                        "businessDate.dayStart", "HH:mm"),
                arguments("weekdays が単一の値", CALENDAR.replace("[MON, TUE, WED, THU, FRI]", "MON"),
                        "workdays.weekdays", "リストで指定してください"),
                arguments("weekdays が空", CALENDAR.replace(" [MON, TUE, WED, THU, FRI]", ""),
                        "workdays.weekdays", "値がありません"),
                arguments("workdays に未知の項目", CALENDAR.replace("  holidaySets:", "  holidays: []\n  holidaySets:"),
                        "workdays.holidays", "未知の項目です"),
                arguments("holidaySets の要素がリスト", CALENDAR.replace("[jp-national]", "[[jp-national]]"),
                        "workdays.holidaySets[0]", "単一の値で指定してください"),
                arguments("exceptions の要素が単一の値", CALENDAR.replace("exceptions: [{date: 2024-05-01, workday: true}]", "exceptions: [2024-05-01]"),
                        "workdays.exceptions[0]", "マッピングで指定してください"),
                arguments("exceptions の要素の workday が空", CALENDAR.replace("workday: true", "workday: \"\""),
                        "workdays.exceptions[0].workday", "値がありません"),
                arguments("exceptions の要素に workday がない", CALENDAR.replace(", workday: true", ""),
                        "workdays.exceptions[0].workday", "必須項目がありません"),
                arguments("months が単一の値", CALENDAR.replace("""
                        months:
                          rules:
                            - {closing: {day: 20, adjust: none}}
                            - {from: 2025-04, closing: {day: end}}
                          exceptions: [{month: 2024-12, closing: 2024-12-15}]
                        """, "months: 20\n"), "months", "マッピングで指定してください"),
                arguments("months.rules の要素が単一の値", CALENDAR.replace("- {closing: {day: 20, adjust: none}}", "- 20"),
                        "months.rules[0]", "マッピングで指定してください"),
                arguments("months.rules の要素に closing がない", CALENDAR.replace("- {closing: {day: 20, adjust: none}}", "- {}"),
                        "months.rules[0].closing", "必須項目がありません"),
                arguments("months.rules の from が年月でない", CALENDAR.replace("from: 2025-04", "from: 2025/04"),
                        "months.rules[1].from", "年月は 2025-04 の形式"),
                arguments("closing が単一の値", CALENDAR.replace("closing: {day: end}", "closing: end"),
                        "months.rules[1].closing", "マッピングで指定してください"),
                arguments("closing.day が空", CALENDAR.replace("{day: end}", "{day: \"\"}"),
                        "months.rules[1].closing.day", "値がありません"),
                arguments("closing.adjust が空", CALENDAR.replace("adjust: none", "adjust: \"\""),
                        "months.rules[0].closing.adjust", "値がありません"),
                arguments("months.exceptions の要素に closing がない", CALENDAR.replace(", closing: 2024-12-15", ""),
                        "months.exceptions[0].closing", "必須項目がありません"),
                arguments("years がリスト", CALENDAR.replace("""
                        years:
                          rules:
                            - {startMonth: 4}
                            - {from: 2025, startMonth: 1}
                        """, "years: [4]\n"), "years", "マッピングで指定してください"),
                arguments("years.rules の要素に startMonth がない", CALENDAR.replace("- {startMonth: 4}", "- {}"),
                        "years.rules[0].startMonth", "必須項目がありません"),
                arguments("years.rules の from が年でない", CALENDAR.replace("from: 2025,", "from: 2025年,"),
                        "years.rules[1].from", "年は 2025 の形式"),
                arguments("years.rules の from が空", CALENDAR.replace("from: 2025,", "from: \"\","),
                        "years.rules[1].from", "値がありません"),
                arguments("startMonth が数字でない", CALENDAR.replace("startMonth: 4", "startMonth: four"),
                        "years.rules[0].startMonth", "1〜12"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("calendarErrors")
    void カレンダーの構造の誤り(String label, YamlText yaml, String item, String message) {
        var error = singleCalendarError(yaml);
        assertThat(error.origin()).isEqualTo("calendars/test.yml");
        assertThat(error.item()).isEqualTo(item);
        assertThat(error.message()).contains(message);
    }

    static Stream<Arguments> holidaySetErrors() {
        return Stream.of(
                arguments("文書が空", YamlText.of(""), "", "定義が空です"),
                arguments("文書がリスト", YamlText.of("- a\n"), "", "マッピングで指定してください"),
                arguments("dates が単一の値", HOLIDAY_SET.replace("""
                        dates:
                          - {date: 2024-01-01, name: 元日}
                        """, "dates: 2024-01-01\n"), "dates", "リストで指定してください"),
                arguments("dates の要素が単一の値", HOLIDAY_SET.replace("- {date: 2024-01-01, name: 元日}", "- 2024-01-01"),
                        "dates[0]", "マッピングで指定してください"),
                arguments("name がリスト", HOLIDAY_SET.replace("name: 元日", "name: [元日]"),
                        "dates[0].name", "単一の値で指定してください"),
                arguments("dates の要素に未知の項目", HOLIDAY_SET.replace("name: 元日", "name: 元日, kind: national"),
                        "dates[0].kind", "未知の項目です"),
                arguments("id がファイル名と違う", HOLIDAY_SET.replace("id: hs", "id: other"), "id", "ファイル名と一致しません"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("holidaySetErrors")
    void 休日セットの構造の誤り(String label, YamlText yaml, String item, String message) {
        var error = singleHolidaySetError(yaml);
        assertThat(error.origin()).isEqualTo("holiday-sets/hs.yml");
        assertThat(error.item()).isEqualTo(item);
        assertThat(error.message()).contains(message);
    }

    @Test
    void 定義ファイル以外は読み飛ばす(@TempDir Path dir) throws Exception {
        var f = new YamlFixture(dir).holidaySet("hs", HOLIDAY_SET)
                .calendar("test", CALENDAR.replace("[jp-national]", "[hs]"));
        // 隠しファイル・サブディレクトリ・別の拡張子は対象外
        f.write("calendars/.draft.yml", "broken: [");
        f.write("calendars/README.txt", "メモ");
        Files.createDirectories(dir.resolve("calendars/archive.yml"));
        CalendarDefinitions defs = new YamlCalendarSource(dir).load();
        assertThat(defs.calendars()).extracting(CalendarDefinition::id).containsExactly("test");
        assertThat(defs.holidaySets()).extracting(HolidaySetDefinition::id).containsExactly("hs");
    }

    @Test
    void 版の値は内容が変わると変わる(@TempDir Path dir) {
        var f = new YamlFixture(dir).holidaySet("hs", HOLIDAY_SET).calendar("test", CALENDAR);
        var source = new YamlCalendarSource(dir);
        String v1 = source.fingerprint().orElseThrow();
        assertThat(source.fingerprint()).contains(v1);

        f.holidaySet("hs", HOLIDAY_SET.replace("元日", "がんじつ"));
        String v2 = source.fingerprint().orElseThrow();
        assertThat(v2).isNotEqualTo(v1);

        // ファイルの追加でも変わる
        f.holidaySet("hs2", HOLIDAY_SET.replace("id: hs", "id: hs2"));
        assertThat(source.fingerprint().orElseThrow()).isNotEqualTo(v2);
    }
}
