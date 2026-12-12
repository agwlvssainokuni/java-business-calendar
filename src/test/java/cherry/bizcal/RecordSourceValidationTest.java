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

import cherry.bizcal.definition.BusinessDateDefinition;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.definition.ClosingDay;
import cherry.bizcal.definition.ClosingRule;
import cherry.bizcal.definition.DateRange;
import cherry.bizcal.definition.MonthRule;
import cherry.bizcal.definition.MonthsDefinition;
import cherry.bizcal.definition.WorkdaysDefinition;
import cherry.bizcal.definition.YearRule;
import cherry.bizcal.definition.YearsDefinition;
import cherry.bizcal.engine.DefaultBizcal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * YAML 以外の供給元（定義のレコードを直接組み立てるもの。DB など）の検証。
 *
 * <p>YAML では書式の段階で弾かれる値も、レコードなら意味の検証まで届く。その検証を確かめる。</p>
 */
class RecordSourceValidationTest {

    private static final CalendarDefinition VALID = new CalendarDefinition(
            "db:calendar/test", "test", ZoneId.of("Asia/Tokyo"),
            new DateRange(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 12, 31)),
            new BusinessDateDefinition(BusinessDateSource.CLOCK, null),
            new WorkdaysDefinition(List.of(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), List.of(), List.of()),
            new MonthsDefinition(List.of(new MonthRule(null, new ClosingRule(ClosingDay.of(20), AdjustMethod.NONE))), List.of()),
            new YearsDefinition(List.of(new YearRule(null, 4))));

    private static DefaultBizcal build(CalendarDefinition cal) {
        return DefaultBizcal.builder().source(() -> new CalendarDefinitions(List.of(cal), List.of()))
                .defaultCalendar("test").build();
    }

    private static List<DefinitionError> errors(UnaryOperator<CalendarDefinition> change) {
        var e = catchThrowableOfType(CalendarDefinitionException.class, () -> build(change.apply(VALID)));
        assertThat(e).as("CalendarDefinitionException が送出されること").isNotNull();
        return e.getErrors();
    }

    private static CalendarDefinition withMonths(CalendarDefinition c, MonthsDefinition months) {
        return new CalendarDefinition(c.origin(), c.id(), c.timezone(), c.coverage(), c.businessDate(), c.workdays(), months, c.years());
    }

    private static CalendarDefinition withYears(CalendarDefinition c, YearsDefinition years) {
        return new CalendarDefinition(c.origin(), c.id(), c.timezone(), c.coverage(), c.businessDate(), c.workdays(), c.months(), years);
    }

    private static CalendarDefinition withCoverage(CalendarDefinition c, DateRange coverage) {
        return new CalendarDefinition(c.origin(), c.id(), c.timezone(), coverage, c.businessDate(), c.workdays(), c.months(), c.years());
    }

    private static MonthsDefinition closingDay(int day) {
        return new MonthsDefinition(List.of(new MonthRule(null, new ClosingRule(ClosingDay.of(day), AdjustMethod.NONE))), List.of());
    }

    @Test
    void 正しい定義は読み込める() {
        var b = build(VALID);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-20");
    }

    @Test
    void 締め日のdayが0でも月末とはみなさない() {
        // 月末は ClosingDay.END（endOfMonth = true）で表す。0 は単に範囲外の日
        assertThat(errors(c -> withMonths(c, closingDay(0)))).extracting(DefinitionError::item)
                .containsExactly("months.rules[0].closing.day");
        var end = new MonthsDefinition(List.of(new MonthRule(null, new ClosingRule(ClosingDay.END, AdjustMethod.NONE))), List.of());
        assertThat(build(withMonths(VALID, end)).lastDayOfYearMonth(YearMonth.of(2024, 2))).isEqualTo("2024-02-29");
    }

    @Test
    void 締め日のdayが範囲外() {
        assertThat(errors(c -> withMonths(c, closingDay(0)))).extracting(DefinitionError::origin, DefinitionError::item)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("db:calendar/test", "months.rules[0].closing.day"));
        assertThat(errors(c -> withMonths(c, closingDay(32)))).extracting(DefinitionError::item)
                .containsExactly("months.rules[0].closing.day");
        // 端の値は受け付ける
        assertThat(build(withMonths(VALID, closingDay(1))).lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-01");
        assertThat(build(withMonths(VALID, closingDay(31))).lastDayOfYearMonth(YearMonth.of(2024, 4))).isEqualTo("2024-04-30");
    }

    @Test
    void 業務年の開始月が範囲外() {
        assertThat(errors(c -> withYears(c, new YearsDefinition(List.of(new YearRule(null, 0)))))).extracting(DefinitionError::item)
                .containsExactly("years.rules[0].startMonth");
        assertThat(errors(c -> withYears(c, new YearsDefinition(List.of(new YearRule(null, 13)))))).extracting(DefinitionError::item)
                .containsExactly("years.rules[0].startMonth");
        assertThat(build(withYears(VALID, new YearsDefinition(List.of(new YearRule(null, 12))))).firstDayOfYear(Year.of(2024)))
                .isEqualTo("2024-11-21");
    }

    @Test
    void 規則が空() {
        assertThat(errors(c -> withMonths(c, new MonthsDefinition(List.of(), List.of())))).extracting(DefinitionError::item)
                .containsExactly("months.rules");
        assertThat(errors(c -> withYears(c, new YearsDefinition(List.of())))).extracting(DefinitionError::item)
                .containsExactly("years.rules");
    }

    @Test
    void 有効範囲の長さの上限() {
        // 上限は 366,000 日（約1000年）。上限ちょうどは受け付け、1日超えるとエラー
        LocalDate from = LocalDate.of(1500, 1, 1);
        var max = new DateRange(from, from.plusDays(366_000 - 1));
        var over = new DateRange(from, from.plusDays(366_000));
        boolean monOrFri = from.getDayOfWeek() == DayOfWeek.MONDAY || from.getDayOfWeek() == DayOfWeek.FRIDAY;
        assertThat(build(withCoverage(VALID, max)).isWorkday(from)).isEqualTo(monOrFri);
        assertThat(errors(c -> withCoverage(c, over))).singleElement().satisfies(e -> {
            assertThat(e.item()).isEqualTo("coverage");
            assertThat(e.message()).contains("長すぎます");
        });
    }
}
