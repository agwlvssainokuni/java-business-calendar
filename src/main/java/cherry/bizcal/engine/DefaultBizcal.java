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

package cherry.bizcal.engine;

import cherry.bizcal.AdjustMethod;
import cherry.bizcal.Bizcal;
import cherry.bizcal.BizcalListener;
import cherry.bizcal.ReloadResult;
import cherry.bizcal.internal.CompiledCalendar;
import cherry.bizcal.spi.BusinessDateStore;
import cherry.bizcal.spi.CalendarSource;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/**
 * {@link Bizcal} の標準実装。
 *
 * <p>定義は読み込んだ時点で検証し、有効範囲分の計算を済ませた不変のスナップショットに変換する。
 * 問い合わせはスナップショットだけを参照し、I/O を伴わない（{@code managed} 方式の業務日付の取得を除く）。
 * 1回の問い合わせは、途中で差し替えが起きても、最初に取得した同じスナップショットだけで計算する。</p>
 *
 * <pre>{@code
 * DefaultBizcal bizcal = DefaultBizcal.builder()
 *         .source(new YamlCalendarSource(Path.of("conf/bizcal")))
 *         .defaultCalendar("tokyo-head")
 *         .reloadInterval(Duration.ofMinutes(5))
 *         .build();
 * }</pre>
 */
public final class DefaultBizcal implements Bizcal, AutoCloseable {

    private final String defaultCalendar;
    private final BusinessDateResolver businessDates;
    private final SnapshotHolder snapshots;

    private DefaultBizcal(Builder b) {
        this.defaultCalendar = requireArg(b.defaultCalendar, "defaultCalendar");
        this.businessDates = new BusinessDateResolver(b.clock, b.businessDateStore);
        this.snapshots = new SnapshotHolder(requireArg(b.source, "source"), defaultCalendar,
                businessDates.storeAvailable(), b.listeners, b.reloadInterval);
    }

    /** ビルダーを作る。 */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 定義を読み直す。変更がなければ読み直さない。
     *
     * <p>検証に失敗した場合は直前のスナップショットを使い続け、失敗の内容をログとリスナーで知らせる。
     * 読み直し中も問い合わせは止まらない。</p>
     *
     * @return 結果
     */
    public ReloadResult reload() {
        return snapshots.reload();
    }

    /** 一定間隔の変更確認を止める。 */
    @Override
    public void close() {
        snapshots.close();
    }

    // ---- 補助 ----

    private CompiledCalendar calendar(String name) {
        return snapshots.calendar(requireArg(name, "name"));
    }

    private LocalDate today(CompiledCalendar c) {
        return businessDates.today(c);
    }

    private LocalDateTime now(CompiledCalendar c) {
        return businessDates.now(c);
    }

