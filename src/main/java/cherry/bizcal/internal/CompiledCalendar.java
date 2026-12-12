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

import cherry.bizcal.OutOfCoverageException;
import cherry.bizcal.definition.BusinessDateSource;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;

/**
 * 有効範囲分の計算を済ませた、1つのカレンダーの不変な構造。
 *
 * <ul>
 * <li>営業日の判定: 日ごとのビット列（O(1)）</li>
 * <li>営業日数: 営業日数の累積和（O(1)）</li>
 * <li>N営業日後・前: 累積和の二分探索（O(log N)）</li>
 * <li>業務年月: 締め日の昇順配列と二分探索（O(log N)）</li>
 * </ul>
 */
public final class CompiledCalendar {

    private final String id;
    private final ZoneId timezone;
    private final BusinessDateSource businessDateSource;
    private final LocalTime dayStart;

    private final LocalDate from;
    private final LocalDate to;
    private final long fromEpochDay;
    private final int days;

    /** ビット i が立っていれば from + i 日は営業日。 */
    private final long[] workdayBits;
    /** cumulative[i] = [from, from + i) の営業日数。長さは days + 1。 */
    private final int[] cumulative;

    /** 締め日の配列の先頭に対応する業務年月。 */
    private final YearMonth monthBase;
    /** 業務年月 monthBase + k の締め日。確定できない場合（有効範囲外）は null。 */
    private final @Nullable LocalDate[] closings;
    /**
     * 二分探索用の締め日（エポック日）。先頭は有効範囲より前、末尾は有効範囲の末日以降であることだけが
     * 分かっていればよいので、確定できない場合は番兵値を入れる。
     */
    private final long[] closingKeys;

    /** 業務年の規則の適用開始年（先頭は Integer.MIN_VALUE）。 */
    private final int[] yearRuleFrom;
    /** 業務年の規則の開始月。 */
    private final int[] yearRuleStartMonth;

    CompiledCalendar(String id, ZoneId timezone, BusinessDateSource businessDateSource, LocalTime dayStart,
            LocalDate from, LocalDate to, long[] workdayBits, int[] cumulative,
            YearMonth monthBase, @Nullable LocalDate[] closings, long[] closingKeys,
            int[] yearRuleFrom, int[] yearRuleStartMonth) {
        this.id = id;
        this.timezone = timezone;
        this.businessDateSource = businessDateSource;
        this.dayStart = dayStart;
        this.from = from;
        this.to = to;
        this.fromEpochDay = from.toEpochDay();
        this.days = Math.toIntExact(to.toEpochDay() - fromEpochDay + 1);
        this.workdayBits = workdayBits;
        this.cumulative = cumulative;
        this.monthBase = monthBase;
        this.closings = closings;
        this.closingKeys = closingKeys;
        this.yearRuleFrom = yearRuleFrom;
        this.yearRuleStartMonth = yearRuleStartMonth;
    }

    public String id() {
        return id;
    }

    public ZoneId timezone() {
        return timezone;
    }

    public BusinessDateSource businessDateSource() {
        return businessDateSource;
    }

    public LocalTime dayStart() {
        return dayStart;
    }

    public LocalDate coverageFrom() {
        return from;
    }

    public LocalDate coverageTo() {
        return to;
    }

    // ---- 構造の大きさ ----

    /**
     * 計算済み構造の大きさ。
     *
     * @param days              有効範囲の日数 N
     * @param workdayBitsBytes  営業日のビット列のバイト数（⌈N / 64⌉ × 8）
     * @param cumulativeBytes   営業日数の累積和のバイト数（(N + 1) × 4）
     * @param boundaryCount     業務年月の境界（締め日）の数
     */
    public record Footprint(int days, long workdayBitsBytes, long cumulativeBytes, int boundaryCount) {
    }

    /** 計算済み構造の大きさを返す。配列の要素の分だけを数え、オブジェクトのヘッダーなどは含まない。 */
    public Footprint footprint() {
        return new Footprint(days, workdayBits.length * 8L, cumulative.length * 4L, closings.length);
    }

    // ---- 営業日 ----

    public boolean isWorkday(LocalDate date) {
        return bit(index(date));
    }

    public LocalDate adjust(LocalDate date, cherry.bizcal.AdjustMethod method) {
        return switch (method) {
            case NONE -> {
                index(date);
                yield date;
            }
            case FOLLOWING -> next(date, 1);
            case PRECEDING -> previous(date, 1);
        };
    }

    /** count(f, t)。 */
    public int count(LocalDate f, LocalDate t) {
        int fi = index(f);
        int ti = index(t);
        if (fi > ti) {
            return 0;
        }
        return cumulative[ti + 1] - cumulative[fi];
    }

