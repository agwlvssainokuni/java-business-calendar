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

import cherry.bizcal.AdjustMethod;
import cherry.bizcal.OutOfCoverageException;
import cherry.bizcal.definition.BusinessDateSource;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;

/**
 * 有効範囲分の計算を済ませた、1つのカレンダーの不変な構造。
 *
 * <p>日付と有効範囲の扱い（範囲の検査、日付と番号の変換、範囲外の例外）だけをここで行い、計算は
 * {@link WorkdayIndex}（営業日）・{@link MonthIndex}（業務年月）・{@link YearRules}（業務年）に任せる。</p>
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

    private final WorkdayIndex workdays;
    private final MonthIndex months;
    private final YearRules years;

    CompiledCalendar(String id, ZoneId timezone, BusinessDateSource businessDateSource, LocalTime dayStart,
            LocalDate from, LocalDate to, WorkdayIndex workdays, MonthIndex months, YearRules years) {
        this.id = id;
        this.timezone = timezone;
        this.businessDateSource = businessDateSource;
        this.dayStart = dayStart;
        this.from = from;
        this.to = to;
        this.fromEpochDay = from.toEpochDay();
        this.days = Math.toIntExact(to.toEpochDay() - fromEpochDay + 1);
        this.workdays = workdays;
        this.months = months;
        this.years = years;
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
        return new Footprint(days, workdays.bitsBytes(), workdays.cumulativeBytes(), months.boundaryCount());
    }

    // ---- 営業日 ----

    public boolean isWorkday(LocalDate date) {
        return workdays.isWorkday(index(date));
    }

    public LocalDate adjust(LocalDate date, AdjustMethod method) {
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
        return workdays.count(index(f), index(t));
    }

    /** next(f, n) = min{ t ≥ f | count(f, t) = n }。 */
    public LocalDate next(LocalDate f, int n) {
        int t = workdays.next(index(f), n);
        if (t < 0) {
            throw outOfCoverage(f + " から " + n + " 番目の営業日が有効範囲を超えます");
        }
        return date(t);
    }

    /** previous(f, n) = max{ t ≤ f | count(t, f) = n }。 */
    public LocalDate previous(LocalDate f, int n) {
        int t = workdays.previous(index(f), n);
        if (t < 0) {
            throw outOfCoverage(f + " から過去へ " + n + " 番目の営業日が有効範囲を超えます");
        }
        return date(t);
    }

    // ---- 業務年月 ----

    public YearMonth yearMonth(LocalDate date) {
        index(date);
        return months.monthOf(date);
    }

    public LocalDate firstDayOfYearMonth(YearMonth month) {
        LocalDate previousClosing = months.closing(month.minusMonths(1));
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
        LocalDate last = months.closing(month);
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
        return years.startOf(year);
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

    private OutOfCoverageException outOfCoverage(String detail) {
        return new OutOfCoverageException(id, from, to, detail);
    }
}
