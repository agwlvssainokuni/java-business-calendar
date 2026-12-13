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

import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.spi.BusinessDateStore;
import cherry.bizcal.spi.CalendarSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReloadTest {

    @TempDir
    Path dir;

    private static YamlText calendar(String day) {
        return YamlFixture.calendar("test", "rules: [{closing: {day: " + day + "}}]", "rules: [{startMonth: 4}]");
    }

    @Test
    void 読み直し() {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        List<ReloadResult> notified = new CopyOnWriteArrayList<>();
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").listener(notified::add).build();
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-20");

        // 変更がなければ読み直さない
        assertThat(b.reload().status()).isEqualTo(ReloadResult.Status.UNCHANGED);

        // 変更を反映する
        f.calendar("test", calendar("end"));
        assertThat(b.reload().status()).isEqualTo(ReloadResult.Status.APPLIED);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-31");

        // 検証に失敗したら直前のスナップショットを使い続ける
        f.calendar("test", calendar("40"));
        ReloadResult failed = b.reload();
        assertThat(failed.status()).isEqualTo(ReloadResult.Status.FAILED);
        assertThat(failed.errors()).extracting(DefinitionError::item).containsExactly("months.rules[0].closing.day");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-31");

        assertThat(notified).extracting(ReloadResult::status).containsExactly(
                ReloadResult.Status.UNCHANGED, ReloadResult.Status.APPLIED, ReloadResult.Status.FAILED);
    }

    @Test
    void 一定間隔の変更確認() throws Exception {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        CountDownLatch applied = new CountDownLatch(1);
        try (var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .reloadInterval(Duration.ofMillis(50))
                .listener(r -> {
                    if (r.status() == ReloadResult.Status.APPLIED) {
                        applied.countDown();
                    }
                })
                .build()) {
            f.calendar("test", calendar("end"));
            assertThat(applied.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-31");
        }
    }

    @Test
    void 読み直し中も問い合わせは止まらない() throws Exception {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build();
        AtomicBoolean stop = new AtomicBoolean();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> readers = new ArrayList<>();
            for (int t = 0; t < 7; t++) {
                readers.add(pool.submit(() -> {
                    while (!stop.get()) {
                        LocalDate last = b.lastDayOfYearMonth(YearMonth.of(2024, 5));
                        assertThat(last).isIn(LocalDate.of(2024, 5, 20), LocalDate.of(2024, 5, 31));
                        assertThat(b.getNumberOfWorkday(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31)))
                                .isPositive();
                    }
                    return null;
                }));
            }
            for (int i = 0; i < 20; i++) {
                f.calendar("test", calendar(i % 2 == 0 ? "end" : "20"));
                assertThat(b.reload().status()).isEqualTo(ReloadResult.Status.APPLIED);
            }
            stop.set(true);
            for (Future<?> r : readers) {
                r.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void fingerprintのない供給元は内容を比べて変更を判定する() {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        AtomicReference<CalendarDefinitions> definitions = new AtomicReference<>(f.source().load());
        CalendarSource source = definitions::get;
        var b = DefaultBizcal.builder().source(source).defaultCalendar("test").build();

        // 同じ内容の別インスタンス
        definitions.set(f.source().load());
        assertThat(b.reload().status()).isEqualTo(ReloadResult.Status.UNCHANGED);

        f.calendar("test", calendar("end"));
        definitions.set(f.source().load());
        assertThat(b.reload().status()).isEqualTo(ReloadResult.Status.APPLIED);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-31");
    }

    @Test
    void 読み込みのIO例外() {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        CalendarDefinitions initial = f.source().load();
        AtomicBoolean broken = new AtomicBoolean();
        CalendarSource source = () -> {
            if (broken.get()) {
                throw new UncheckedIOException(new IOException("読み込めません"));
            }
            return initial;
        };
        var b = DefaultBizcal.builder().source(source).defaultCalendar("test").build();
        broken.set(true);

        ReloadResult result = b.reload();
        assertThat(result.status()).isEqualTo(ReloadResult.Status.FAILED);
        assertThat(result.cause()).isInstanceOf(UncheckedIOException.class);
        assertThat(result.errors()).isEmpty();
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-20");
    }

    @Test
    void 読み直しで標準カレンダーがなくなる() throws Exception {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").build();

        Files.delete(dir.resolve("calendars/test.yml"));
        f.calendar("other", YamlFixture.calendar("other", "rules: [{closing: {day: end}}]", "rules: [{startMonth: 4}]"));
        ReloadResult result = b.reload();
        assertThat(result.status()).isEqualTo(ReloadResult.Status.FAILED);
        assertThat(result.errors()).extracting(DefinitionError::item).containsExactly("defaultCalendar");
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-20");
        assertThatThrownBy(() -> b.isWorkday("other", LocalDate.of(2024, 5, 1)))
                .isInstanceOf(CalendarNotFoundException.class);
    }

    @Test
    void リスナーの例外は結果に影響しない() {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        List<ReloadResult> notified = new CopyOnWriteArrayList<>();
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .listener(_ -> {
                    throw new IllegalStateException("通知先の不具合");
                })
                .listener(notified::add)
                .build();

        f.calendar("test", calendar("end"));
        assertThat(b.reload().status()).isEqualTo(ReloadResult.Status.APPLIED);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-31");
        assertThat(notified).extracting(ReloadResult::status).containsExactly(ReloadResult.Status.APPLIED);
    }

    @Test
    void closeすると変更確認が止まる() throws Exception {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL).calendar("test", calendar("20"));
        List<ReloadResult> notified = new CopyOnWriteArrayList<>();
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test")
                .reloadInterval(Duration.ofMillis(20)).listener(notified::add).build();
        b.close();
        Thread.sleep(100); // close 前に始まった変更確認が終わるのを待つ
        int count = notified.size();

        f.calendar("test", calendar("end"));
        Thread.sleep(300);
        assertThat(notified).hasSize(count);
        assertThat(b.lastDayOfYearMonth(YearMonth.of(2024, 5))).isEqualTo("2024-05-20");
    }

    @Test
    void 問い合わせの途中で差し替えが起きても最初のスナップショットで計算する() {
        var f = new YamlFixture(dir).holidaySet("jp-national", YamlFixture.JP_NATIONAL)
                .calendar("test", calendar("20").replace("source: clock", "source: managed"));
        // 業務日付を返す直前に1回だけ hook を実行する保存先。日付を省略した問い合わせは
        // 「スナップショットの取得 → 業務日付の取得 → 計算」の順に動くので、hook で読み直すと
        // 同じスレッドのまま、問い合わせの途中で確実に差し替えが起きる。
        AtomicReference<Runnable> hook = new AtomicReference<>(() -> { });
        BusinessDateStore store = new BusinessDateStore() {
            @Override
            public Optional<LocalDate> getBusinessDate(String calendarId) {
                hook.getAndSet(() -> { }).run();
                return Optional.of(LocalDate.of(2024, 5, 10));
            }

            @Override
            public void setBusinessDate(String calendarId, LocalDate date) {
            }
        };
        var b = DefaultBizcal.builder().source(f.source()).defaultCalendar("test").businessDateStore(store).build();

        List<ReloadResult> reloads = new ArrayList<>();
        hook.set(() -> {
            f.calendar("test", calendar("end").replace("source: clock", "source: managed"));
            reloads.add(b.reload());
        });

        // 途中で月末締めに差し替わっても、最初に取得した20日締めのスナップショットで計算する
        assertThat(b.lastDayOfYearMonth()).isEqualTo("2024-05-20");
        // 読み直しは問い合わせに止められず、その場で反映されている
        assertThat(reloads).extracting(ReloadResult::status).containsExactly(ReloadResult.Status.APPLIED);
        // 次の問い合わせは新しいスナップショットで計算する
        assertThat(b.lastDayOfYearMonth()).isEqualTo("2024-05-31");
    }
}
