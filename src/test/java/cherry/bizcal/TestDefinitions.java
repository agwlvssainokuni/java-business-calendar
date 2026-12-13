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

import cherry.bizcal.definition.BusinessDateDefinition;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.definition.ClosingDay;
import cherry.bizcal.definition.ClosingException;
import cherry.bizcal.definition.ClosingRule;
import cherry.bizcal.definition.DateRange;
import cherry.bizcal.definition.Holiday;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.definition.MonthRule;
import cherry.bizcal.definition.MonthsDefinition;
import cherry.bizcal.definition.WorkdayException;
import cherry.bizcal.definition.WorkdaysDefinition;
import cherry.bizcal.definition.YearRule;
import cherry.bizcal.definition.YearsDefinition;
import cherry.bizcal.spi.CalendarSource;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 試験用に、定義のレコードを組み立てる。YAML を経由しない供給元（DB など）を模す試験で使う。
 *
 * <p>既定値は「Asia/Tokyo、有効範囲 2024-01-01〜2025-12-31、clock 方式、月〜金営業、休日セットなし、
 * 20 日締め（補正なし）、4 月開始」。試験で関心のある項目だけを変える。</p>
 */
final class TestDefinitions {

    private TestDefinitions() {
    }

    /** カレンダー定義のビルダー。出所（origin）の既定値は id。 */
    static CalendarBuilder calendar(String id) {
        return new CalendarBuilder(id);
    }

    /** 休日セット。出所は id。 */
    static HolidaySetDefinition holidaySet(String id, DateRange coverage, Collection<LocalDate> dates) {
        return new HolidaySetDefinition(id, id, coverage, dates.stream().sorted().map(d -> new Holiday(d, null)).toList());
    }

    /** 定義をそのまま返す供給元。 */
    static CalendarSource source(CalendarDefinition calendar, HolidaySetDefinition... holidaySets) {
        CalendarDefinitions definitions = new CalendarDefinitions(List.of(calendar), List.of(holidaySets));
        return () -> definitions;
    }

    static final class CalendarBuilder {
        private final String id;
        private String origin;
        private final ZoneId timezone = ZoneId.of("Asia/Tokyo");
        private DateRange coverage = new DateRange(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 12, 31));
        private final BusinessDateDefinition businessDate = new BusinessDateDefinition(BusinessDateSource.CLOCK, null);
        private List<DayOfWeek> weekdays = List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
        private List<String> holidaySets = List.of();
        private List<WorkdayException> exceptions = List.of();
        private List<MonthRule> monthRules = List.of(new MonthRule(null, new ClosingRule(ClosingDay.of(20), AdjustMethod.NONE)));
        private List<ClosingException> closingExceptions = List.of();
        private List<YearRule> yearRules = List.of(new YearRule(null, 4));

        private CalendarBuilder(String id) {
            this.id = id;
            this.origin = id;
        }

        CalendarBuilder origin(String origin) {
            this.origin = origin;
            return this;
        }

        CalendarBuilder coverage(LocalDate from, LocalDate to) {
            this.coverage = new DateRange(from, to);
            return this;
        }

        CalendarBuilder weekdays(DayOfWeek... weekdays) {
            this.weekdays = List.of(weekdays);
            return this;
        }

        CalendarBuilder weekdays(Collection<DayOfWeek> weekdays) {
            this.weekdays = List.copyOf(weekdays);
            return this;
        }

        CalendarBuilder holidaySets(String... ids) {
            this.holidaySets = List.of(ids);
            return this;
        }

        /** 営業日の例外（営業するなら true）。 */
        CalendarBuilder exceptions(Map<LocalDate, Boolean> exceptions) {
            this.exceptions = exceptions.entrySet().stream().map(e -> new WorkdayException(e.getKey(), e.getValue())).toList();
            return this;
        }

        /** 締め日の規則を1つだけにする。 */
        CalendarBuilder closing(ClosingDay day, AdjustMethod adjust) {
            return monthRules(List.of(new MonthRule(null, new ClosingRule(day, adjust))));
        }

        CalendarBuilder monthRules(List<MonthRule> rules) {
            this.monthRules = List.copyOf(rules);
            return this;
        }

        /** 締め日の例外。 */
        CalendarBuilder closingExceptions(Map<java.time.YearMonth, LocalDate> exceptions) {
            this.closingExceptions = exceptions.entrySet().stream().map(e -> new ClosingException(e.getKey(), e.getValue())).toList();
            return this;
        }

        /** 業務年の規則を1つだけにする。 */
        CalendarBuilder startMonth(int startMonth) {
            return yearRules(List.of(new YearRule(null, startMonth)));
        }

        CalendarBuilder yearRules(List<YearRule> rules) {
            this.yearRules = List.copyOf(rules);
            return this;
        }

        CalendarDefinition build() {
            return new CalendarDefinition(origin, id, timezone, coverage, businessDate,
                    new WorkdaysDefinition(weekdays, holidaySets, exceptions),
                    new MonthsDefinition(monthRules, closingExceptions),
                    new YearsDefinition(yearRules));
        }
    }
}
