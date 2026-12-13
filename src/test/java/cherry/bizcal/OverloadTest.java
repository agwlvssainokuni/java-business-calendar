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
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.spi.InMemoryBusinessDateStore;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

/**
 * すべてのオーバーロードが、指定したカレンダー（省略時は標準カレンダー）と業務日付で計算することを確かめる。
 *
 * <p>2つのカレンダー alpha と beta は、すべての問い合わせで結果が異なるように作ってある。
 * 名前の振り分けを誤ると、別のカレンダーの結果が返って検出できる。</p>
 *
 * <ul>
 * <li>alpha: clock 方式（業務日付 2024-06-12 水）、月〜金営業、月末締め、4月開始</li>
 * <li>beta: managed 方式（業務日付 2024-06-22 土）、日〜木営業、20日締め、10月開始</li>
 * </ul>
 */
class OverloadTest {

    @TempDir
    static Path dir;

    // @BeforeAll で設定する（@TempDir の後でなければ作れない）。NullAway は @BeforeAll を初期化として扱う。
    @SuppressWarnings("NotNullFieldNotInitialized")
    private static DefaultBizcal alphaDefault;
    @SuppressWarnings("NotNullFieldNotInitialized")
    private static DefaultBizcal betaDefault;

    /** 1種類の問い合わせ。名前なし版・名前あり版と、日付を省略した版なら日付を指定した版との対応。 */
    private record Query(String label, Function<Bizcal, Object> unnamed, BiFunction<Bizcal, String, Object> named,
            @Nullable BiFunction<Bizcal, String, Object> withToday) {

        Query(String label, Function<Bizcal, Object> unnamed, BiFunction<Bizcal, String, Object> named) {
            this(label, unnamed, named, null);
        }
    }

    private static final LocalDate JUN10 = LocalDate.of(2024, 6, 10);
    private static final LocalDate JUN14 = LocalDate.of(2024, 6, 14);
    private static final LocalDate JUN15 = LocalDate.of(2024, 6, 15);
    private static final LocalDate JUN16 = LocalDate.of(2024, 6, 16);
    private static final LocalDate JUN25 = LocalDate.of(2024, 6, 25);
    private static final LocalDate MAY10 = LocalDate.of(2024, 5, 10);
    private static final YearMonth YM = YearMonth.of(2024, 6);
    private static final Year Y = Year.of(2024);

