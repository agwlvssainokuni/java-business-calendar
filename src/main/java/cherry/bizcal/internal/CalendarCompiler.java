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

import cherry.bizcal.CalendarDefinitionException;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.definition.DateRange;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.internal.CalendarValidator.ValidCalendar;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 定義を検証し、計算済みの構造 {@link CompiledCalendar} に変換する。
 *
 * <ol>
 * <li>休日セットとカレンダーの値・参照・重複を検証する（{@link CalendarValidator}）。</li>
 * <li>営業日の索引と業務年の規則を作る（{@link WorkdayIndex}、{@link YearRules}）。</li>
 * <li>締め日を求め、単調性と実在を検証して業務年月の索引を作る（{@link MonthBoundaryBuilder}）。</li>
 * </ol>
 *
 * <p>1件でもエラーがあれば、見つかったすべてのエラーをまとめて報告する。</p>
 */
public final class CalendarCompiler {

    private CalendarCompiler() {
    }

    /**
     * すべての定義を検証し、カレンダーごとの計算済み構造を返す。
     *
     * @param definitions    定義
     * @param storeAvailable {@code managed} 方式の業務日付の保存先が設定されているなら {@code true}
     * @return 識別子をキーとする計算済み構造
     * @throws CalendarDefinitionException 1件でもエラーがある場合（見つかったすべてのエラーを含む）
     */
    public static Map<String, CompiledCalendar> compile(CalendarDefinitions definitions, boolean storeAvailable) {
        DefinitionErrors errors = new DefinitionErrors();

        Map<String, HolidaySetDefinition> holidaySets = new HashMap<>();
        for (HolidaySetDefinition hs : definitions.holidaySets()) {
            CalendarValidator.validateHolidaySet(hs, errors);
            if (holidaySets.putIfAbsent(hs.id(), hs) != null) {
                errors.add(hs.origin(), "id", "休日セットの id が重複しています: " + hs.id());
            }
        }

        CalendarValidator validator = new CalendarValidator(holidaySets, storeAvailable, errors);
        Map<String, CompiledCalendar> result = new LinkedHashMap<>();
        Set<String> calendarIds = new HashSet<>();
        for (CalendarDefinition cal : definitions.calendars()) {
            if (!calendarIds.add(cal.id())) {
                errors.add(cal.origin(), "id", "カレンダーの id が重複しています: " + cal.id());
                continue;
            }
            ValidCalendar valid = validator.validate(cal);
            if (valid != null) {
                CompiledCalendar compiled = build(valid, errors);
                if (compiled != null) {
                    result.put(cal.id(), compiled);
                }
            }
        }

        errors.throwIfAny();
        return Collections.unmodifiableMap(result);
    }

    /** 検証を通った定義から構造を作る。締め日の検証でエラーがあれば null。 */
    private static @Nullable CompiledCalendar build(ValidCalendar valid, DefinitionErrors errors) {
        CalendarDefinition def = valid.definition();
        DateRange coverage = def.coverage();
        LocalDate from = coverage.from();
        int days = Math.toIntExact(coverage.to().toEpochDay() - from.toEpochDay() + 1);
        WorkdayIndex workdays = WorkdayIndex.build(days, i -> valid.workdays().isWorkday(from.plusDays(i)));
        YearRules years = new YearRules(def.years().rules());

        MonthIndex months;
        try {
            months = new MonthBoundaryBuilder(def.months().rules(), valid.closingExceptions(), valid.workdays(), coverage)
                    .build();
        } catch (MonthBoundaryBuilder.BoundaryException e) {
            errors.add(def.origin(), "months", String.valueOf(e.getMessage()));
            return null;
        }
        String yearError = checkYearStarts(years, coverage);
        if (yearError != null) {
            errors.add(def.origin(), "years", yearError);
            return null;
        }

        LocalTime dayStart = def.businessDate().dayStart() == null ? LocalTime.MIDNIGHT : def.businessDate().dayStart();
        return new CompiledCalendar(def.id(), def.timezone(), def.businessDate().source(), dayStart,
                from, coverage.to(), workdays, months, years);
    }

    /** 業務年の開始月が厳密に増加すること（S(Y) &lt; S(Y+1)）。違反があればメッセージ。 */
    private static @Nullable String checkYearStarts(YearRules years, DateRange coverage) {
        for (int y = coverage.from().getYear() - 1; y < coverage.to().getYear() + 1; y++) {
            YearMonth s0 = years.startOf(y);
            YearMonth s1 = years.startOf(y + 1);
            if (!s0.isBefore(s1)) {
                return "業務年の開始月が厳密に増加していません: " + y + " 年の " + s0 + "、" + (y + 1) + " 年の " + s1;
            }
        }
        return null;
    }
}
