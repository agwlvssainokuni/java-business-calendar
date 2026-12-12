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
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 問い合わせの異常系。 */
class ErrorHandlingTest {

    @TempDir
    Path dir;

    DefaultBizcal bizcal;

    @BeforeEach
    void setUp() {
        YamlFixture f = new YamlFixture(dir)
                .holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .calendar("test", YamlFixture.calendar("test", "rules: [{closing: {day: end}}]", "rules: [{startMonth: 4}]"));
        bizcal = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build();
    }

    @Test
    void 未定義のカレンダー名() {
        assertThatThrownBy(() -> bizcal.isWorkday("nothing", LocalDate.of(2024, 1, 1)))
                .isInstanceOf(CalendarNotFoundException.class)
                .satisfies(e -> assertThat(((CalendarNotFoundException) e).getCalendarName()).isEqualTo("nothing"));
    }

    @Test
    void 有効範囲外() {
        assertThatThrownBy(() -> bizcal.isWorkday(LocalDate.of(2021, 12, 31)))
                .isInstanceOfSatisfying(OutOfCoverageException.class, e -> {
                    assertThat(e.getCalendarName()).isEqualTo("test");
                    assertThat(e.getCoverageFrom()).isEqualTo("2022-01-01");
                    assertThat(e.getCoverageTo()).isEqualTo("2027-12-31");
                });
        assertThatThrownBy(() -> bizcal.getNumberOfWorkday(LocalDate.of(2027, 1, 1), LocalDate.of(2028, 1, 1)))
                .isInstanceOf(OutOfCoverageException.class);
        // 2027-12-31 は金曜。その翌営業日は範囲外
        assertThatThrownBy(() -> bizcal.getNextWorkday(LocalDate.of(2027, 12, 31), 2))
                .isInstanceOf(OutOfCoverageException.class);
        // 2022-01-01 は土曜。前営業日は範囲外
        assertThatThrownBy(() -> bizcal.adjust(LocalDate.of(2022, 1, 1), AdjustMethod.PRECEDING))
                .isInstanceOf(OutOfCoverageException.class);
        assertThatThrownBy(() -> bizcal.lastDayOfYear(Year.of(2027)))
                .isInstanceOf(OutOfCoverageException.class);
        assertThatThrownBy(() -> bizcal.firstDayOfYearMonth(YearMonth.of(2030, 1)))
                .isInstanceOf(OutOfCoverageException.class);
        assertThat(bizcal.lastDayOfYearMonth(YearMonth.of(2027, 12))).isEqualTo("2027-12-31");
        assertThat(bizcal.firstDayOfYearMonth(YearMonth.of(2022, 1))).isEqualTo("2022-01-01");
    }

    @Test
    @SuppressWarnings("NullAway") // null を渡したときの振る舞いを確かめる
    void 不正な引数() {
        assertThatThrownBy(() -> bizcal.getNextWorkday(LocalDate.of(2024, 1, 1), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.getPreviousWorkday("test", LocalDate.of(2024, 1, 1), -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.isWorkday((LocalDate) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.isWorkday((String) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.adjust(LocalDate.of(2024, 1, 1), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.firstDayOfYearMonth((YearMonth) null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 有効範囲外_起点日と補正なし() {
        assertThatThrownBy(() -> bizcal.getNumberOfWorkday(LocalDate.of(2021, 12, 31), LocalDate.of(2022, 1, 10)))
                .isInstanceOf(OutOfCoverageException.class);
        // 2022-01-03（月）から過去へ2番目の営業日は範囲外（1/1・1/2 は土日）
        assertThatThrownBy(() -> bizcal.getPreviousWorkday(LocalDate.of(2022, 1, 3), 2))
                .isInstanceOf(OutOfCoverageException.class);
        assertThatThrownBy(() -> bizcal.adjust(LocalDate.of(2028, 1, 1), AdjustMethod.NONE))
                .isInstanceOf(OutOfCoverageException.class);
    }

    @Test
    @SuppressWarnings("NullAway") // null を渡したときの振る舞いを確かめる
    void 不正な引数_業務年月と業務年の日付版() {
        assertThatThrownBy(() -> bizcal.firstDayOfYearMonth((LocalDate) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.year((LocalDate) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.lastDayOfYear((Year) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bizcal.getNumberOfWorkday((LocalDate) null, LocalDate.of(2024, 1, 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @SuppressWarnings("NullAway") // null を渡したときの振る舞いを確かめる
    void 不正な引数_ビルダー() {
        var source = new YamlFixture(dir).source();
        assertThatThrownBy(() -> DefaultBizcal.builder().defaultCalendar("test").build())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("source");
        assertThatThrownBy(() -> DefaultBizcal.builder().source(source).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("defaultCalendar");
        assertThatThrownBy(() -> DefaultBizcal.builder().source(source).defaultCalendar("test").clock(null).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("clock");
        assertThatThrownBy(() -> DefaultBizcal.builder().listener(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DefaultBizcal.builder().source(source).defaultCalendar("test")
                .reloadInterval(Duration.ZERO).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 有効範囲の直後の業務年月() {
        // 有効範囲の末日 2027-12-31 が 2027-12 の締め日。2028-01 は答えられない
        assertThatThrownBy(() -> bizcal.lastDayOfYearMonth(YearMonth.of(2028, 1)))
                .isInstanceOf(OutOfCoverageException.class);
        assertThatThrownBy(() -> bizcal.firstDayOfYearMonth(YearMonth.of(2028, 1)))
                .isInstanceOf(OutOfCoverageException.class);
        // 有効範囲の直前の業務年月も答えられない
        assertThatThrownBy(() -> bizcal.lastDayOfYearMonth(YearMonth.of(2021, 12)))
                .isInstanceOf(OutOfCoverageException.class);
    }
}
