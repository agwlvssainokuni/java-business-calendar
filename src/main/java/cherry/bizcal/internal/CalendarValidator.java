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
package cherry.bizcal.internal;

import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.ClosingException;
import cherry.bizcal.definition.ClosingRule;
import cherry.bizcal.definition.DateRange;
import cherry.bizcal.definition.Holiday;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.definition.MonthRule;
import cherry.bizcal.definition.WorkdayException;
import cherry.bizcal.definition.YearRule;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 定義の意味の検証（書式以外）。値の範囲、参照、重複、規則の順序を確かめる。
 *
 * <p>単調性と実在（締め日の検証）は、構造を作りながら {@link MonthBoundaryBuilder} が確かめる。</p>
 */
final class CalendarValidator {

    /** 識別子の書式。 */
    static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9-]+");

    /** 有効範囲の最大日数（約1000年）。 */
    static final long MAX_COVERAGE_DAYS = 366L * 1000;

    /**
     * 検証を通ったカレンダーと、構造を作るのに使う値。
     *
     * @param definition        定義
     * @param workdays          営業日の判定
     * @param closingExceptions 締め日の例外
     */
    record ValidCalendar(CalendarDefinition definition, WorkdayRule workdays, Map<YearMonth, LocalDate> closingExceptions) {
    }

    private final Map<String, HolidaySetDefinition> holidaySets;
    private final boolean storeAvailable;
    private final DefinitionErrors errors;

    /**
     * @param holidaySets    識別子をキーとする休日セット
     * @param storeAvailable {@code managed} 方式の業務日付の保存先が設定されているなら true
     * @param errors         エラーの集め先
     */
    CalendarValidator(Map<String, HolidaySetDefinition> holidaySets, boolean storeAvailable, DefinitionErrors errors) {
        this.holidaySets = holidaySets;
        this.storeAvailable = storeAvailable;
        this.errors = errors;
    }

    /** 休日セットを検証する。 */
    static void validateHolidaySet(HolidaySetDefinition hs, DefinitionErrors errors) {
        String origin = hs.origin();
        if (!ID_PATTERN.matcher(hs.id()).matches()) {
            errors.add(origin, "id", "id は英小文字・数字・ハイフンで指定してください: " + hs.id());
        }
        DateRange coverage = hs.coverage();
        if (coverage.from().isAfter(coverage.to())) {
            errors.add(origin, "coverage", "from が to より後です: " + coverage);
        }
        Set<LocalDate> seen = new HashSet<>();
        for (int i = 0; i < hs.dates().size(); i++) {
            Holiday h = hs.dates().get(i);
            String item = "dates[" + i + "].date";
            if (!seen.add(h.date())) {
                errors.add(origin, item, "日付が重複しています: " + h.date());
            }
            if (!coverage.contains(h.date())) {
                errors.add(origin, item, "日付が有効範囲 " + coverage + " の外です: " + h.date());
            }
        }
    }

    /** カレンダーを検証する。エラーがあれば null。 */
    @Nullable ValidCalendar validate(CalendarDefinition def) {
        return new Run(def).validate();
    }

    /** 1つのカレンダーの検証。 */
    private final class Run {

        private final CalendarDefinition def;
        private final int errorsBefore = errors.count();

        Run(CalendarDefinition def) {
            this.def = def;
        }

        private void error(String item, String message) {
            errors.add(def.origin(), item, message);
        }

        @Nullable ValidCalendar validate() {
            if (!ID_PATTERN.matcher(def.id()).matches()) {
                error("id", "id は英小文字・数字・ハイフンで指定してください: " + def.id());
            }
            DateRange coverage = def.coverage();
            if (coverage.from().isAfter(coverage.to())) {
                error("coverage", "from が to より後です: " + coverage);
            } else if (coverage.to().toEpochDay() - coverage.from().toEpochDay() + 1 > MAX_COVERAGE_DAYS) {
                error("coverage", "有効範囲が長すぎます（最大 " + MAX_COVERAGE_DAYS + " 日）: " + coverage);
            }
            if (def.businessDate().source() == BusinessDateSource.MANAGED) {
                if (def.businessDate().dayStart() != null) {
                    error("businessDate.dayStart", "dayStart は source が clock の場合だけ指定できます");
                }
                if (!storeAvailable) {
                    error("businessDate.source", "source が managed ですが、BusinessDateStore が設定されていません");
                }
            }
            WorkdayRule workdays = workdays();
            Map<YearMonth, LocalDate> closingExceptions = months();
            years();
            return errors.count() == errorsBefore ? new ValidCalendar(def, workdays, closingExceptions) : null;
        }

        private WorkdayRule workdays() {
            var wd = def.workdays();
            Set<DayOfWeek> weekdays = EnumSet.noneOf(DayOfWeek.class);
            if (wd.weekdays().isEmpty()) {
                error("workdays.weekdays", "営業曜日を1つ以上指定してください");
            }
            for (int i = 0; i < wd.weekdays().size(); i++) {
                DayOfWeek dow = wd.weekdays().get(i);
                if (!weekdays.add(dow)) {
                    error("workdays.weekdays[" + i + "]", "曜日が重複しています: " + dow);
                }
            }

            Set<LocalDate> holidays = new HashSet<>();
            LocalDate knownFrom = LocalDate.MIN;
            LocalDate knownTo = LocalDate.MAX;
            Set<String> seenSets = new HashSet<>();
            for (int i = 0; i < wd.holidaySets().size(); i++) {
                String id = wd.holidaySets().get(i);
                String item = "workdays.holidaySets[" + i + "]";
                if (!seenSets.add(id)) {
                    error(item, "休日セットの参照が重複しています: " + id);
                    continue;
                }
                HolidaySetDefinition hs = holidaySets.get(id);
                if (hs == null) {
                    error(item, "休日セットが定義されていません: " + id);
                    continue;
                }
                if (!hs.coverage().covers(def.coverage())) {
                    error(item, "休日セット " + id + " の有効範囲 " + hs.coverage()
                            + " がカレンダーの有効範囲 " + def.coverage() + " を覆っていません");
                }
                for (Holiday h : hs.dates()) {
                    holidays.add(h.date());
                }
                if (hs.coverage().from().isAfter(knownFrom)) {
                    knownFrom = hs.coverage().from();
                }
                if (hs.coverage().to().isBefore(knownTo)) {
                    knownTo = hs.coverage().to();
                }
            }

            Map<LocalDate, Boolean> exceptions = new HashMap<>();
            for (int i = 0; i < wd.exceptions().size(); i++) {
                WorkdayException ex = wd.exceptions().get(i);
                if (exceptions.putIfAbsent(ex.date(), ex.workday()) != null) {
                    error("workdays.exceptions[" + i + "].date", "同じ日付の例外が複数あります: " + ex.date());
                }
            }
            return new WorkdayRule(weekdays, holidays, exceptions, knownFrom, knownTo);
        }

        private Map<YearMonth, LocalDate> months() {
            List<MonthRule> rules = def.months().rules();
            if (rules.isEmpty()) {
                error("months.rules", "規則を1つ以上指定してください");
            }
            YearMonth prev = null;
            for (int i = 0; i < rules.size(); i++) {
                MonthRule r = rules.get(i);
                String item = "months.rules[" + i + "]";
                if (i == 0) {
                    if (r.from() != null) {
                        error(item + ".from", "先頭の規則には from を指定できません");
                    }
                } else if (r.from() == null) {
                    error(item + ".from", "先頭以外の規則には from が必要です");
                } else {
                    if (prev != null && !r.from().isAfter(prev)) {
                        error(item + ".from", "from が昇順ではありません: " + prev + " の後に " + r.from());
                    }
                    prev = r.from();
                }
                ClosingRule c = r.closing();
                int day = c.day().day();
                if (!c.day().isEndOfMonth() && (day < 1 || day > 31)) {
                    error(item + ".closing.day", "day は 1〜31 または end で指定してください: " + day);
                }
            }

            Map<YearMonth, LocalDate> closingExceptions = new HashMap<>();
            List<ClosingException> exs = def.months().exceptions();
            for (int i = 0; i < exs.size(); i++) {
                ClosingException ex = exs.get(i);
                if (closingExceptions.putIfAbsent(ex.month(), ex.closing()) != null) {
                    error("months.exceptions[" + i + "].month", "同じ年月の例外が複数あります: " + ex.month());
                }
            }
            return Map.copyOf(closingExceptions);
        }

        private void years() {
            List<YearRule> rules = def.years().rules();
            if (rules.isEmpty()) {
                error("years.rules", "規則を1つ以上指定してください");
            }
            Integer prev = null;
            for (int i = 0; i < rules.size(); i++) {
                YearRule r = rules.get(i);
                String item = "years.rules[" + i + "]";
                if (i == 0) {
                    if (r.from() != null) {
                        error(item + ".from", "先頭の規則には from を指定できません");
                    }
                } else if (r.from() == null) {
                    error(item + ".from", "先頭以外の規則には from が必要です");
                } else {
                    if (prev != null && r.from().getValue() <= prev) {
                        error(item + ".from", "from が昇順ではありません: " + prev + " の後に " + r.from());
                    }
                    prev = r.from().getValue();
                }
                if (r.startMonth() < 1 || r.startMonth() > 12) {
                    error(item + ".startMonth", "startMonth は 1〜12 で指定してください: " + r.startMonth());
                }
            }
        }
    }
}
