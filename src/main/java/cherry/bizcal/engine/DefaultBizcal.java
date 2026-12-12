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
import cherry.bizcal.BusinessDateUnavailableException;
import cherry.bizcal.CalendarDefinitionException;
import cherry.bizcal.CalendarNotFoundException;
import cherry.bizcal.DefinitionError;
import cherry.bizcal.ReloadResult;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.internal.CalendarCompiler;
import cherry.bizcal.internal.CompiledCalendar;
import cherry.bizcal.spi.BusinessDateStore;
import cherry.bizcal.spi.CalendarSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.zone.ZoneOffsetTransition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

    private static final Logger LOG = LoggerFactory.getLogger(DefaultBizcal.class);

    /** 不変のスナップショット。 */
    private record Snapshot(Map<String, CompiledCalendar> calendars, CalendarDefinitions definitions,
            Optional<String> fingerprint) {
    }

    private final CalendarSource source;
    private final String defaultCalendar;
    private final @Nullable BusinessDateStore businessDateStore;
    private final Clock clock;
    private final List<BizcalListener> listeners;
    private final @Nullable ScheduledExecutorService scheduler;

    private volatile Snapshot snapshot;

    private DefaultBizcal(Builder b) {
        this.source = requireArg(b.source, "source");
        this.defaultCalendar = requireArg(b.defaultCalendar, "defaultCalendar");
        this.businessDateStore = b.businessDateStore;
        this.clock = b.clock;
        this.listeners = List.copyOf(b.listeners);

        Optional<String> fingerprint = source.fingerprint();
        this.snapshot = createSnapshot(source.load(), fingerprint);

        if (b.reloadInterval != null) {
            this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "bizcal-reload");
                t.setDaemon(true);
                return t;
            });
            long millis = b.reloadInterval.toMillis();
            var _ = scheduler.scheduleWithFixedDelay(this::reloadQuietly, millis, millis, TimeUnit.MILLISECONDS);
        } else {
            this.scheduler = null;
        }
    }

    /** ビルダーを作る。 */
    public static Builder builder() {
        return new Builder();
    }

    // ---- 読み込み・反映 ----

    private Snapshot createSnapshot(CalendarDefinitions definitions, Optional<String> fingerprint) {
        Map<String, CompiledCalendar> calendars = CalendarCompiler.compile(definitions, businessDateStore != null);
        if (!calendars.containsKey(defaultCalendar)) {
            throw new CalendarDefinitionException(List.of(new DefinitionError("(設定)", "defaultCalendar",
                    "標準カレンダーが定義されていません: " + defaultCalendar)));
        }
        return new Snapshot(calendars, definitions, fingerprint);
    }

    /**
     * 定義を読み直す。変更がなければ読み直さない。
     *
     * <p>検証に失敗した場合は直前のスナップショットを使い続け、失敗の内容をログとリスナーで知らせる。
     * 読み直し中も問い合わせは止まらない。</p>
     *
     * @return 結果
     */
    public synchronized ReloadResult reload() {
        ReloadResult result;
        try {
            Snapshot current = snapshot;
            Optional<String> fingerprint = source.fingerprint();
            if (fingerprint.isPresent() && fingerprint.equals(current.fingerprint())) {
                result = ReloadResult.unchanged();
            } else {
                CalendarDefinitions definitions = source.load();
                if (definitions.equals(current.definitions())) {
                    snapshot = new Snapshot(current.calendars(), current.definitions(), fingerprint);
                    result = ReloadResult.unchanged();
                } else {
                    snapshot = createSnapshot(definitions, fingerprint);
                    result = ReloadResult.applied();
                    LOG.info("業務カレンダーの定義を読み直しました");
                }
            }
        } catch (RuntimeException e) {
            result = ReloadResult.failed(e);
            LOG.error("業務カレンダーの定義の読み直しに失敗したため、直前の定義を使い続けます", e);
        }
        for (BizcalListener listener : listeners) {
            try {
                listener.onReload(result);
            } catch (RuntimeException e) {
                LOG.warn("読み直しの通知に失敗しました", e);
            }
        }
        return result;
    }

    private void reloadQuietly() {
        try {
            reload();
        } catch (Throwable t) {
            LOG.error("業務カレンダーの定義の変更確認に失敗しました", t);
        }
    }

    /** 一定間隔の変更確認を止める。 */
    @Override
    public void close() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    // ---- 補助 ----

    private CompiledCalendar calendar(String name) {
        requireArg(name, "name");
        CompiledCalendar c = snapshot.calendars().get(name);
        if (c == null) {
            throw new CalendarNotFoundException(name);
        }
        return c;
    }

    private CompiledCalendar defaultCalendar() {
        return calendar(defaultCalendar);
    }

    private static <T> T requireArg(@Nullable T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " が null です");
        }
        return value;
    }

    private static int requirePositive(int n) {
        if (n < 1) {
            throw new IllegalArgumentException("営業日数は 1 以上で指定してください: " + n);
        }
        return n;
    }

    private LocalDate today(CompiledCalendar c) {
        if (c.businessDateSource() == BusinessDateSource.MANAGED) {
            return managedDate(c);
        }
        return clockDate(clock.instant(), c.timezone(), c.dayStart());
    }

    /**
     * {@code clock} 方式の業務日付。現在時刻から日替わり時刻を引いた日時の日付を基本とする。
     *
     * <p>夏時間の境目では、壁時計の時刻の計算だけだと業務日付が戻ることがある（日替わり時刻が1日に2回来る日）。
     * そこで、業務日付が時間とともに戻らないよう、実際に日替わりする瞬間と比べて補正する。</p>
     * <ul>
     * <li>日替わり時刻が2回ある日は、1回目で日替わりする。</li>
     * <li>日替わり時刻が存在しない日は、時計がその時刻を飛び越えた瞬間（夏時間の開始）に日替わりする。</li>
     * </ul>
     */
    static LocalDate clockDate(Instant instant, ZoneId zone, LocalTime dayStart) {
        LocalDate date = LocalDateTime.ofInstant(instant, zone).minusNanos(dayStart.toNanoOfDay()).toLocalDate();
        if (!instant.isBefore(dayStartInstant(date.plusDays(1), zone, dayStart))) {
            return date.plusDays(1);
        }
        if (instant.isBefore(dayStartInstant(date, zone, dayStart))) {
            return date.minusDays(1);
        }
        return date;
    }

    /** 業務日付 date が始まる瞬間。 */
    private static Instant dayStartInstant(LocalDate date, ZoneId zone, LocalTime dayStart) {
        LocalDateTime local = date.atTime(dayStart);
        ZoneOffsetTransition transition = zone.getRules().getTransition(local);
        if (transition != null && transition.isGap()) {
            return transition.getInstant();
        }
        // 2回ある時刻は早い方（夏時間のオフセット）
        return ZonedDateTime.ofLocal(local, zone, null).toInstant();
    }

    private LocalDateTime now(CompiledCalendar c) {
        Instant instant = clock.instant();
        LocalDateTime local = LocalDateTime.ofInstant(instant, c.timezone());
        if (c.businessDateSource() == BusinessDateSource.MANAGED) {
            return LocalDateTime.of(managedDate(c), local.toLocalTime());
        }
        return local;
    }

    private LocalDate managedDate(CompiledCalendar c) {
        BusinessDateStore store = businessDateStore;
        if (store == null) {
            throw new BusinessDateUnavailableException(c.id(), "BusinessDateStore が設定されていません", null);
        }
        Optional<LocalDate> date;
        try {
            date = store.getBusinessDate(c.id());
        } catch (RuntimeException e) {
            throw new BusinessDateUnavailableException(c.id(), "保存先からの取得に失敗しました", e);
        }
        if (date == null || date.isEmpty()) {
            throw new BusinessDateUnavailableException(c.id(), "保存先に業務日付がありません", null);
        }
        return date.get();
    }

    // ---- 業務日付・業務日時 ----

    @Override
    public LocalDate today() {
        return today(defaultCalendar());
    }

    @Override
    public LocalDate today(String name) {
        return today(calendar(name));
    }

    @Override
    public LocalDateTime now() {
        return now(defaultCalendar());
    }

    @Override
    public LocalDateTime now(String name) {
        return now(calendar(name));
    }

    // ---- 業務年月 ----

    @Override
    public YearMonth yearMonth() {
        CompiledCalendar c = defaultCalendar();
        return c.yearMonth(today(c));
    }

    @Override
    public YearMonth yearMonth(LocalDate date) {
        return defaultCalendar().yearMonth(requireArg(date, "date"));
    }

    @Override
    public YearMonth yearMonth(String name) {
        CompiledCalendar c = calendar(name);
        return c.yearMonth(today(c));
    }

    @Override
    public YearMonth yearMonth(String name, LocalDate date) {
        requireArg(date, "date");
        return calendar(name).yearMonth(date);
    }

    @Override
    public LocalDate firstDayOfYearMonth() {
        CompiledCalendar c = defaultCalendar();
        return c.firstDayOfYearMonth(c.yearMonth(today(c)));
    }

    @Override
    public LocalDate firstDayOfYearMonth(LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = defaultCalendar();
        return c.firstDayOfYearMonth(c.yearMonth(date));
    }

    @Override
    public LocalDate firstDayOfYearMonth(YearMonth yearMonth) {
        return defaultCalendar().firstDayOfYearMonth(requireArg(yearMonth, "yearMonth"));
    }

    @Override
    public LocalDate firstDayOfYearMonth(String name) {
        CompiledCalendar c = calendar(name);
        return c.firstDayOfYearMonth(c.yearMonth(today(c)));
    }

    @Override
    public LocalDate firstDayOfYearMonth(String name, LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = calendar(name);
        return c.firstDayOfYearMonth(c.yearMonth(date));
    }

    @Override
    public LocalDate firstDayOfYearMonth(String name, YearMonth yearMonth) {
        requireArg(yearMonth, "yearMonth");
        return calendar(name).firstDayOfYearMonth(yearMonth);
    }

    @Override
    public LocalDate lastDayOfYearMonth() {
        CompiledCalendar c = defaultCalendar();
        return c.lastDayOfYearMonth(c.yearMonth(today(c)));
    }

    @Override
    public LocalDate lastDayOfYearMonth(LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = defaultCalendar();
        return c.lastDayOfYearMonth(c.yearMonth(date));
    }

    @Override
    public LocalDate lastDayOfYearMonth(YearMonth yearMonth) {
        return defaultCalendar().lastDayOfYearMonth(requireArg(yearMonth, "yearMonth"));
    }

    @Override
    public LocalDate lastDayOfYearMonth(String name) {
        CompiledCalendar c = calendar(name);
        return c.lastDayOfYearMonth(c.yearMonth(today(c)));
    }

    @Override
    public LocalDate lastDayOfYearMonth(String name, LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = calendar(name);
        return c.lastDayOfYearMonth(c.yearMonth(date));
    }

    @Override
    public LocalDate lastDayOfYearMonth(String name, YearMonth yearMonth) {
        requireArg(yearMonth, "yearMonth");
        return calendar(name).lastDayOfYearMonth(yearMonth);
    }

    // ---- 業務年 ----

    @Override
    public Year year() {
        CompiledCalendar c = defaultCalendar();
        return c.year(today(c));
    }

    @Override
    public Year year(LocalDate date) {
        return defaultCalendar().year(requireArg(date, "date"));
    }

    @Override
    public Year year(String name) {
        CompiledCalendar c = calendar(name);
        return c.year(today(c));
    }

    @Override
    public Year year(String name, LocalDate date) {
        requireArg(date, "date");
        return calendar(name).year(date);
    }

    @Override
    public LocalDate firstDayOfYear() {
        CompiledCalendar c = defaultCalendar();
        return c.firstDayOfYear(c.year(today(c)));
    }

    @Override
    public LocalDate firstDayOfYear(LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = defaultCalendar();
        return c.firstDayOfYear(c.year(date));
    }

    @Override
    public LocalDate firstDayOfYear(Year year) {
        return defaultCalendar().firstDayOfYear(requireArg(year, "year"));
    }

    @Override
    public LocalDate firstDayOfYear(String name) {
        CompiledCalendar c = calendar(name);
        return c.firstDayOfYear(c.year(today(c)));
    }

    @Override
    public LocalDate firstDayOfYear(String name, LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = calendar(name);
        return c.firstDayOfYear(c.year(date));
    }

    @Override
    public LocalDate firstDayOfYear(String name, Year year) {
        requireArg(year, "year");
        return calendar(name).firstDayOfYear(year);
    }

    @Override
    public LocalDate lastDayOfYear() {
        CompiledCalendar c = defaultCalendar();
        return c.lastDayOfYear(c.year(today(c)));
    }

    @Override
    public LocalDate lastDayOfYear(LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = defaultCalendar();
        return c.lastDayOfYear(c.year(date));
    }

    @Override
    public LocalDate lastDayOfYear(Year year) {
        return defaultCalendar().lastDayOfYear(requireArg(year, "year"));
    }

    @Override
    public LocalDate lastDayOfYear(String name) {
        CompiledCalendar c = calendar(name);
        return c.lastDayOfYear(c.year(today(c)));
    }

    @Override
    public LocalDate lastDayOfYear(String name, LocalDate date) {
        requireArg(date, "date");
        CompiledCalendar c = calendar(name);
        return c.lastDayOfYear(c.year(date));
    }

    @Override
    public LocalDate lastDayOfYear(String name, Year year) {
        requireArg(year, "year");
        return calendar(name).lastDayOfYear(year);
    }

    // ---- 営業日 ----

    @Override
    public boolean isWorkday() {
        CompiledCalendar c = defaultCalendar();
        return c.isWorkday(today(c));
    }

    @Override
    public boolean isWorkday(LocalDate date) {
        return defaultCalendar().isWorkday(requireArg(date, "date"));
    }

    @Override
    public boolean isWorkday(String name) {
        CompiledCalendar c = calendar(name);
        return c.isWorkday(today(c));
    }

    @Override
    public boolean isWorkday(String name, LocalDate date) {
        requireArg(date, "date");
        return calendar(name).isWorkday(date);
    }

    @Override
    public LocalDate adjust(AdjustMethod method) {
        requireArg(method, "method");
        CompiledCalendar c = defaultCalendar();
        return c.adjust(today(c), method);
    }

    @Override
    public LocalDate adjust(LocalDate date, AdjustMethod method) {
        requireArg(date, "date");
        requireArg(method, "method");
        return defaultCalendar().adjust(date, method);
    }

    @Override
    public LocalDate adjust(String name, AdjustMethod method) {
        requireArg(method, "method");
        CompiledCalendar c = calendar(name);
        return c.adjust(today(c), method);
    }

    @Override
    public LocalDate adjust(String name, LocalDate date, AdjustMethod method) {
        requireArg(date, "date");
        requireArg(method, "method");
        return calendar(name).adjust(date, method);
    }

    @Override
    public int getNumberOfWorkday(LocalDate to) {
        requireArg(to, "to");
        CompiledCalendar c = defaultCalendar();
        return c.count(today(c), to);
    }

    @Override
    public int getNumberOfWorkday(LocalDate from, LocalDate to) {
        requireArg(from, "from");
        requireArg(to, "to");
        return defaultCalendar().count(from, to);
    }

    @Override
    public int getNumberOfWorkday(String name, LocalDate to) {
        requireArg(to, "to");
        CompiledCalendar c = calendar(name);
        return c.count(today(c), to);
    }

    @Override
    public int getNumberOfWorkday(String name, LocalDate from, LocalDate to) {
        requireArg(from, "from");
        requireArg(to, "to");
        return calendar(name).count(from, to);
    }

    @Override
    public LocalDate getNextWorkday(int n) {
        requirePositive(n);
        CompiledCalendar c = defaultCalendar();
        return c.next(today(c), n);
    }

    @Override
    public LocalDate getNextWorkday(LocalDate from, int n) {
        requireArg(from, "from");
        requirePositive(n);
        return defaultCalendar().next(from, n);
    }

    @Override
    public LocalDate getNextWorkday(String name, int n) {
        requirePositive(n);
        CompiledCalendar c = calendar(name);
        return c.next(today(c), n);
    }

    @Override
    public LocalDate getNextWorkday(String name, LocalDate from, int n) {
        requireArg(from, "from");
        requirePositive(n);
        return calendar(name).next(from, n);
    }

    @Override
    public LocalDate getPreviousWorkday(int n) {
        requirePositive(n);
        CompiledCalendar c = defaultCalendar();
        return c.previous(today(c), n);
    }

    @Override
    public LocalDate getPreviousWorkday(LocalDate from, int n) {
        requireArg(from, "from");
        requirePositive(n);
        return defaultCalendar().previous(from, n);
    }

    @Override
    public LocalDate getPreviousWorkday(String name, int n) {
        requirePositive(n);
        CompiledCalendar c = calendar(name);
        return c.previous(today(c), n);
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
         * @throws CalendarDefinitionException 定義エラーがある場合（すべてのエラーを含む）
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
