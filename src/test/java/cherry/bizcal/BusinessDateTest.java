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

import cherry.bizcal.spi.BusinessDateStore;
import cherry.bizcal.spi.InMemoryBusinessDateStore;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Optional;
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
        assertThatThrownBy(b::today).isInstanceOf(BusinessDateUnavailableException.class);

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
}
