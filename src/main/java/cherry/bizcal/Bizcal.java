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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;

/**
 * 業務上の時間に関する問い合わせの窓口。
 *
 * <p>すべての問い合わせに、先頭引数 {@code String name}（カレンダー名）を取る版と取らない版がある。</p>
 * <ol>
 * <li>カレンダー名を省略すると、標準カレンダーを使う。</li>
 * <li>日付・起点日を省略すると、そのカレンダーの業務日付 {@link #today(String)} を使う
 *     （{@code today} / {@code now} を除く）。業務日付は呼び出しの中で1回だけ取得する。</li>
 * <li>{@code getNumberOfWorkday} の終点日は省略できない。</li>
 * </ol>
 *
 * <p>いずれも参照だけで副作用はなく、インスタンスは複数のスレッドから同時に使える。</p>
 *
 * <h2>異常系</h2>
 * <ul>
 * <li>未定義のカレンダー名: {@link CalendarNotFoundException}</li>
 * <li>有効範囲外の日付、または結果が有効範囲外: {@link OutOfCoverageException}</li>
 * <li>n &lt; 1、null の引数: {@link IllegalArgumentException}</li>
 * <li>{@code managed} の業務日付を取得できない: {@link BusinessDateUnavailableException}</li>
 * </ul>
 */
public interface Bizcal {

    // ---- 業務日付・業務日時 ----

    /** 標準カレンダーの業務日付。 */
    LocalDate today();

    /** 業務日付。 */
    LocalDate today(String name);

    /** 標準カレンダーの業務日時。 */
    LocalDateTime now();

    /** 業務日時。 */
    LocalDateTime now(String name);

    // ---- 業務年月 ----

    /** 業務日付を含む業務年月。 */
    YearMonth yearMonth();

    /** 日付を含む業務年月。 */
    YearMonth yearMonth(LocalDate date);

    YearMonth yearMonth(String name);

    YearMonth yearMonth(String name, LocalDate date);

    /** 業務日付を含む業務年月の初日。 */
    LocalDate firstDayOfYearMonth();

    /** 日付を含む業務年月の初日。 */
    LocalDate firstDayOfYearMonth(LocalDate date);

    /** 業務年月の初日。 */
    LocalDate firstDayOfYearMonth(YearMonth yearMonth);

    LocalDate firstDayOfYearMonth(String name);

    LocalDate firstDayOfYearMonth(String name, LocalDate date);

    LocalDate firstDayOfYearMonth(String name, YearMonth yearMonth);

    /** 業務日付を含む業務年月の末日（締め日）。 */
    LocalDate lastDayOfYearMonth();

    /** 日付を含む業務年月の末日（締め日）。 */
    LocalDate lastDayOfYearMonth(LocalDate date);

    /** 業務年月の末日（締め日）。 */
    LocalDate lastDayOfYearMonth(YearMonth yearMonth);

    LocalDate lastDayOfYearMonth(String name);

    LocalDate lastDayOfYearMonth(String name, LocalDate date);

    LocalDate lastDayOfYearMonth(String name, YearMonth yearMonth);

    // ---- 業務年 ----

    /** 業務日付を含む業務年。 */
    Year year();

    /** 日付を含む業務年。 */
    Year year(LocalDate date);

    Year year(String name);

    Year year(String name, LocalDate date);

    /** 業務日付を含む業務年の初日。 */
    LocalDate firstDayOfYear();

    /** 日付を含む業務年の初日。 */
    LocalDate firstDayOfYear(LocalDate date);

    /** 業務年の初日。 */
    LocalDate firstDayOfYear(Year year);

    LocalDate firstDayOfYear(String name);

    LocalDate firstDayOfYear(String name, LocalDate date);

    LocalDate firstDayOfYear(String name, Year year);

    /** 業務日付を含む業務年の末日。 */
    LocalDate lastDayOfYear();

    /** 日付を含む業務年の末日。 */
    LocalDate lastDayOfYear(LocalDate date);

    /** 業務年の末日。 */
    LocalDate lastDayOfYear(Year year);

    LocalDate lastDayOfYear(String name);

    LocalDate lastDayOfYear(String name, LocalDate date);

    LocalDate lastDayOfYear(String name, Year year);

    // ---- 営業日 ----

    /** 業務日付が営業日なら {@code true}。 */
    boolean isWorkday();

    /** 日付が営業日なら {@code true}。 */
    boolean isWorkday(LocalDate date);

    boolean isWorkday(String name);

    boolean isWorkday(String name, LocalDate date);

    /** 業務日付を補正する。 */
    LocalDate adjust(AdjustMethod method);

    /**
     * 日付を補正する。
     *
     * <ul>
     * <li>{@code NONE}: 常に date</li>
     * <li>{@code FOLLOWING}: date が営業日なら date、休業日なら翌営業日（= next(date, 1)）</li>
     * <li>{@code PRECEDING}: date が営業日なら date、休業日なら前営業日（= previous(date, 1)）</li>
     * </ul>
     */
    LocalDate adjust(LocalDate date, AdjustMethod method);

    LocalDate adjust(String name, AdjustMethod method);

    LocalDate adjust(String name, LocalDate date, AdjustMethod method);

    /** 業務日付から終点日まで（両端を含む）の営業日数。 */
    int getNumberOfWorkday(LocalDate to);

    /**
     * 起点日から終点日まで（両端を含む）の営業日数。from &gt; to なら 0。
     */
    int getNumberOfWorkday(LocalDate from, LocalDate to);

    int getNumberOfWorkday(String name, LocalDate to);

    int getNumberOfWorkday(String name, LocalDate from, LocalDate to);

    /** 業務日付から数えて n 番目の営業日。 */
    LocalDate getNextWorkday(int n);

    /**
     * 起点日から数えて n 番目の営業日（n ≥ 1）。起点日が営業日なら n = 1 で起点日自身、
     * 休業日なら n = 1 で翌営業日を返す。
     */
    LocalDate getNextWorkday(LocalDate from, int n);

    LocalDate getNextWorkday(String name, int n);

    LocalDate getNextWorkday(String name, LocalDate from, int n);

    /** 業務日付から過去へ数えて n 番目の営業日。 */
    LocalDate getPreviousWorkday(int n);

    /**
     * 起点日から過去へ数えて n 番目の営業日（n ≥ 1）。起点日が営業日なら n = 1 で起点日自身、
     * 休業日なら n = 1 で前営業日を返す。
     */
    LocalDate getPreviousWorkday(LocalDate from, int n);

    LocalDate getPreviousWorkday(String name, int n);

    LocalDate getPreviousWorkday(String name, LocalDate from, int n);
}
