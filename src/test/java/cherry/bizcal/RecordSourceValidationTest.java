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

import cherry.bizcal.TestDefinitions.CalendarBuilder;
import cherry.bizcal.definition.ClosingDay;
import cherry.bizcal.engine.DefaultBizcal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.List;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * YAML 以外の供給元（定義のレコードを直接組み立てるもの。DB など）の検証。
 *
 * <p>YAML では書式の段階で弾かれる値も、レコードなら意味の検証まで届く。その検証を確かめる。</p>
 */
class RecordSourceValidationTest {

    /** 月・金営業、20 日締め、4 月開始、有効範囲 2024〜2025 年。出所は db:calendar/test。 */
    private static CalendarBuilder valid() {
        return TestDefinitions.calendar("test").origin("db:calendar/test").weekdays(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
    }

    private static DefaultBizcal build(UnaryOperator<CalendarBuilder> change) {
        return DefaultBizcal.builder().source(TestDefinitions.source(change.apply(valid()).build()))
                .defaultCalendar("test").build();
    }

    private static List<DefinitionError> errors(UnaryOperator<CalendarBuilder> change) {
        var e = catchThrowableOfType(CalendarDefinitionException.class, () -> build(change));
        assertThat(e).as("CalendarDefinitionException が送出されること").isNotNull();
        return e.getErrors();
    }

    private static UnaryOperator<CalendarBuilder> closingDay(int day) {
        return b -> b.closing(ClosingDay.of(day), AdjustMethod.NONE);
    }

    @Test
    void 正しい定義は読み込める() {
        var b = build(c -> c);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-20");
    }

    @Test
    void 締め日のdayが0でも月末とはみなさない() {
        // 月末は ClosingDay.END（endOfMonth = true）で表す。0 は単に範囲外の日
        assertThat(errors(closingDay(0))).extracting(DefinitionError::item)
                .containsExactly("months.rules[0].closing.day");
        assertThat(build(c -> c.closing(ClosingDay.END, AdjustMethod.NONE)).lastDayOfYearMonth(YearMonth.of(2024, 2)))
                .isEqualTo("2024-02-29");
    }

    @Test
    void 締め日のdayが範囲外() {
        assertThat(errors(closingDay(0))).extracting(DefinitionError::origin, DefinitionError::item)
                .containsExactly(tuple("db:calendar/test", "months.rules[0].closing.day"));
        assertThat(errors(closingDay(32))).extracting(DefinitionError::item)
                .containsExactly("months.rules[0].closing.day");
        // 端の値は受け付ける
        assertThat(build(closingDay(1)).lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-01");
        assertThat(build(closingDay(31)).lastDayOfYearMonth(YearMonth.of(2024, 4))).isEqualTo("2024-04-30");
    }

    @Test
    void 業務年の開始月が範囲外() {
        assertThat(errors(c -> c.startMonth(0))).extracting(DefinitionError::item)
                .containsExactly("years.rules[0].startMonth");
        assertThat(errors(c -> c.startMonth(13))).extracting(DefinitionError::item)
                .containsExactly("years.rules[0].startMonth");
        assertThat(build(c -> c.startMonth(12)).firstDayOfYear(Year.of(2024))).isEqualTo("2024-11-21");
    }

    @Test
    void 規則が空() {
        assertThat(errors(c -> c.monthRules(List.of()))).extracting(DefinitionError::item)
                .containsExactly("months.rules");
        assertThat(errors(c -> c.yearRules(List.of()))).extracting(DefinitionError::item)
                .containsExactly("years.rules");
    }

    @Test
    void 有効範囲の長さの上限() {
        // 上限は 366,000 日（約1000年）。上限ちょうどは受け付け、1日超えるとエラー
        LocalDate from = LocalDate.of(1500, 1, 1);
        boolean monOrFri = from.getDayOfWeek() == DayOfWeek.MONDAY || from.getDayOfWeek() == DayOfWeek.FRIDAY;
        assertThat(build(c -> c.coverage(from, from.plusDays(366_000 - 1))).isWorkday(from)).isEqualTo(monOrFri);
        assertThat(errors(c -> c.coverage(from, from.plusDays(366_000)))).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("coverage");
            assertThat(e.message()).contains("長すぎます");
        });
    }
}
