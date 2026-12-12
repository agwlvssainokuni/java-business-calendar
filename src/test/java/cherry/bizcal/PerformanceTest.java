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

import cherry.bizcal.definition.BusinessDateDefinition;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.definition.ClosingDay;
import cherry.bizcal.definition.ClosingRule;
import cherry.bizcal.definition.DateRange;
import cherry.bizcal.definition.Holiday;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.definition.MonthRule;
import cherry.bizcal.definition.MonthsDefinition;
import cherry.bizcal.definition.WorkdaysDefinition;
import cherry.bizcal.definition.YearRule;
import cherry.bizcal.definition.YearsDefinition;
import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.internal.CalendarCompiler;
import cherry.bizcal.internal.CompiledCalendar;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/**
 * 仕様書の計算量とメモリ量。
 *
 * <ul>
 * <li>メモリ量：有効範囲が10年なら、ビット列は約 0.5 KB、累積和は約 15 KB。構造の大きさから決定的に確かめる。</li>
 * <li>計算量：営業日の判定・営業日数は O(1)、N営業日後・前と業務年月・業務年は O(log N)。
 *     実行時間は環境で揺れるため、同じ問い合わせを有効範囲 1 年と 1000 年のカレンダーで比べ、
 *     比が小さいこと（O(N) なら約 1000 倍になる）を確かめる。</li>
 * </ul>
 */
class PerformanceTest {

    /** 1000 年と 1 年の実行時間の比の上限。O(1)・O(log N) なら数倍以内、O(N) なら約 1000 倍。 */
    private static final double MAX_RATIO = 10.0;