    /** next(f, n) = min{ t ≥ f | count(f, t) = n }。 */
    public LocalDate next(LocalDate f, int n) {
        int fi = index(f);
        long target = (long) cumulative[fi] + n;
        // cumulative[k] >= target となる最小の k（fi + 1 ≤ k ≤ days）
        int lo = fi + 1;
        int hi = days;
        if (target > cumulative[days]) {
            throw outOfCoverage(f + " から " + n + " 番目の営業日が有効範囲を超えます");
        }
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (cumulative[mid] >= target) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return date(lo - 1);
    }

    /** previous(f, n) = max{ t ≤ f | count(t, f) = n }。 */
    public LocalDate previous(LocalDate f, int n) {
        int fi = index(f);
        long target = (long) cumulative[fi + 1] - n;
        if (target < 0) {
            throw outOfCoverage(f + " から過去へ " + n + " 番目の営業日が有効範囲を超えます");
        }
        // cumulative[k] <= target となる最大の k（0 ≤ k ≤ fi）
        int lo = 0;
        int hi = fi;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (cumulative[mid] <= target) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return date(lo);
    }

    // ---- 業務年月 ----

    public YearMonth yearMonth(LocalDate date) {
        index(date);
        long key = date.toEpochDay();
        // closingKeys[k] >= key となる最小の k（先頭は必ず key 未満、末尾は必ず key 以上）
        int lo = 1;
        int hi = closingKeys.length - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (closingKeys[mid] >= key) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return monthBase.plusMonths(lo);
    }

    public LocalDate firstDayOfYearMonth(YearMonth month) {
        int k = monthIndex(month);
        LocalDate previousClosing = k < 1 || k >= closings.length ? null : closings[k - 1];
        if (previousClosing == null) {
            throw outOfCoverage("業務年月 " + month + " の初日が有効範囲外です");
        }
        LocalDate first = previousClosing.plusDays(1);
        if (!inCoverage(first)) {
            throw outOfCoverage("業務年月 " + month + " の初日 " + first + " が有効範囲外です");
        }
        return first;
    }

    public LocalDate lastDayOfYearMonth(YearMonth month) {
        int k = monthIndex(month);
        LocalDate last = k < 0 || k >= closings.length ? null : closings[k];
        if (last == null) {
            throw outOfCoverage("業務年月 " + month + " の末日が有効範囲外です");
        }
        if (!inCoverage(last)) {
            throw outOfCoverage("業務年月 " + month + " の末日 " + last + " が有効範囲外です");
        }
        return last;
    }

    // ---- 業務年 ----

    /** 業務年 Y の開始月 S(Y)。 */
    public YearMonth startOfYear(int year) {
        return YearMonth.of(year, startMonthOf(year, yearRuleFrom, yearRuleStartMonth));
    }

    public Year year(LocalDate date) {
        YearMonth month = yearMonth(date);
        int y = month.getYear();
        return Year.of(month.isBefore(startOfYear(y)) ? y - 1 : y);
    }

    public LocalDate firstDayOfYear(Year year) {
        try {
            return firstDayOfYearMonth(startOfYear(year.getValue()));
        } catch (OutOfCoverageException e) {
            throw outOfCoverage("業務年 " + year + " の初日が有効範囲外です");
        }
    }

    public LocalDate lastDayOfYear(Year year) {
        try {
            return lastDayOfYearMonth(startOfYear(year.getValue() + 1).minusMonths(1));
        } catch (OutOfCoverageException e) {
            throw outOfCoverage("業務年 " + year + " の末日が有効範囲外です");
        }
    }

    static int startMonthOf(int year, int[] ruleFrom, int[] ruleStartMonth) {
        int k = 0;
        for (int i = 1; i < ruleFrom.length && ruleFrom[i] <= year; i++) {
            k = i;
        }
        return ruleStartMonth[k];
    }

    // ---- 補助 ----

    private boolean inCoverage(LocalDate date) {
        return !date.isBefore(from) && !date.isAfter(to);
    }

    private int index(LocalDate date) {
        long i = date.toEpochDay() - fromEpochDay;
        if (i < 0 || i >= days) {
            throw outOfCoverage("日付 " + date + " が有効範囲外です");
        }
        return (int) i;
    }

    private LocalDate date(int index) {
        return LocalDate.ofEpochDay(fromEpochDay + index);
    }

    private boolean bit(int index) {
        return (workdayBits[index >>> 6] & (1L << index)) != 0;
    }

    private int monthIndex(YearMonth month) {
        long k = ChronoUnit.MONTHS.between(monthBase, month);
        return k < Integer.MIN_VALUE || k > Integer.MAX_VALUE ? -1 : (int) k;
    }

    private OutOfCoverageException outOfCoverage(String detail) {
        return new OutOfCoverageException(id, from, to, detail);
    }
}
