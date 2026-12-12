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
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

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
import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.spi.CalendarSource;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * 乱数で作った定義について、仕様書の不変条件が有効範囲内のすべての日付で成り立つことを確かめる。
 * 営業日の計算は素朴な参照実装と突き合わせる。
 */
class InvariantTest {

    /** 乱数で作る定義の件数。ミューテーションテストでは system property で減らす。 */
    private static final int CASES = Integer.getInteger("bizcal.invariant.cases", 300);
    private static final AtomicInteger accepted = new AtomicInteger();

    @AfterAll
    static void enoughCases() {
        // 乱数の定義の多くが検証を通り、実際に性質を確かめていること
        assertThat(accepted.get()).isGreaterThan(CASES / 2);
    }

    @TestFactory
    Stream<DynamicTest> invariants() {
        return IntStream.range(0, CASES).mapToObj(seed -> dynamicTest("seed=" + seed, () -> check(seed)));
    }

    /** 乱数で作った定義と、その素朴な参照実装。 */
    private static final class Model {
        final Random rnd;
        LocalDate from;
        LocalDate to;
        DateRange hsCoverage;
        /** 休日セットの和集合（参照実装が使う）。 */
        final Set<LocalDate> holidays = new HashSet<>();
        final Set<LocalDate> holidaysA = new HashSet<>();
        final Set<LocalDate> holidaysB = new HashSet<>();
        /** 2つ目の休日セットの有効範囲。1つ目より広い（営業日が分かる範囲は共通部分になる）。 */
        DateRange hsCoverageB;
        final Set<DayOfWeek> weekdays = EnumSet.noneOf(DayOfWeek.class);
        final Map<LocalDate, Boolean> exceptions = new HashMap<>();
        final List<MonthRule> monthRules = new ArrayList<>();
        final Map<YearMonth, LocalDate> closingExceptions = new HashMap<>();
        final List<YearRule> yearRules = new ArrayList<>();

        Model(long seed) {
            rnd = new Random(seed);
            from = LocalDate.of(2020, 1, 1).plusDays(rnd.nextInt(730));
            to = from.plusDays(200 + rnd.nextInt(1300));
            int margin = rnd.nextInt(4) == 0 ? 0 : rnd.nextInt(60);
            hsCoverage = new DateRange(from.minusDays(margin), to.plusDays(margin));
            int extra = rnd.nextInt(30);
            hsCoverageB = new DateRange(hsCoverage.from().minusDays(extra), hsCoverage.to().plusDays(extra));
            for (LocalDate d = hsCoverage.from(); !d.isAfter(hsCoverage.to()); d = d.plusDays(1)) {
                if (rnd.nextInt(20) == 0) {
                    holidays.add(d);
                    // 2つの休日セットに振り分ける（両方に入る日もある）
                    int which = rnd.nextInt(3);
                    if (which != 1) {
                        holidaysA.add(d);
                    }
                    if (which != 0) {
                        holidaysB.add(d);
                    }
                }
                if (rnd.nextInt(80) == 0) {
                    exceptions.put(d, rnd.nextBoolean());
                }
            }
            for (DayOfWeek dow : DayOfWeek.values()) {
                if (rnd.nextInt(10) < 7) {
                    weekdays.add(dow);
                }
            }
            if (weekdays.isEmpty()) {
                weekdays.add(DayOfWeek.of(1 + rnd.nextInt(7)));
            }
            int ruleCount = 1 + rnd.nextInt(3);
            YearMonth ruleFrom = YearMonth.from(from).plusMonths(rnd.nextInt(6));
            for (int i = 0; i < ruleCount; i++) {
                ClosingDay day = rnd.nextInt(8) == 0 ? ClosingDay.END : ClosingDay.of(1 + rnd.nextInt(31));
                AdjustMethod adjust = List.of(AdjustMethod.NONE, AdjustMethod.FOLLOWING, AdjustMethod.PRECEDING).get(rnd.nextInt(3));
                monthRules.add(new MonthRule(i == 0 ? null : ruleFrom, new ClosingRule(day, adjust)));
                ruleFrom = ruleFrom.plusMonths(1 + rnd.nextInt(18));
            }
            int exCount = rnd.nextInt(3);
            for (int i = 0; i < exCount; i++) {
                YearMonth m = YearMonth.from(from).plusMonths(1 + rnd.nextInt(12));
                closingExceptions.put(m, m.atDay(8 + rnd.nextInt(14)));
            }
            int yearRuleCount = 1 + rnd.nextInt(2);
            int yearFrom = from.getYear() + rnd.nextInt(3);
            for (int i = 0; i < yearRuleCount; i++) {
                yearRules.add(new YearRule(i == 0 ? null : Year.of(yearFrom), 1 + rnd.nextInt(12)));
                yearFrom += 1 + rnd.nextInt(2);
            }
        }