    private static List<Query> queries() {
        return List.of(
                new Query("today()", Bizcal::today, Bizcal::today),
                new Query("now()", Bizcal::now, Bizcal::now),

                new Query("yearMonth()", Bizcal::yearMonth, Bizcal::yearMonth, (b, n) -> b.yearMonth(n, b.today(n))),
                new Query("yearMonth(date)", b -> b.yearMonth(JUN25), (b, n) -> b.yearMonth(n, JUN25)),

                new Query("firstDayOfYearMonth()", Bizcal::firstDayOfYearMonth, Bizcal::firstDayOfYearMonth,
                        (b, n) -> b.firstDayOfYearMonth(n, b.today(n))),
                new Query("firstDayOfYearMonth(date)", b -> b.firstDayOfYearMonth(JUN25), (b, n) -> b.firstDayOfYearMonth(n, JUN25)),
                new Query("firstDayOfYearMonth(yearMonth)", b -> b.firstDayOfYearMonth(YM), (b, n) -> b.firstDayOfYearMonth(n, YM)),

                new Query("lastDayOfYearMonth()", Bizcal::lastDayOfYearMonth, Bizcal::lastDayOfYearMonth,
                        (b, n) -> b.lastDayOfYearMonth(n, b.today(n))),
                new Query("lastDayOfYearMonth(date)", b -> b.lastDayOfYearMonth(JUN25), (b, n) -> b.lastDayOfYearMonth(n, JUN25)),
                new Query("lastDayOfYearMonth(yearMonth)", b -> b.lastDayOfYearMonth(YM), (b, n) -> b.lastDayOfYearMonth(n, YM)),

                new Query("year()", Bizcal::year, Bizcal::year, (b, n) -> b.year(n, b.today(n))),
                new Query("year(date)", b -> b.year(MAY10), (b, n) -> b.year(n, MAY10)),

                new Query("firstDayOfYear()", Bizcal::firstDayOfYear, Bizcal::firstDayOfYear,
                        (b, n) -> b.firstDayOfYear(n, b.today(n))),
                new Query("firstDayOfYear(date)", b -> b.firstDayOfYear(MAY10), (b, n) -> b.firstDayOfYear(n, MAY10)),
                new Query("firstDayOfYear(year)", b -> b.firstDayOfYear(Y), (b, n) -> b.firstDayOfYear(n, Y)),

                new Query("lastDayOfYear()", Bizcal::lastDayOfYear, Bizcal::lastDayOfYear,
                        (b, n) -> b.lastDayOfYear(n, b.today(n))),
                new Query("lastDayOfYear(date)", b -> b.lastDayOfYear(MAY10), (b, n) -> b.lastDayOfYear(n, MAY10)),
                new Query("lastDayOfYear(year)", b -> b.lastDayOfYear(Y), (b, n) -> b.lastDayOfYear(n, Y)),

                new Query("isWorkday()", Bizcal::isWorkday, Bizcal::isWorkday, (b, n) -> b.isWorkday(n, b.today(n))),
                new Query("isWorkday(date)", b -> b.isWorkday(JUN16), (b, n) -> b.isWorkday(n, JUN16)),

                new Query("adjust(method)", b -> b.adjust(AdjustMethod.FOLLOWING), (b, n) -> b.adjust(n, AdjustMethod.FOLLOWING),
                        (b, n) -> b.adjust(n, b.today(n), AdjustMethod.FOLLOWING)),
                new Query("adjust(date, method)", b -> b.adjust(JUN14, AdjustMethod.FOLLOWING),
                        (b, n) -> b.adjust(n, JUN14, AdjustMethod.FOLLOWING)),

                new Query("getNumberOfWorkday(to)", b -> b.getNumberOfWorkday(LocalDate.of(2024, 6, 30)),
                        (b, n) -> b.getNumberOfWorkday(n, LocalDate.of(2024, 6, 30)),
                        (b, n) -> b.getNumberOfWorkday(n, b.today(n), LocalDate.of(2024, 6, 30))),
                new Query("getNumberOfWorkday(from, to)", b -> b.getNumberOfWorkday(JUN10, JUN15),
                        (b, n) -> b.getNumberOfWorkday(n, JUN10, JUN15)),

                new Query("getNextWorkday(n)", b -> b.getNextWorkday(2), (b, n) -> b.getNextWorkday(n, 2),
                        (b, n) -> b.getNextWorkday(n, b.today(n), 2)),
                new Query("getNextWorkday(from, n)", b -> b.getNextWorkday(JUN14, 1), (b, n) -> b.getNextWorkday(n, JUN14, 1)),

                new Query("getPreviousWorkday(n)", b -> b.getPreviousWorkday(1), (b, n) -> b.getPreviousWorkday(n, 1),
                        (b, n) -> b.getPreviousWorkday(n, b.today(n), 1)),
                new Query("getPreviousWorkday(from, n)", b -> b.getPreviousWorkday(JUN15, 1),
                        (b, n) -> b.getPreviousWorkday(n, JUN15, 1)));
    }

    @BeforeAll
    static void setUp() {
        YamlFixture f = new YamlFixture(dir)
                .calendar("alpha", """
                        id: alpha
                        timezone: Asia/Tokyo
                        coverage: {from: 2022-01-01, to: 2027-12-31}
                        businessDate: {source: clock}
                        workdays:
                          weekdays: [MON, TUE, WED, THU, FRI]
                        months:
                          rules: [{closing: {day: end}}]
                        years:
                          rules: [{startMonth: 4}]
                        """)
                .calendar("beta", """
                        id: beta
                        timezone: Asia/Tokyo
                        coverage: {from: 2022-01-01, to: 2027-12-31}
                        businessDate: {source: managed}
                        workdays:
                          weekdays: [SUN, MON, TUE, WED, THU]
                        months:
                          rules: [{closing: {day: 20}}]
                        years:
                          rules: [{startMonth: 10}]
                        """);
        var store = new InMemoryBusinessDateStore();
        store.setBusinessDate("beta", LocalDate.of(2024, 6, 22));
        Clock clock = Clock.fixed(LocalDateTime.parse("2024-06-12T12:00:00").toInstant(ZoneOffset.ofHours(9)), ZoneOffset.UTC);
        alphaDefault = DefaultBizcal.builder().source(f.source()).defaultCalendar("alpha")
                .businessDateStore(store).clock(clock).build();
        betaDefault = DefaultBizcal.builder().source(f.source()).defaultCalendar("beta")
                .businessDateStore(store).clock(clock).build();
    }

