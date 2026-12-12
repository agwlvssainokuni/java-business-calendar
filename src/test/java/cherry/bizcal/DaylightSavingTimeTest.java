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

import cherry.bizcal.engine.DefaultBizcal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 夏時間のあるタイムゾーン（America/New_York）での業務日付・業務日時。
 *
 * <ul>
 * <li>2024-03-10 夏時間の開始：02:00 EST → 03:00 EDT（02:00〜02:59 は存在しない）</li>
 * <li>2024-11-03 夏時間の終了：02:00 EDT → 01:00 EST（01:00〜01:59 が2回ある）</li>
 * </ul>
 */
class DaylightSavingTimeTest {

    @TempDir
    Path dir;

    private final MutableClock clock = new MutableClock();

    private DefaultBizcal bizcal(String dayStart) {
        var f = new YamlFixture(dir).calendar("ny", """
                id: ny
                timezone: America/New_York
                coverage: {from: 2024-01-01, to: 2025-12-31}
                businessDate: {source: clock, dayStart: "%s"}
                workdays:
                  weekdays: [MON, TUE, WED, THU, FRI]
                months:
                  rules: [{closing: {day: end}}]
                years:
                  rules: [{startMonth: 1}]
                """.formatted(dayStart));
        return DefaultBizcal.builder().source(f.source()).defaultCalendar("ny").clock(clock).build();
    }

    @Test
    void 夏時間の開始_日替わり時刻が存在しない日は時計が飛び越えた瞬間に日替わりする() {
        var b = bizcal("02:30");
        clock.set("2024-03-10T06:59:59Z"); // 01:59:59 EST
        assertThat(b.today()).isEqualTo("2024-03-09");
        assertThat(b.now()).isEqualTo("2024-03-10T01:59:59");
        clock.set("2024-03-10T07:00:00Z"); // 03:00:00 EDT（02:30 を飛び越えた）
        assertThat(b.today()).isEqualTo("2024-03-10");
        assertThat(b.now()).isEqualTo("2024-03-10T03:00:00");
    }

    @Test
    void 夏時間の終了_日替わり時刻が2回ある日は1回目で日替わりし戻らない() {
        var b = bizcal("01:30");
        clock.set("2024-11-03T05:29:59Z"); // 01:29:59 EDT
        assertThat(b.today()).isEqualTo("2024-11-02");
        clock.set("2024-11-03T05:30:00Z"); // 01:30:00 EDT（1回目）
        assertThat(b.today()).isEqualTo("2024-11-03");
        clock.set("2024-11-03T06:00:00Z"); // 01:00:00 EST（2回目の1時台。壁時計だけで計算すると 11-02 に戻る）
        assertThat(b.today()).isEqualTo("2024-11-03");
        assertThat(b.now()).isEqualTo("2024-11-03T01:00:00");
        clock.set("2024-11-03T06:30:00Z"); // 01:30:00 EST（2回目）
        assertThat(b.today()).isEqualTo("2024-11-03");
    }

    @Test
    void 日替わり時刻が0時なら夏時間の日も暦の日付() {
        var b = bizcal("00:00");
        clock.set("2024-03-10T04:59:59Z"); // 03-09 23:59:59 EST
        assertThat(b.today()).isEqualTo("2024-03-09");
        clock.set("2024-03-10T05:00:00Z"); // 03-10 00:00:00 EST
        assertThat(b.today()).isEqualTo("2024-03-10");
        clock.set("2024-11-03T03:59:59Z"); // 11-02 23:59:59 EDT
        assertThat(b.today()).isEqualTo("2024-11-02");
        clock.set("2024-11-03T04:00:00Z"); // 11-03 00:00:00 EDT
        assertThat(b.today()).isEqualTo("2024-11-03");
    }

    @ParameterizedTest(name = "dayStart={0}, {1}")
    @CsvSource({
            "00:00, 2024-03-09", "01:30, 2024-03-09", "02:00, 2024-03-09", "02:30, 2024-03-09", "05:00, 2024-03-09",
            "00:00, 2024-11-02", "01:00, 2024-11-02", "01:30, 2024-11-02", "02:00, 2024-11-02", "05:00, 2024-11-02",
    })
    void 業務日付は戻らず1日に1回だけ進む(String dayStart, LocalDate from) {
        var b = bizcal(dayStart);
        // from の 0 時（UTC）から3日間を1分刻みで進める
        Instant start = from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = start.plus(3, ChronoUnit.DAYS);
        LocalDate previous = null;
        int changes = 0;
        for (Instant t = start; t.isBefore(end); t = t.plus(1, ChronoUnit.MINUTES)) {
            clock.instant = t;
            LocalDate today = b.today();
            if (previous != null && !today.equals(previous)) {
                assertThat(today).as("%s の業務日付", t).isEqualTo(previous.plusDays(1));
                changes++;
            }
            previous = today;
        }
        assertThat(changes).as("3日間で日替わりする回数").isEqualTo(3);
    }

    @Test
    void 夏時間のない日の日替わりは壁時計の日替わり時刻() {
        var b = bizcal("05:00");
        ZoneId ny = ZoneId.of("America/New_York");
        clock.instant = LocalDateTime.parse("2024-06-01T04:59:59").atZone(ny).toInstant();
        assertThat(b.today()).isEqualTo("2024-05-31");
        clock.instant = LocalDateTime.parse("2024-06-01T05:00:00").atZone(ny).toInstant();
        assertThat(b.today()).isEqualTo("2024-06-01");
    }

    /** 試験から時刻を変えられる時計。 */
    private static final class MutableClock extends Clock {
        volatile Instant instant = Instant.EPOCH;

        void set(String isoInstant) {
            instant = Instant.parse(isoInstant);
        }

        @Override
        public Instant instant() {
            return instant;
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
}