        CalendarDefinitions definitions() {
            var hsA = new HolidaySetDefinition("hs-a", "hs-a", hsCoverage,
                    holidaysA.stream().sorted().map(d -> new Holiday(d, null)).toList());
            var hsB = new HolidaySetDefinition("hs-b", "hs-b", hsCoverageB,
                    holidaysB.stream().sorted().map(d -> new Holiday(d, null)).toList());
            var cal = new CalendarDefinition("cal", "cal", ZoneId.of("Asia/Tokyo"), new DateRange(from, to),
                    new BusinessDateDefinition(BusinessDateSource.CLOCK, null),
                    new WorkdaysDefinition(List.copyOf(weekdays), List.of("hs-a", "hs-b"),
                            exceptions.entrySet().stream().map(e -> new WorkdayException(e.getKey(), e.getValue())).toList()),
                    new MonthsDefinition(monthRules,
                            closingExceptions.entrySet().stream().map(e -> new ClosingException(e.getKey(), e.getValue())).toList()),
                    new YearsDefinition(yearRules));
            return new CalendarDefinitions(List.of(cal), List.of(hsA, hsB));
        }

        /** 参照実装の W(d)。分からなければ null。 */
        @Nullable Boolean workday(LocalDate d) {
            if (exceptions.containsKey(d)) {
                return exceptions.get(d);
            }
            if (!hsCoverage.contains(d)) {
                return null;
            }
            return !holidays.contains(d) && weekdays.contains(d.getDayOfWeek());
        }

        /** 参照実装の C(m)。分からなければ null。 */
        @Nullable LocalDate closing(YearMonth m) {
            if (closingExceptions.containsKey(m)) {
                return closingExceptions.get(m);
            }
            MonthRule rule = monthRules.get(0);
            for (MonthRule r : monthRules) {
                if (r.from() != null && !r.from().isAfter(m)) {
                    rule = r;
                }
            }
            ClosingDay day = rule.closing().day();
            LocalDate d = day.isEndOfMonth() ? m.atEndOfMonth() : m.atDay(Math.min(day.day(), m.lengthOfMonth()));
            int step = switch (rule.closing().adjust()) {
                case NONE -> 0;
                case FOLLOWING -> 1;
                case PRECEDING -> -1;
            };
            if (step == 0) {
                return d;
            }
            for (int i = 0; i < 400; i++, d = d.plusDays(step)) {
                Boolean w = workday(d);
                if (w == null) {
                    return null;
                }
                if (w) {
                    return d;
                }
            }
            return null;
        }

        YearMonth startOfYear(int y) {
            int sm = yearRules.get(0).startMonth();
            for (YearRule r : yearRules) {
                if (r.from() != null && r.from().getValue() <= y) {
                    sm = r.startMonth();
                }
            }
            return YearMonth.of(y, sm);
        }
    }

