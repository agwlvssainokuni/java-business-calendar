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
import cherry.bizcal.spi.InMemoryBusinessDateStore;
import cherry.bizcal.yaml.YamlCalendarSource;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** examples/bizcal の定義例が読み込めて、代表的な日付で期待どおりに答えること。 */
class ExamplesTest {

    private static DefaultBizcal bizcal;
    private static InMemoryBusinessDateStore store;

    @BeforeAll
    static void load() {
        store = new InMemoryBusinessDateStore();
        bizcal = DefaultBizcal.builder()
                .source(new YamlCalendarSource(Path.of("examples/bizcal")))
                .defaultCalendar("jp-standard")
                .businessDateStore(store)
                .build();
    }

    @Test
    void 国民の祝日と休日() {
        assertThat(bizcal.isWorkday(LocalDate.of(2026, 1, 12))).as("成人の日").isFalse();
        assertThat(bizcal.isWorkday(LocalDate.of(2025, 11, 24))).as("振替休日").isFalse();
        assertThat(bizcal.isWorkday(LocalDate.of(2026, 9, 22))).as("国民の休日").isFalse();
        assertThat(bizcal.isWorkday(LocalDate.of(2021, 7, 23))).as("2021 年のスポーツの日（特措法）").isFalse();
        assertThat(bizcal.isWorkday(LocalDate.of(2021, 10, 11))).as("2021 年は 10 月にスポーツの日がない").isTrue();
        assertThat(bizcal.isWorkday(LocalDate.of(2050, 11, 23))).as("勤労感謝の日（2050 年）").isFalse();
    }

    @Test
    void 年末年始() {
        assertThat(bizcal.isWorkday(LocalDate.of(2025, 12, 26))).isTrue();
        for (int d = 29; d <= 31; d++) {
            assertThat(bizcal.isWorkday(LocalDate.of(2025, 12, d))).isFalse();
        }
        for (int d = 1; d <= 3; d++) {
            assertThat(bizcal.isWorkday(LocalDate.of(2026, 1, d))).isFalse();
        }
        // 2026-01-04 は日曜、1/5（月）が仕事始め
        assertThat(bizcal.adjust(LocalDate.of(2025, 12, 29), AdjustMethod.FOLLOWING)).isEqualTo("2026-01-05");
    }

    @Test
    void 月末締め_4月始まり() {
        assertThat(bizcal.firstDayOfYearMonth(YearMonth.of(2025, 5))).isEqualTo("2025-05-01");
        assertThat(bizcal.lastDayOfYearMonth(YearMonth.of(2025, 5))).isEqualTo("2025-05-31");
        assertThat(bizcal.firstDayOfYear(Year.of(2025))).isEqualTo("2025-04-01");
        assertThat(bizcal.lastDayOfYear(Year.of(2025))).isEqualTo("2026-03-31");
        assertThat(bizcal.lastDayOfYearMonth(YearMonth.of(2050, 12))).isEqualTo("2050-12-31");
    }

    @Test
    void 二十日締め_前営業日補正() {
        // 2025-09-20 は土曜なので 9/19（金）が締め日
        assertThat(bizcal.lastDayOfYearMonth("jp-batch-20th", YearMonth.of(2025, 9))).isEqualTo("2025-09-19");
        assertThat(bizcal.firstDayOfYearMonth("jp-batch-20th", YearMonth.of(2025, 10))).isEqualTo("2025-09-20");
        assertThat(bizcal.lastDayOfYearMonth("jp-batch-20th", YearMonth.of(2050, 12))).isEqualTo("2050-12-20");
    }

    @Test
    void 業務日付は日替わり処理が設定する() {
        store.setBusinessDate("jp-batch-20th", LocalDate.of(2025, 9, 19));
        assertThat(bizcal.yearMonth("jp-batch-20th")).isEqualTo(YearMonth.of(2025, 9));
        store.setBusinessDate("jp-batch-20th", LocalDate.of(2025, 9, 22));
        assertThat(bizcal.yearMonth("jp-batch-20th")).isEqualTo(YearMonth.of(2025, 10));
    }
}