    private static <T> T requireArg(@Nullable T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " が null です");
        }
        return value;
    }

    private static void requirePositive(int n) {
        if (n < 1) {
            throw new IllegalArgumentException("営業日数は 1 以上で指定してください: " + n);
        }
    }

    // ---- 問い合わせ ----
    //
    // 名前なし版は、標準カレンダーの名前で名前あり版に委ねる。
    // 名前あり版は、スナップショットからカレンダーを1回だけ取得して計算する。
    // 日付を省略した版は onToday で、同じカレンダーから業務日付を1回だけ取得して計算する。

    /** カレンダーを1回だけ取得し、その業務日付で計算する。 */
    private <R> R onToday(String name, BiFunction<CompiledCalendar, LocalDate, R> query) {
        CompiledCalendar c = calendar(name);
        return query.apply(c, today(c));
    }

    private static LocalDate firstDayOfYearMonth(CompiledCalendar c, LocalDate date) {
        return c.firstDayOfYearMonth(c.yearMonth(date));
    }

    private static LocalDate lastDayOfYearMonth(CompiledCalendar c, LocalDate date) {
        return c.lastDayOfYearMonth(c.yearMonth(date));
    }

    private static LocalDate firstDayOfYear(CompiledCalendar c, LocalDate date) {
        return c.firstDayOfYear(c.year(date));
    }

    private static LocalDate lastDayOfYear(CompiledCalendar c, LocalDate date) {
        return c.lastDayOfYear(c.year(date));
    }

    // 業務日付・業務日時

    @Override
    public LocalDate today() {
        return today(defaultCalendar);
    }

    @Override
    public LocalDate today(String name) {
        return today(calendar(name));
    }

    @Override
    public LocalDateTime now() {
        return now(defaultCalendar);
    }

    @Override
    public LocalDateTime now(String name) {
        return now(calendar(name));
    }

    // 業務年月

    @Override
    public YearMonth yearMonth() {
        return yearMonth(defaultCalendar);
    }

    @Override
    public YearMonth yearMonth(LocalDate date) {
        return yearMonth(defaultCalendar, date);
    }

    @Override
    public YearMonth yearMonth(String name) {
        return onToday(name, CompiledCalendar::yearMonth);
    }

    @Override
    public YearMonth yearMonth(String name, LocalDate date) {
        requireArg(date, "date");
        return calendar(name).yearMonth(date);
    }

    @Override
    public LocalDate firstDayOfYearMonth() {
        return firstDayOfYearMonth(defaultCalendar);
    }

    @Override
    public LocalDate firstDayOfYearMonth(LocalDate date) {
        return firstDayOfYearMonth(defaultCalendar, date);
    }

    @Override
    public LocalDate firstDayOfYearMonth(YearMonth yearMonth) {
        return firstDayOfYearMonth(defaultCalendar, yearMonth);
    }

    @Override
    public LocalDate firstDayOfYearMonth(String name) {
        return onToday(name, DefaultBizcal::firstDayOfYearMonth);
    }

    @Override
    public LocalDate firstDayOfYearMonth(String name, LocalDate date) {
        requireArg(date, "date");
        return firstDayOfYearMonth(calendar(name), date);
    }

    @Override
    public LocalDate firstDayOfYearMonth(String name, YearMonth yearMonth) {
        requireArg(yearMonth, "yearMonth");
        return calendar(name).firstDayOfYearMonth(yearMonth);
    }

    @Override
    public LocalDate lastDayOfYearMonth() {
        return lastDayOfYearMonth(defaultCalendar);
    }

    @Override
    public LocalDate lastDayOfYearMonth(LocalDate date) {
        return lastDayOfYearMonth(defaultCalendar, date);
    }

    @Override
    public LocalDate lastDayOfYearMonth(YearMonth yearMonth) {
        return lastDayOfYearMonth(defaultCalendar, yearMonth);
    }

    @Override
    public LocalDate lastDayOfYearMonth(String name) {
        return onToday(name, DefaultBizcal::lastDayOfYearMonth);
    }

    @Override
    public LocalDate lastDayOfYearMonth(String name, LocalDate date) {
        requireArg(date, "date");
        return lastDayOfYearMonth(calendar(name), date);
    }

    @Override
    public LocalDate lastDayOfYearMonth(String name, YearMonth yearMonth) {
        requireArg(yearMonth, "yearMonth");
        return calendar(name).lastDayOfYearMonth(yearMonth);
    }

    // 業務年

    @Override
    public Year year() {
        return year(defaultCalendar);
    }

    @Override
    public Year year(LocalDate date) {
        return year(defaultCalendar, date);
    }

    @Override
    public Year year(String name) {
        return onToday(name, CompiledCalendar::year);
    }

    @Override
    public Year year(String name, LocalDate date) {
        requireArg(date, "date");
        return calendar(name).year(date);
    }

    @Override
    public LocalDate firstDayOfYear() {
        return firstDayOfYear(defaultCalendar);
    }

    @Override
    public LocalDate firstDayOfYear(LocalDate date) {
        return firstDayOfYear(defaultCalendar, date);
    }

    @Override
    public LocalDate firstDayOfYear(Year year) {
        return firstDayOfYear(defaultCalendar, year);
    }

    @Override
    public LocalDate firstDayOfYear(String name) {
        return onToday(name, DefaultBizcal::firstDayOfYear);
    }

    @Override
    public LocalDate firstDayOfYear(String name, LocalDate date) {
        requireArg(date, "date");
        return firstDayOfYear(calendar(name), date);
    }

    @Override
    public LocalDate firstDayOfYear(String name, Year year) {
        requireArg(year, "year");
        return calendar(name).firstDayOfYear(year);
    }

    @Override
    public LocalDate lastDayOfYear() {
        return lastDayOfYear(defaultCalendar);
    }

    @Override
    public LocalDate lastDayOfYear(LocalDate date) {
        return lastDayOfYear(defaultCalendar, date);
    }

    @Override
    public LocalDate lastDayOfYear(Year year) {
        return lastDayOfYear(defaultCalendar, year);
    }

    @Override
    public LocalDate lastDayOfYear(String name) {
        return onToday(name, DefaultBizcal::lastDayOfYear);
    }

    @Override
    public LocalDate lastDayOfYear(String name, LocalDate date) {
        requireArg(date, "date");
        return lastDayOfYear(calendar(name), date);
    }

    @Override
    public LocalDate lastDayOfYear(String name, Year year) {
        requireArg(year, "year");
        return calendar(name).lastDayOfYear(year);
    }

    // 営業日

    @Override
    public boolean isWorkday() {
        return isWorkday(defaultCalendar);
    }

    @Override
    public boolean isWorkday(LocalDate date) {
        return isWorkday(defaultCalendar, date);
    }

    @Override
    public boolean isWorkday(String name) {
        return onToday(name, CompiledCalendar::isWorkday);
    }

    @Override
    public boolean isWorkday(String name, LocalDate date) {
        requireArg(date, "date");
        return calendar(name).isWorkday(date);
    }

    @Override
    public LocalDate adjust(AdjustMethod method) {
        return adjust(defaultCalendar, method);
    }

    @Override
    public LocalDate adjust(LocalDate date, AdjustMethod method) {
        return adjust(defaultCalendar, date, method);
    }

    @Override
    public LocalDate adjust(String name, AdjustMethod method) {
        requireArg(method, "method");
        return onToday(name, (c, today) -> c.adjust(today, method));
    }

    @Override
    public LocalDate adjust(String name, LocalDate date, AdjustMethod method) {
        requireArg(date, "date");
        requireArg(method, "method");
        return calendar(name).adjust(date, method);
    }

    @Override
    public int getNumberOfWorkday(LocalDate to) {
        return getNumberOfWorkday(defaultCalendar, to);
    }

    @Override
    public int getNumberOfWorkday(LocalDate from, LocalDate to) {
        return getNumberOfWorkday(defaultCalendar, from, to);
    }

    @Override
    public int getNumberOfWorkday(String name, LocalDate to) {
        requireArg(to, "to");
        return onToday(name, (c, today) -> c.count(today, to));
    }

    @Override
    public int getNumberOfWorkday(String name, LocalDate from, LocalDate to) {
        requireArg(from, "from");
        requireArg(to, "to");
        return calendar(name).count(from, to);
    }

    @Override
    public LocalDate getNextWorkday(int n) {
        return getNextWorkday(defaultCalendar, n);
    }

    @Override
    public LocalDate getNextWorkday(LocalDate from, int n) {
        return getNextWorkday(defaultCalendar, from, n);
    }

    @Override
    public LocalDate getNextWorkday(String name, int n) {
        requirePositive(n);
        return onToday(name, (c, today) -> c.next(today, n));
    }

    @Override
    public LocalDate getNextWorkday(String name, LocalDate from, int n) {
        requireArg(from, "from");
        requirePositive(n);
        return calendar(name).next(from, n);
    }

    @Override
    public LocalDate getPreviousWorkday(int n) {
        return getPreviousWorkday(defaultCalendar, n);
    }

    @Override
    public LocalDate getPreviousWorkday(LocalDate from, int n) {
        return getPreviousWorkday(defaultCalendar, from, n);
    }

    @Override
    public LocalDate getPreviousWorkday(String name, int n) {
        requirePositive(n);
        return onToday(name, (c, today) -> c.previous(today, n));
    }

    @Override
    public LocalDate getPreviousWorkday(String name, LocalDate from, int n) {
        requireArg(from, "from");
        requirePositive(n);
        return calendar(name).previous(from, n);
    }

    // ---- ビルダー ----

    /** {@link DefaultBizcal} のビルダー。 */
    public static final class Builder {

        private @Nullable CalendarSource source;
        private @Nullable String defaultCalendar;
        private @Nullable BusinessDateStore businessDateStore;
        private Clock clock = Clock.systemUTC();
        private @Nullable Duration reloadInterval;
        private final List<BizcalListener> listeners = new ArrayList<>();

        private Builder() {
        }

        /** 定義の供給元（必須）。 */
        public Builder source(CalendarSource source) {
            this.source = source;
            return this;
        }

        /** 標準カレンダーの名前（必須）。 */
        public Builder defaultCalendar(String name) {
            this.defaultCalendar = name;
            return this;
        }

        /** {@code managed} 方式の業務日付の保存先。{@code managed} のカレンダーを使う場合は必須。 */
        public Builder businessDateStore(BusinessDateStore store) {
            this.businessDateStore = store;
            return this;
        }

        /** 時計。既定値は {@link Clock#systemUTC()}（タイムゾーンはカレンダーの定義に従うため影響しない）。 */
        public Builder clock(Clock clock) {
            this.clock = clock;
            return this;
        }

        /** 一定間隔の変更確認の間隔。指定しなければ変更確認をしない（{@link DefaultBizcal#reload()} だけで読み直す）。 */
        public Builder reloadInterval(Duration interval) {
            this.reloadInterval = interval;
            return this;
        }

        /** 読み直しの通知先を追加する。 */
        public Builder listener(BizcalListener listener) {
            this.listeners.add(requireArg(listener, "listener"));
            return this;
        }

        /**
         * 定義を読み込み、検証して作る。
         *
         * @return インスタンス
         * @throws cherry.bizcal.CalendarDefinitionException 定義エラーがある場合（すべてのエラーを含む）
         */
        public DefaultBizcal build() {
            requireArg(source, "source");
            requireArg(defaultCalendar, "defaultCalendar");
            requireArg(clock, "clock");
            if (reloadInterval != null && (reloadInterval.isZero() || reloadInterval.isNegative())) {
                throw new IllegalArgumentException("reloadInterval は正の値で指定してください: " + reloadInterval);
            }
            return new DefaultBizcal(this);
        }
    }
}