    private static CalendarDefinitions definitions(LocalDate from, LocalDate to) {
        // 平日営業、毎年1月1日が休日、20日締め・前営業日補正、4月開始
        List<Holiday> holidays = new ArrayList<>();
        for (int y = from.getYear(); y <= to.getYear(); y++) {
            holidays.add(new Holiday(LocalDate.of(y, 1, 1), null));
        }
        var hs = new HolidaySetDefinition("hs", "hs", new DateRange(from.minusYears(1), to.plusYears(1)), holidays);
        var cal = new CalendarDefinition("cal", "cal", ZoneId.of("Asia/Tokyo"), new DateRange(from, to),
                new BusinessDateDefinition(BusinessDateSource.CLOCK, null),
                new WorkdaysDefinition(List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), List.of("hs"), List.of()),
                new MonthsDefinition(List.of(new MonthRule(null, new ClosingRule(ClosingDay.of(20), AdjustMethod.PRECEDING))), List.of()),
                new YearsDefinition(List.of(new YearRule(null, 4))));
        return new CalendarDefinitions(List.of(cal), List.of(hs));
    }

    private static CompiledCalendar compile(LocalDate from, LocalDate to) {
        return Objects.requireNonNull(CalendarCompiler.compile(definitions(from, to), false).get("cal"));
    }

    @Test
    void 有効範囲10年のメモリ量() {
        LocalDate from = LocalDate.of(2020, 1, 1);
        LocalDate to = LocalDate.of(2029, 12, 31);
        var fp = compile(from, to).footprint();
        int days = (int) ChronoUnit.DAYS.between(from, to) + 1;
        assertThat(fp.days()).isEqualTo(days).isEqualTo(3653);
        // ビット列：⌈N / 64⌉ × 8 バイト ≒ 0.5 KB
        assertThat(fp.workdayBitsBytes()).isEqualTo((days + 63) / 64 * 8L).isLessThanOrEqualTo(512);
        // 累積和：(N + 1) × 4 バイト ≒ 15 KB
        assertThat(fp.cumulativeBytes()).isEqualTo((days + 1) * 4L).isLessThanOrEqualTo(15 * 1024);
        // 業務年月の境界は月数に比例（10 年 = 120 か月 + 前後）
        assertThat(fp.boundaryCount()).isBetween(121, 123);
    }

    @Test
    void メモリ量は有効範囲の日数に比例する() {
        LocalDate from = LocalDate.of(2000, 1, 1);
        var small = compile(from, from.plusYears(10).minusDays(1)).footprint();
        var large = compile(from, from.plusYears(100).minusDays(1)).footprint();
        double ratio = (double) (large.workdayBitsBytes() + large.cumulativeBytes())
                / (small.workdayBitsBytes() + small.cumulativeBytes());
        assertThat(ratio).isBetween(9.9, 10.1);
    }

    @Test
    void 問い合わせの時間は有効範囲の長さにほぼよらない() {
        LocalDate from = LocalDate.of(1500, 1, 1);
        var small = DefaultBizcal.builder().source(() -> definitions(from, from.plusYears(1).minusDays(1)))
                .defaultCalendar("cal").build();
        var large = DefaultBizcal.builder().source(() -> definitions(from, from.plusYears(1000).minusDays(1)))
                .defaultCalendar("cal").build();
        LocalDate smallLast = from.plusYears(1).minusDays(1);
        LocalDate largeLast = from.plusYears(1000).minusDays(1);

        // 範囲の端から端までを対象にし、線形走査なら範囲の長さに比例して遅くなる問い合わせにする
        record Query(String name, ToIntFunction<Bizcal> small, ToIntFunction<Bizcal> large) {
        }
        List<Query> queries = List.of(
                new Query("isWorkday（O(1)）",
                        b -> b.isWorkday(smallLast) ? 1 : 0, b -> b.isWorkday(largeLast) ? 1 : 0),
                new Query("getNumberOfWorkday（O(1)）",
                        b -> b.getNumberOfWorkday(from, smallLast), b -> b.getNumberOfWorkday(from, largeLast)),
                new Query("getNextWorkday（O(log N)）",
                        b -> b.getNextWorkday(from, 200).getDayOfYear(),
                        b -> b.getNextWorkday(from, 200 * 1000).getDayOfYear()),
                new Query("getPreviousWorkday（O(log N)）",
                        b -> b.getPreviousWorkday(smallLast, 200).getDayOfYear(),
                        b -> b.getPreviousWorkday(largeLast, 200 * 1000).getDayOfYear()),
                new Query("yearMonth（O(log N)）",
                        b -> b.yearMonth(smallLast).getMonthValue(), b -> b.yearMonth(largeLast).getMonthValue()),
                new Query("firstDayOfYear（O(log N)）",
                        b -> b.firstDayOfYear(Year.of(1500)).getDayOfYear(), b -> b.firstDayOfYear(Year.of(2490)).getDayOfYear()));

        for (Query q : queries) {
            long smallNanos = bestOf(() -> run(q.small(), small, Long.MAX_VALUE));
            // 1000 年側は、上限を超えた時点で打ち切る（O(N) の退行があっても試験がすぐ終わるように）
            long budget = (long) (smallNanos * MAX_RATIO);
            long largeNanos = bestOf(() -> run(q.large(), large, budget));
            assertThat(largeNanos).as("%s：1000 年 %s / 1 年 %d ns（上限 %.0f 倍）", q.name(),
                    largeNanos == Long.MAX_VALUE ? "打ち切り" : largeNanos + " ns", smallNanos, MAX_RATIO)
                    .isLessThan(budget);
        }
    }

    private static final int ITERATIONS = 100_000;
    /** 結果を最適化で消されないよう、ここに足し込む。 */
    private static final AtomicLong SINK = new AtomicLong();

    /** ITERATIONS 回の実行時間。budget を超えたら打ち切り、Long.MAX_VALUE を返す。 */
    private static long run(ToIntFunction<Bizcal> query, Bizcal b, long budget) {
        int acc = 0;
        long start = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) {
            acc += query.applyAsInt(b);
            if ((i & 1023) == 1023 && System.nanoTime() - start > budget) {
                return Long.MAX_VALUE;
            }
        }
        long elapsed = System.nanoTime() - start;
        SINK.addAndGet(acc);
        return elapsed;
    }

    /** ウォームアップ 3 回のあと、5 回のうち最短の時間。打ち切られた測定は Long.MAX_VALUE。 */
    private static long bestOf(LongSupplier measure) {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            long t = measure.getAsLong();
            if (i >= 3) {
                best = Math.min(best, t);
            }
        }
        return best == Long.MAX_VALUE ? best : Math.max(best, 1);
    }
}
