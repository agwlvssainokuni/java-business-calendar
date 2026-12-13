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

import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.spi.BusinessDateStore;
import cherry.bizcal.spi.InMemoryBusinessDateStore;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BusinessDateTest {

    @TempDir
    Path dir;

    private YamlFixture fixture(String businessDate) {
        return new YamlFixture(dir).calendar("test", """
                id: test
                timezone: Asia/Tokyo
                coverage: {from: 2024-01-01, to: 2025-12-31}
                businessDate:
                %s
                workdays:
                  weekdays: [MON, TUE, WED, THU, FRI]
                months:
                  rules: [{closing: {day: end}}]
                years:
                  rules: [{startMonth: 4}]
                """.formatted(businessDate.indent(2).stripTrailing()));
    }

    /** 東京時間の日時を指す固定の時計。JVM の既定タイムゾーンとは無関係。 */
    private static Clock tokyo(String localDateTime) {
        Instant instant = LocalDateTime.parse(localDateTime).toInstant(ZoneOffset.ofHours(9));
        return Clock.fixed(instant, ZoneOffset.UTC);
    }

    @Test
    void clock方式_日替わり時刻() {
        var f = fixture("source: clock\ndayStart: \"05:00\"");
        var before = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .clock(tokyo("2024-06-02T04:59:59")).build();
        assertThat(before.today()).isEqualTo("2024-06-01");
        assertThat(before.now()).isEqualTo("2024-06-02T04:59:59");

        var after = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .clock(tokyo("2024-06-02T05:00:00")).build();
        assertThat(after.today()).isEqualTo("2024-06-02");
    }

    @Test
    void clock方式_既定の日替わり時刻は0時() {
        var f = fixture("source: clock");
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .clock(tokyo("2024-06-01T00:00:00")).build();
        assertThat(b.today()).isEqualTo("2024-06-01");
        assertThat(b.today("test")).isEqualTo("2024-06-01");
    }

    @Test
    void 省略した日付には業務日付を使う() {
        var f = fixture("source: clock");
        // 2024-06-01 は土曜
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .clock(tokyo("2024-06-01T12:00:00")).build();
        assertThat(b.yearMonth()).isEqualTo(YearMonth.of(2024, 6));
        assertThat(b.isWorkday()).isFalse();
        assertThat(b.adjust(AdjustMethod.FOLLOWING)).isEqualTo("2024-06-03");
        assertThat(b.getNextWorkday(1)).isEqualTo("2024-06-03");
        assertThat(b.getPreviousWorkday(1)).isEqualTo("2024-05-31");
        assertThat(b.getNumberOfWorkday(LocalDate.of(2024, 6, 7))).isEqualTo(5);
        assertThat(b.firstDayOfYear()).isEqualTo("2024-04-01");
        assertThat(b.lastDayOfYear("test")).isEqualTo("2025-03-31");
    }

    @Test
    void managed方式() {
        var f = fixture("source: managed");
        var store = new InMemoryBusinessDateStore();
        store.setBusinessDate("test", LocalDate.of(2024, 3, 31));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .businessDateStore(store).clock(tokyo("2024-04-01T01:23:45")).build();
        assertThat(b.today()).isEqualTo("2024-03-31");
        assertThat(b.now()).isEqualTo("2024-03-31T01:23:45");
        assertThat(b.yearMonth()).isEqualTo(YearMonth.of(2024, 3));

        store.setBusinessDate("test", LocalDate.of(2024, 4, 1));
        assertThat(b.yearMonth()).isEqualTo(YearMonth.of(2024, 4));
    }

    @Test
    void managed方式_業務日付を取得できない() {
        var f = fixture("source: managed");
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .businessDateStore(new InMemoryBusinessDateStore()).build();
        assertThatThrownBy(b::today).isInstanceOfSatisfying(BusinessDateUnavailableException.class,
                e -> assertThat(e.getCalendarName()).isEqualTo("test"));

        BusinessDateStore broken = new BusinessDateStore() {
            @Override
            public Optional<LocalDate> getBusinessDate(String calendarId) {
                throw new IllegalStateException("DB down");
            }

            @Override
            public void setBusinessDate(String calendarId, LocalDate date) {
            }
        };
        var b2 = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").businessDateStore(broken).build();
        assertThatThrownBy(b2::yearMonth).isInstanceOf(BusinessDateUnavailableException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void managed方式_保存先の実装がnullを返す() {
        var f = fixture("source: managed");
        BusinessDateStore returnsNull = new BusinessDateStore() {
            // 契約違反の実装を模す（Optional の代わりに null を返す）
            @Override
            @SuppressWarnings({"NullAway", "DataFlowIssue"})
            public Optional<LocalDate> getBusinessDate(String calendarId) {
                return null;
            }

            @Override
            public void setBusinessDate(String calendarId, LocalDate date) {
            }
        };
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .businessDateStore(returnsNull).build();
        assertThatThrownBy(b::today).isInstanceOfSatisfying(BusinessDateUnavailableException.class,
                        e -> assertThat(e.getCalendarName()).isEqualTo("test"))
                .hasMessageContaining("保存先からの取得に失敗しました")
                .hasCauseInstanceOf(NullPointerException.class);
    }

    @Test
    void managed方式なのに保存先がない() {
        var f = fixture("source: managed");
        assertThatThrownBy(() -> DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build())
                .isInstanceOf(CalendarDefinitionException.class)
                .hasMessageContaining("BusinessDateStore");
    }

    @Test
    void 業務日付が有効範囲外でもtodayは値を返す() {
        var f = fixture("source: clock");
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .clock(tokyo("2030-01-01T12:00:00")).build();
        assertThat(b.today()).isEqualTo("2030-01-01");
        assertThatThrownBy(b::yearMonth).isInstanceOf(OutOfCoverageException.class)
                .hasMessageContaining("test").hasMessageContaining("2024-01-01");
    }

    @Test
    void 省略した日付には業務日付を使う_業務年月と業務年() {
        var f = fixture("source: clock");
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .clock(tokyo("2024-06-01T12:00:00")).build();
        assertThat(b.firstDayOfYearMonth()).isEqualTo("2024-06-01");
        assertThat(b.lastDayOfYearMonth()).isEqualTo("2024-06-30");
        assertThat(b.year()).isEqualTo(Year.of(2024));
        assertThat(b.lastDayOfYear()).isEqualTo("2025-03-31");
        assertThat(b.now("test")).isEqualTo("2024-06-01T12:00:00");
    }

    @Test
    void 業務日付と業務日時は時計を1回だけ読む() {
        var f = fixture("source: clock\ndayStart: \"05:00\"");
        // 読むたびに1秒進む時計。2回読むと日替わり時刻をまたぐ
        var clock = new TickingClock(LocalDateTime.parse("2024-06-02T04:59:59").toInstant(ZoneOffset.ofHours(9)));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").clock(clock).build();

        int reads = clock.reads.get();
        assertThat(b.now()).isEqualTo("2024-06-02T04:59:59");
        assertThat(clock.reads.get()).isEqualTo(reads + 1);

        reads = clock.reads.get();
        assertThat(b.today()).isEqualTo("2024-06-02");
        assertThat(clock.reads.get()).isEqualTo(reads + 1);

        reads = clock.reads.get();
        b.yearMonth();
        b.getNumberOfWorkday(LocalDate.of(2024, 6, 30));
        b.getNextWorkday(1);
        assertThat(clock.reads.get()).isEqualTo(reads + 3);
    }

    @Test
    void managed方式_業務日付は問い合わせごとに1回だけ取得する() {
        var f = fixture("source: managed");
        var store = new CountingStore();
        store.setBusinessDate("test", LocalDate.of(2024, 6, 3));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .businessDateStore(store).clock(tokyo("2024-06-03T10:00:00")).build();

        assertThat(b.now()).isEqualTo("2024-06-03T10:00:00");
        assertThat(b.firstDayOfYearMonth()).isEqualTo("2024-06-01");
        assertThat(b.getNextWorkday(2)).isEqualTo("2024-06-04");
        assertThat(b.getNumberOfWorkday(LocalDate.of(2024, 6, 7))).isEqualTo(5);
        assertThat(store.reads.get()).isEqualTo(4);
    }

    @Test
    void managed方式_業務日付が有効範囲外() {
        var f = fixture("source: managed");
        var store = new InMemoryBusinessDateStore();
        store.setBusinessDate("test", LocalDate.of(2030, 1, 1));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").businessDateStore(store).build();
        assertThat(b.today()).isEqualTo("2030-01-01");
        assertThatThrownBy(b::yearMonth).isInstanceOf(OutOfCoverageException.class);
    }

    @Test
    void JVMの既定タイムゾーンに依存しない() {
        TimeZone saved = TimeZone.getDefault();
        try {
            for (String zone : List.of("UTC", "America/Los_Angeles", "Pacific/Kiritimati")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                var f = fixture("source: clock");
                var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                        .clock(tokyo("2024-06-01T00:30:00")).build();
                assertThat(b.today()).as(zone).isEqualTo("2024-06-01");
                assertThat(b.now()).as(zone).isEqualTo("2024-06-01T00:30:00");
                assertThat(b.firstDayOfYearMonth(YearMonth.of(2024, 6))).as(zone).isEqualTo("2024-06-01");
            }
        } finally {
            TimeZone.setDefault(saved);
        }
    }

    /** 読むたびに1秒進む時計。 */
    private static final class TickingClock extends Clock {
        private final Instant start;
        final AtomicInteger reads = new AtomicInteger();

        TickingClock(Instant start) {
            this.start = start;
        }

        @Override
        public Instant instant() {
            return start.plusSeconds(reads.getAndIncrement());
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }

    /** 取得回数を数える保存先。 */
    private static final class CountingStore implements BusinessDateStore {
        private final InMemoryBusinessDateStore delegate = new InMemoryBusinessDateStore();
        final AtomicInteger reads = new AtomicInteger();

        @Override
        public Optional<LocalDate> getBusinessDate(String calendarId) {
            reads.incrementAndGet();
            return delegate.getBusinessDate(calendarId);
        }

        @Override
        public void setBusinessDate(String calendarId, LocalDate date) {
            delegate.setBusinessDate(calendarId, date);
        }
    }
}