    @TestFactory
    Stream<DynamicTest> オーバーロードの振り分け() {
        return queries().stream().map(q -> dynamicTest(q.label(), () -> {
            Object alpha = q.named().apply(alphaDefault, "alpha");
            Object beta = q.named().apply(alphaDefault, "beta");
            // 2つのカレンダーで結果が異なること（振り分けの誤りを検出できる前提）
            assertThat(alpha).as("alpha と beta の結果").isNotEqualTo(beta);
            // 名前あり版は、標準カレンダーに関係なく指定したカレンダーで計算する
            assertThat(q.named().apply(betaDefault, "alpha")).as("名前あり（標準 beta）").isEqualTo(alpha);
            assertThat(q.named().apply(betaDefault, "beta")).as("名前あり（標準 beta）").isEqualTo(beta);
            // 名前なし版は、標準カレンダーで計算する
            assertThat(q.unnamed().apply(alphaDefault)).as("名前なし（標準 alpha）").isEqualTo(alpha);
            assertThat(q.unnamed().apply(betaDefault)).as("名前なし（標準 beta）").isEqualTo(beta);
            // 日付を省略した版は、そのカレンダーの業務日付を指定した版と同じ結果
            var withToday = q.withToday();
            if (withToday != null) {
                assertThat(withToday.apply(alphaDefault, "alpha")).as("業務日付を指定した版（alpha）").isEqualTo(alpha);
                assertThat(withToday.apply(alphaDefault, "beta")).as("業務日付を指定した版（beta）").isEqualTo(beta);
            }
        }));
    }

    @TestFactory
    Stream<DynamicTest> 期待値() {
        // 振り分けの確認とは別に、代表的な値が手計算と一致することを確かめる
        record Expected(String label, Object alpha, Object beta) {
        }
        List<Expected> expected = List.of(
                new Expected("today()", LocalDate.of(2024, 6, 12), LocalDate.of(2024, 6, 22)),
                new Expected("now()", LocalDateTime.of(2024, 6, 12, 12, 0), LocalDateTime.of(2024, 6, 22, 12, 0)),
                new Expected("yearMonth()", YearMonth.of(2024, 6), YearMonth.of(2024, 7)),
                new Expected("firstDayOfYearMonth(yearMonth)", LocalDate.of(2024, 6, 1), LocalDate.of(2024, 5, 21)),
                new Expected("lastDayOfYearMonth(date)", LocalDate.of(2024, 6, 30), LocalDate.of(2024, 7, 20)),
                new Expected("year()", Year.of(2024), Year.of(2023)),
                new Expected("firstDayOfYear(year)", LocalDate.of(2024, 4, 1), LocalDate.of(2024, 9, 21)),
                new Expected("lastDayOfYear(year)", LocalDate.of(2025, 3, 31), LocalDate.of(2025, 9, 20)),
                new Expected("isWorkday(date)", false, true),
                new Expected("adjust(method)", LocalDate.of(2024, 6, 12), LocalDate.of(2024, 6, 23)),
                new Expected("getNumberOfWorkday(from, to)", 5, 4),
                new Expected("getNumberOfWorkday(to)", 13, 6),
                new Expected("getNextWorkday(n)", LocalDate.of(2024, 6, 13), LocalDate.of(2024, 6, 24)),
                new Expected("getPreviousWorkday(from, n)", LocalDate.of(2024, 6, 14), LocalDate.of(2024, 6, 13)));
        return expected.stream().map(e -> dynamicTest(e.label(), () -> {
            Query q = queries().stream().filter(x -> x.label().equals(e.label())).findFirst().orElseThrow();
            assertThat(q.named().apply(alphaDefault, "alpha")).isEqualTo(e.alpha());
            assertThat(q.named().apply(alphaDefault, "beta")).isEqualTo(e.beta());
        }));
    }
}
