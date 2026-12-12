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
import cherry.bizcal.DefinitionError;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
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
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 定義の意味を検証し、計算済みの構造 {@link CompiledCalendar} に変換する。
 */
public final class CalendarCompiler {

    /** 識別子の書式。 */
    public static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9-]+");

    /** 有効範囲の最大日数（約1000年）。 */
    static final long MAX_COVERAGE_DAYS = 366L * 1000;

    /** 締め日の補正で営業日を探す最大日数。 */
    static final int ADJUST_SEARCH_LIMIT = 366;

    /** 有効範囲の前後で業務年月の境界を探す最大月数。 */
    static final int MONTH_SEARCH_LIMIT = 120;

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
        List<DefinitionError> errors = new ArrayList<>();

        Map<String, HolidaySetDefinition> holidaySets = new HashMap<>();
        for (HolidaySetDefinition hs : definitions.holidaySets()) {
            validateHolidaySet(hs, errors);
            if (holidaySets.putIfAbsent(hs.id(), hs) != null) {
                errors.add(new DefinitionError(hs.origin(), "id", "休日セットの id が重複しています: " + hs.id()));
            }
        }

        Map<String, CompiledCalendar> result = new LinkedHashMap<>();
        Set<String> calendarIds = new HashSet<>();
        for (CalendarDefinition cal : definitions.calendars()) {
            if (!calendarIds.add(cal.id())) {
                errors.add(new DefinitionError(cal.origin(), "id", "カレンダーの id が重複しています: " + cal.id()));
                continue;
            }
            CompiledCalendar compiled = new CalendarBuilder(cal, holidaySets, storeAvailable, errors).build();
            if (compiled != null) {
                result.put(cal.id(), compiled);
            }
        }

        if (!errors.isEmpty()) {
            throw new CalendarDefinitionException(errors);
        }
        return Collections.unmodifiableMap(result);
    }

    private static void validateHolidaySet(HolidaySetDefinition hs, List<DefinitionError> errors) {
        String origin = hs.origin();
        if (!ID_PATTERN.matcher(hs.id()).matches()) {
            errors.add(new DefinitionError(origin, "id", "id は英小文字・数字・ハイフンで指定してください: " + hs.id()));
        }
        DateRange coverage = hs.coverage();
        if (coverage.from().isAfter(coverage.to())) {
            errors.add(new DefinitionError(origin, "coverage", "from が to より後です: " + coverage));
        }
        Set<LocalDate> seen = new HashSet<>();
        for (int i = 0; i < hs.dates().size(); i++) {
            Holiday h = hs.dates().get(i);
            String item = "dates[" + i + "].date";
            if (!seen.add(h.date())) {
                errors.add(new DefinitionError(origin, item, "日付が重複しています: " + h.date()));
            }
            if (!coverage.contains(h.date())) {
                errors.add(new DefinitionError(origin, item, "日付が有効範囲 " + coverage + " の外です: " + h.date()));
            }
        }
    }

    /** 締め日の取りうる値の範囲。補正が有効範囲外の営業日に依存すると幅を持つ。 */
    private record Bound(LocalDate lo, LocalDate hi) {

        static Bound exact(LocalDate date) {
            return new Bound(date, date);
        }

        boolean isExact() {
            return lo.equals(hi);
        }

        @Override
        public String toString() {
            String l = lo.equals(LocalDate.MIN) ? "" : lo.toString();
            String h = hi.equals(LocalDate.MAX) ? "" : hi.toString();
            return isExact() ? l : l + "〜" + h;
        }
    }

    /** 締め日の補正で営業日が見つからない。 */
    private static final class NoWorkdayException extends Exception {
        private static final long serialVersionUID = 1L;

        NoWorkdayException(String message) {
            super(message, null, false, false);
        }
    }

    /** 1つのカレンダーの検証と構築。 */
    private static final class CalendarBuilder {

        private final CalendarDefinition def;
        private final Map<String, HolidaySetDefinition> holidaySets;
        private final boolean storeAvailable;
        private final List<DefinitionError> errors;
        private final String origin;
        private int errorCount;

        private final Set<DayOfWeek> weekdays = EnumSet.noneOf(DayOfWeek.class);
        private final Set<LocalDate> holidays = new HashSet<>();
        private final Map<LocalDate, Boolean> workdayExceptions = new HashMap<>();
        private final Map<YearMonth, LocalDate> closingExceptions = new HashMap<>();
        /** 営業日かどうかが分かる範囲（参照する休日セットの有効範囲の共通部分）。 */
        private LocalDate knownFrom = LocalDate.MIN;
        private LocalDate knownTo = LocalDate.MAX;

        CalendarBuilder(CalendarDefinition def, Map<String, HolidaySetDefinition> holidaySets, boolean storeAvailable,
                List<DefinitionError> errors) {
            this.def = def;
            this.holidaySets = holidaySets;
            this.storeAvailable = storeAvailable;
            this.errors = errors;
            this.origin = def.origin();
        }

        private void error(String item, String message) {
            errors.add(new DefinitionError(origin, item, message));
            errorCount++;
        }

        @Nullable CompiledCalendar build() {
            validate();
            if (errorCount > 0) {
                return null;
            }

            DateRange coverage = def.coverage();
            LocalDate from = coverage.from();
            int days = Math.toIntExact(coverage.to().toEpochDay() - from.toEpochDay() + 1);
            long[] bits = new long[(days + 63) >>> 6];
            int[] cumulative = new int[days + 1];
            for (int i = 0; i < days; i++) {
                boolean w = isWorkdayKnown(from.plusDays(i));
                if (w) {
                    bits[i >>> 6] |= 1L << i;
                }
                cumulative[i + 1] = cumulative[i] + (w ? 1 : 0);
            }

            int[] yearRuleFrom = new int[def.years().rules().size()];
            int[] yearRuleStartMonth = new int[yearRuleFrom.length];
            for (int i = 0; i < yearRuleFrom.length; i++) {
                YearRule r = def.years().rules().get(i);
                yearRuleFrom[i] = i == 0 ? Integer.MIN_VALUE : Objects.requireNonNull(r.from()).getValue();
                yearRuleStartMonth[i] = r.startMonth();
            }

            List<Bound> bounds = new ArrayList<>();
            YearMonth monthBase = buildMonthBoundaries(bounds);
            if (monthBase == null) {
                return null;
            }
            validateYears(yearRuleFrom, yearRuleStartMonth);
            if (errorCount > 0) {
                return null;
            }

            int n = bounds.size();
            @Nullable LocalDate[] closings = new LocalDate[n];
            long[] keys = new long[n];
            for (int k = 0; k < n; k++) {
                Bound b = bounds.get(k);
                closings[k] = b.isExact() ? b.lo() : null;
                if (k == 0) {
                    keys[k] = Long.MIN_VALUE;
                } else if (k == n - 1) {
                    keys[k] = Long.MAX_VALUE;
                } else {
                    keys[k] = b.lo().toEpochDay();
                }
            }

            LocalTime dayStart = def.businessDate().dayStart() == null ? LocalTime.MIDNIGHT : def.businessDate().dayStart();
            return new CompiledCalendar(def.id(), def.timezone(), def.businessDate().source(), dayStart,
                    from, coverage.to(), bits, cumulative, monthBase, closings, keys,
                    yearRuleFrom, yearRuleStartMonth);
        }

        // ---- 書式以外の検証 ----

        private void validate() {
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

            validateWorkdays();
            validateMonths();
            validateYearRules();
        }

        private void validateWorkdays() {
            var wd = def.workdays();
            if (wd.weekdays().isEmpty()) {
                error("workdays.weekdays", "営業曜日を1つ以上指定してください");
            }
            for (int i = 0; i < wd.weekdays().size(); i++) {
                DayOfWeek dow = wd.weekdays().get(i);
                if (dow == null) {
                    error("workdays.weekdays[" + i + "]", "曜日がありません");
                } else if (!weekdays.add(dow)) {
                    error("workdays.weekdays[" + i + "]", "曜日が重複しています: " + dow);
                }
            }

            knownFrom = LocalDate.MIN;
            knownTo = LocalDate.MAX;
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

            for (int i = 0; i < wd.exceptions().size(); i++) {
                WorkdayException ex = wd.exceptions().get(i);
                if (workdayExceptions.putIfAbsent(ex.date(), ex.workday()) != null) {
                    error("workdays.exceptions[" + i + "].date", "同じ日付の例外が複数あります: " + ex.date());
                }
            }
        }

        private void validateMonths() {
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

            List<ClosingException> exs = def.months().exceptions();
            for (int i = 0; i < exs.size(); i++) {
                ClosingException ex = exs.get(i);
                if (closingExceptions.putIfAbsent(ex.month(), ex.closing()) != null) {
                    error("months.exceptions[" + i + "].month", "同じ年月の例外が複数あります: " + ex.month());
                }
            }
        }

        private void validateYearRules() {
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

        // ---- 営業日 ----

        /** 営業日かどうか。分からない（休日セットの有効範囲外）なら null。 */
        private @Nullable Boolean workdayOrUnknown(LocalDate d) {
            Boolean ex = workdayExceptions.get(d);
            if (ex != null) {
                return ex;
            }
            if (d.isBefore(knownFrom) || d.isAfter(knownTo)) {
                return null;
            }
            return !holidays.contains(d) && weekdays.contains(d.getDayOfWeek());
        }

        private boolean isWorkdayKnown(LocalDate d) {
            Boolean w = workdayOrUnknown(d);
            if (w == null) {
                throw new IllegalStateException("営業日が分からない日付です: " + d);
            }
            return w;
        }

        // ---- 業務年月 ----

        private MonthRule monthRule(YearMonth m) {
            List<MonthRule> rules = def.months().rules();
            MonthRule rule = rules.get(0);
            for (int i = 1; i < rules.size() && !Objects.requireNonNull(rules.get(i).from()).isAfter(m); i++) {
                rule = rules.get(i);
            }
            return rule;
        }

        /** 業務年月 m の締め日 C(m) の取りうる範囲。 */
        private Bound closing(YearMonth m) throws NoWorkdayException {
            LocalDate ex = closingExceptions.get(m);
            if (ex != null) {
                return Bound.exact(ex);
            }
            ClosingRule rule = monthRule(m).closing();
            LocalDate raw = rule.day().isEndOfMonth()
                    ? m.atEndOfMonth()
                    : m.atDay(Math.min(rule.day().day(), m.lengthOfMonth()));
            return switch (rule.adjust()) {
                case NONE -> Bound.exact(raw);
                case PRECEDING -> walk(m, raw, -1);
                case FOLLOWING -> walk(m, raw, 1);
            };
        }

        /**
         * raw から step の向きに最初の営業日を探す。営業日かどうか分からない日は、営業日である場合と
         * そうでない場合の両方を考え、取りうる値の範囲を返す。
         */
        private Bound walk(YearMonth m, LocalDate raw, int step) throws NoWorkdayException {
            LocalDate first = null;
            LocalDate last = null;
            LocalDate d = raw;
            for (int i = 0; i <= ADJUST_SEARCH_LIMIT; i++) {
                Boolean w = workdayOrUnknown(d);
                if (w == null) {
                    if (first == null) {
                        first = d;
                    }
                    boolean leaving = step < 0 ? d.isBefore(knownFrom) : d.isAfter(knownTo);
                    if (leaving) {
                        last = step < 0 ? LocalDate.MIN : LocalDate.MAX;
                        break;
                    }
                } else if (w) {
                    if (first == null) {
                        first = d;
                    }
                    last = d;
                    break;
                }
                d = d.plusDays(step);
            }
            if (first == null || last == null) {
                throw new NoWorkdayException("業務年月 " + m + " の締め日を補正する営業日が " + raw + " から "
                        + ADJUST_SEARCH_LIMIT + " 日以内に見つかりません");
            }
            return step < 0 ? new Bound(last, first) : new Bound(first, last);
        }

        /**
         * 有効範囲を含む業務年月の締め日を求め、検証する。
         *
         * @param bounds 締め日を詰める（先頭は有効範囲の初日より前、末尾は有効範囲の末日以降）
         * @return bounds の先頭に対応する業務年月。エラーなら null
         */
        private @Nullable YearMonth buildMonthBoundaries(List<Bound> bounds) {
            LocalDate from = def.coverage().from();
            LocalDate to = def.coverage().to();
            try {
                // 締め日が有効範囲の初日より前になりうる業務年月まで遡る。締め日の候補が初日にかかる場合は、
                // 初日がどの業務年月に属するか確定しないので、下のループで「確定できません」と報告する。
                YearMonth m = YearMonth.from(from).minusMonths(1);
                Bound b = closing(m);
                int guard = 0;
                while (!b.lo().isBefore(from)) {
                    if (++guard > MONTH_SEARCH_LIMIT) {
                        error("months", "有効範囲の初日 " + from + " より前に締め日がある業務年月が見つかりません");
                        return null;
                    }
                    m = m.minusMonths(1);
                    b = closing(m);
                }
                if (!b.hi().isBefore(from)) {
                    error("months", "業務年月 " + m + " の締め日が、有効範囲外の営業日に依存するため確定できません（候補: "
                            + b + "）。有効範囲を調整するか、months.exceptions で締め日を指定してください");
                    return null;
                }
                YearMonth base = m;
                bounds.add(b);

                // 締め日が有効範囲の末日以降になる業務年月まで進める。
                long limit = ChronoUnit.MONTHS.between(base, YearMonth.from(to)) + MONTH_SEARCH_LIMIT;
                for (long i = 0; ; i++) {
                    if (i > limit) {
                        error("months", "有効範囲の末日 " + to + " 以降に締め日がある業務年月が見つかりません");
                        return null;
                    }
                    YearMonth prevMonth = m;
                    Bound prev = bounds.get(bounds.size() - 1);
                    m = m.plusMonths(1);
                    b = closing(m);

                    if (b.hi().isBefore(from)) {
                        if (bounds.size() > 1 || !b.hi().isAfter(prev.lo())) {
                            monotonicError(prevMonth, prev, m, b);
                            return null;
                        }
                        bounds.clear();
                        bounds.add(b);
                        base = m;
                        continue;
                    }
                    if (!b.hi().isAfter(prev.lo())) {
                        monotonicError(prevMonth, prev, m, b);
                        return null;
                    }
                    if (!b.lo().isBefore(to)) {
                        bounds.add(b);
                        return base;
                    }
                    if (!b.isExact()) {
                        error("months", "業務年月 " + m + " の締め日が、有効範囲外の営業日に依存するため確定できません（候補: "
                                + b + "）。有効範囲を調整するか、months.exceptions で締め日を指定してください");
                        return null;
                    }
                    bounds.add(b);
                }
            } catch (NoWorkdayException e) {
                error("months", String.valueOf(e.getMessage()));
                return null;
            }
        }

        private void monotonicError(YearMonth m1, Bound c1, YearMonth m2, Bound c2) {
            error("months", "締め日が厳密に増加していません: 業務年月 " + m1 + " の締め日 " + c1
                    + "、業務年月 " + m2 + " の締め日 " + c2);
        }

        // ---- 業務年 ----

        private void validateYears(int[] ruleFrom, int[] ruleStartMonth) {
            int y0 = def.coverage().from().getYear() - 1;
            int y1 = def.coverage().to().getYear() + 1;
            for (int y = y0; y < y1; y++) {
                YearMonth s0 = YearMonth.of(y, CompiledCalendar.startMonthOf(y, ruleFrom, ruleStartMonth));
                YearMonth s1 = YearMonth.of(y + 1, CompiledCalendar.startMonthOf(y + 1, ruleFrom, ruleStartMonth));
                if (!s0.isBefore(s1)) {
                    error("years", "業務年の開始月が厳密に増加していません: " + y + " 年の " + s0 + "、" + (y + 1) + " 年の " + s1);
                    return;
                }
            }
        }
    }
}