    private static void check(long seed) {
        Model model = new Model(seed);
        CalendarDefinitions defs = model.definitions();
        CalendarSource source = () -> defs;
        DefaultBizcal b;
        try {
            b = DefaultBizcal.builder().source(source).defaultCalendar("cal").build();
        } catch (CalendarDefinitionException e) {
            // 乱数の締め日の例外による単調性違反や、範囲外に依存する締め日は検証で弾かれてよい
            assertThat(e.getErrors()).allSatisfy(err -> assertThat(err.item()).isIn("months"));
            return;
        }
        accepted.incrementAndGet();

        LocalDate from = model.from;
        LocalDate to = model.to;
        int days = (int) (to.toEpochDay() - from.toEpochDay() + 1);
        boolean[] w = new boolean[days];
        int[] cum = new int[days + 1];
        for (int i = 0; i < days; i++) {
            w[i] = Objects.requireNonNull(model.workday(from.plusDays(i)));
            cum[i + 1] = cum[i] + (w[i] ? 1 : 0);
        }

        for (int i = 0; i < days; i++) {
            LocalDate d = from.plusDays(i);
            // 営業日の判定
            assertThat(b.isWorkday(d)).as("isWorkday(%s)", d).isEqualTo(w[i]);
            assertThat(b.getNumberOfWorkday(from, d)).isEqualTo(cum[i + 1]);
            assertThat(b.getNumberOfWorkday(d, to)).isEqualTo(cum[days] - cum[i]);

            // next / previous と count の整合（不変条件 5）
            for (int n = 1; n <= 4; n++) {
                int target = cum[i] + n;
                if (target <= cum[days]) {
                    LocalDate next = b.getNextWorkday(d, n);
                    assertThat(b.isWorkday(next)).isTrue();
                    assertThat(b.getNumberOfWorkday(d, next)).isEqualTo(n);
                    assertThat(next).isAfterOrEqualTo(d);
                    if (next.isAfter(d)) {
                        assertThat(b.getNumberOfWorkday(d, next.minusDays(1))).isEqualTo(n - 1);
                    }
                } else {
                    final int nn = n;
                    assertThatThrownBy(() -> b.getNextWorkday(d, nn)).isInstanceOf(OutOfCoverageException.class);
                }
                if (cum[i + 1] - n >= 0) {
                    LocalDate prev = b.getPreviousWorkday(d, n);
                    assertThat(b.isWorkday(prev)).isTrue();
                    assertThat(b.getNumberOfWorkday(prev, d)).isEqualTo(n);
                    if (prev.isBefore(d)) {
                        assertThat(b.getNumberOfWorkday(prev.plusDays(1), d)).isEqualTo(n - 1);
                    }
                } else {
                    final int nn = n;
                    assertThatThrownBy(() -> b.getPreviousWorkday(d, nn)).isInstanceOf(OutOfCoverageException.class);
                }
            }

            // 補正（不変条件 6）
            assertThat(b.adjust(d, AdjustMethod.NONE)).isEqualTo(d);
            if (w[i]) {
                assertThat(b.adjust(d, AdjustMethod.FOLLOWING)).isEqualTo(d);
                assertThat(b.adjust(d, AdjustMethod.PRECEDING)).isEqualTo(d);
            } else {
                if (cum[i] < cum[days]) {
                    assertThat(b.isWorkday(b.adjust(d, AdjustMethod.FOLLOWING))).isTrue();
                }
                if (cum[i] > 0) {
                    assertThat(b.isWorkday(b.adjust(d, AdjustMethod.PRECEDING))).isTrue();
                }
            }

            // 業務年月（不変条件 1〜3）
            YearMonth m = b.yearMonth(d);
            LocalDate first = firstOrNull(() -> b.firstDayOfYearMonth(m));
            LocalDate last = firstOrNull(() -> b.lastDayOfYearMonth(m));
            if (first != null) {
                assertThat(first).isBeforeOrEqualTo(d);
                assertThat(b.yearMonth(first)).isEqualTo(m);
                assertThat(b.firstDayOfYearMonth(d)).isEqualTo(first);
                if (first.isAfter(from)) {
                    assertThat(b.yearMonth(first.minusDays(1))).isEqualTo(m.minusMonths(1));
                    assertThat(b.lastDayOfYearMonth(m.minusMonths(1))).isEqualTo(first.minusDays(1));
                }
            } else {
                assertThat(b.yearMonth(from)).isEqualTo(m);
            }
            if (last != null) {
                assertThat(last).isAfterOrEqualTo(d);
                assertThat(b.yearMonth(last)).isEqualTo(m);
                LocalDate ref = model.closing(m);
                if (ref != null) {
                    assertThat(last).as("C(%s)", m).isEqualTo(ref);
                }
                if (last.isBefore(to)) {
                    assertThat(b.firstDayOfYearMonth(m.plusMonths(1))).isEqualTo(last.plusDays(1));
                }
            } else {
                assertThat(b.yearMonth(to)).isEqualTo(m);
            }
            if (i + 1 < days) {
                YearMonth nextM = b.yearMonth(d.plusDays(1));
                assertThat(nextM).isIn(m, m.plusMonths(1));
            }

            // 業務年（不変条件 1〜4）
            Year y = b.year(d);
            assertThat(m).isAfterOrEqualTo(model.startOfYear(y.getValue()));
            assertThat(m).isBefore(model.startOfYear(y.getValue() + 1));
            LocalDate yFirst = firstOrNull(() -> b.firstDayOfYear(y));
            LocalDate yLast = firstOrNull(() -> b.lastDayOfYear(y));
            if (yFirst != null) {
                assertThat(yFirst).isBeforeOrEqualTo(d);
                assertThat(b.year(yFirst)).isEqualTo(y);
                assertThat(yFirst).isEqualTo(b.firstDayOfYearMonth(model.startOfYear(y.getValue())));
                if (yFirst.isAfter(from)) {
                    assertThat(b.lastDayOfYear(y.minusYears(1))).isEqualTo(yFirst.minusDays(1));
                }
            } else {
                assertThat(b.year(from)).isEqualTo(y);
            }
            if (yLast != null) {
                assertThat(yLast).isAfterOrEqualTo(d);
                assertThat(b.year(yLast)).isEqualTo(y);
                assertThat(yLast).isEqualTo(b.lastDayOfYearMonth(model.startOfYear(y.getValue() + 1).minusMonths(1)));
            } else {
                assertThat(b.year(to)).isEqualTo(y);
            }
        }

        // 範囲の外側
        assertThatThrownBy(() -> b.isWorkday(from.minusDays(1))).isInstanceOf(OutOfCoverageException.class);
        assertThatThrownBy(() -> b.yearMonth(to.plusDays(1))).isInstanceOf(OutOfCoverageException.class);
    }

    private interface DateSupplier {
        LocalDate get();
    }

    private static @Nullable LocalDate firstOrNull(DateSupplier s) {
        try {
            return s.get();
        } catch (OutOfCoverageException e) {
            return null;
        }
    }
}
