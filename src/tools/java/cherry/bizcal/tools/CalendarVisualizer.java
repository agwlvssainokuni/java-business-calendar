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
package cherry.bizcal.tools;

import cherry.bizcal.Bizcal;
import cherry.bizcal.BizcalException;
import cherry.bizcal.OutOfCoverageException;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.definition.ClosingException;
import cherry.bizcal.definition.ClosingRule;
import cherry.bizcal.definition.Holiday;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.definition.MonthRule;
import cherry.bizcal.definition.WorkdayException;
import cherry.bizcal.definition.YearRule;
import cherry.bizcal.engine.DefaultBizcal;
import cherry.bizcal.spi.InMemoryBusinessDateStore;
import cherry.bizcal.yaml.YamlCalendarSource;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * カレンダー定義を Markdown に可視化する。業務年1年分の、業務年月の一覧と月ごとのカレンダーを出力する。
 *
 * <p>営業日・締め日・業務年月・業務年はライブラリ（{@link Bizcal}）で計算するので、表示は実際の問い合わせの結果と一致する。
 * 定義そのもの（規則の内容、休日の名称、休業の理由）は定義のモデルから読む。</p>
 *
 * <pre>
 * ./gradlew visualize --args="--calendar jp-standard --year 2025"
 * ./gradlew visualize --args="--dir conf/bizcal --calendar tokyo-head --year 2025 --out build/tokyo-head-2025.md"
 * </pre>
 */
public final class CalendarVisualizer {

    private static final String USAGE = """
            使い方: CalendarVisualizer --calendar <id> [--year <業務年>] [--dir <定義のディレクトリ>] [--out <出力ファイル>]
              --calendar  可視化するカレンダーの id（必須）
              --year      業務年（既定: 今日を含む業務年）
              --dir       定義のディレクトリ（既定: examples/bizcal）
              --out       出力ファイル（既定: 標準出力）
            """;

    private final CalendarDefinition calendar;
    private final Bizcal bizcal;
    /** 日付ごとの休日の名称（休日セットの id つき）。 */
    private final Map<LocalDate, List<String>> holidayNames = new HashMap<>();
    private final Map<LocalDate, Boolean> exceptions = new HashMap<>();
    private final Map<YearMonth, LocalDate> closingExceptions = new HashMap<>();

    CalendarVisualizer(CalendarDefinition calendar, CalendarDefinitions definitions, Bizcal bizcal) {
        this.calendar = calendar;
        this.bizcal = bizcal;
        Map<String, HolidaySetDefinition> sets = definitions.holidaySets().stream()
                .collect(Collectors.toMap(HolidaySetDefinition::id, h -> h));
        for (String id : calendar.workdays().holidaySets()) {
            HolidaySetDefinition hs = sets.get(id);
            if (hs == null) {
                continue;
            }
            for (Holiday h : hs.dates()) {
                String name = h.name() == null ? "休日" : h.name();
                holidayNames.computeIfAbsent(h.date(), _ -> new ArrayList<>()).add(name + "【" + id + "】");
            }
        }
        for (WorkdayException ex : calendar.workdays().exceptions()) {
            exceptions.put(ex.date(), ex.workday());
        }
        for (ClosingException ex : calendar.months().exceptions()) {
            closingExceptions.put(ex.month(), ex.closing());
        }
    }

    static void main(String[] args) throws IOException {
        try {
            run(args);
        } catch (IllegalArgumentException | BizcalException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    private static void run(String[] args) throws IOException {
        Map<String, String> options = parse(args);
        String id = options.get("--calendar");
        if (id == null) {
            System.err.print(USAGE);
            System.exit(2);
            return;
        }
        Path dir = Path.of(options.getOrDefault("--dir", "examples/bizcal"));
        CalendarDefinitions definitions = new YamlCalendarSource(dir).load();
        CalendarDefinition calendar = definitions.calendars().stream().filter(c -> c.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("カレンダーが定義されていません: " + id + "（定義済み: "
                        + definitions.calendars().stream().map(CalendarDefinition::id).collect(Collectors.joining(", ")) + "）"));
        DefaultBizcal bizcal = DefaultBizcal.builder()
                .source(() -> definitions)
                .defaultCalendar(id)
                .businessDateStore(new InMemoryBusinessDateStore())
                .build();

        Year year;
        String y = options.get("--year");
        if (y != null) {
            year = Year.of(Integer.parseInt(y));
        } else {
            year = bizcal.year(id, LocalDate.now(calendar.timezone()));
        }
        String markdown = new CalendarVisualizer(calendar, definitions, bizcal).render(year);

        String out = options.get("--out");
        if (out == null) {
            PrintStream stdout = new PrintStream(System.out, true, StandardCharsets.UTF_8);
            stdout.print(markdown);
        } else {
            Path path = Path.of(out);
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.writeString(path, markdown, StandardCharsets.UTF_8);
            System.err.println("出力しました: " + path.toAbsolutePath());
        }
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String key = args[i];
            if (!List.of("--calendar", "--year", "--dir", "--out").contains(key) || i + 1 >= args.length) {
                throw new IllegalArgumentException("引数が正しくありません: " + String.join(" ", args) + "\n" + USAGE);
            }
            options.put(key, args[++i]);
        }
        return options;
    }

    // ---- 出力 ----

    /** 業務年 1 年分を Markdown にする。 */
    String render(Year year) {
        String id = calendar.id();
        LocalDate coverageFrom = calendar.coverage().from();
        LocalDate coverageTo = calendar.coverage().to();
        YearMonth startMonth = startMonthOf(year.getValue());
        YearMonth endMonth = startMonthOf(year.getValue() + 1).minusMonths(1);
        LocalDate yearFirst = orNull(() -> bizcal.firstDayOfYear(id, year));
        LocalDate yearLast = orNull(() -> bizcal.lastDayOfYear(id, year));
        // 表示する日付の範囲（業務年のうち有効範囲内）
        LocalDate from = yearFirst != null ? yearFirst : firstKnownDay(startMonth, endMonth, coverageFrom);
        LocalDate to = yearLast != null ? yearLast : lastKnownDay(startMonth, endMonth, coverageTo);
        if (from == null || to == null) {
            throw new IllegalArgumentException("業務年 " + year + " は有効範囲（" + coverageFrom + "〜" + coverageTo + "）の外です");
        }

        StringBuilder md = new StringBuilder();
        md.append("# ").append(id).append(" 業務年 ").append(year).append("（")
                .append(yearFirst != null ? format(yearFirst) : "有効範囲外").append("〜")
                .append(yearLast != null ? format(yearLast) : "有効範囲外").append("）\n\n");
        if (yearFirst == null || yearLast == null) {
            md.append("> 業務年の一部が有効範囲（").append(coverageFrom).append("〜").append(coverageTo)
                    .append("）の外にあります。範囲内の日付だけを表示します。\n\n");
        }
        renderDefinition(md);
        renderMonths(md, startMonth, endMonth);
        renderCalendars(md, from, to);
        return md.toString();
    }

    private void renderDefinition(StringBuilder md) {
        md.append("## 定義\n\n| 項目 | 内容 |\n| --- | --- |\n");
        row(md, "タイムゾーン", calendar.timezone().getId());
        row(md, "有効範囲", calendar.coverage().from() + "〜" + calendar.coverage().to());
        var bd = calendar.businessDate();
        row(md, "業務日付", bd.source() == BusinessDateSource.CLOCK
                ? "clock（日替わり " + (bd.dayStart() == null ? LocalTime.MIDNIGHT : bd.dayStart()) + "）"
                : "managed（日替わり処理が設定）");
        row(md, "営業曜日", calendar.workdays().weekdays().stream().map(CalendarVisualizer::dow).collect(Collectors.joining(" ")));
        row(md, "休日セット", calendar.workdays().holidaySets().isEmpty() ? "なし"
                : String.join(", ", calendar.workdays().holidaySets()));
        row(md, "営業日の例外", exceptions.isEmpty() ? "なし" : exceptions.size() + " 件");
        List<String> rules = new ArrayList<>();
        for (MonthRule r : calendar.months().rules()) {
            rules.add((r.from() == null ? "" : r.from() + "〜: ") + closing(r.closing()));
        }
        row(md, "締め日", String.join("<br>", rules));
        row(md, "締め日の例外", calendar.months().exceptions().isEmpty() ? "なし"
                : calendar.months().exceptions().stream().map(e -> e.month() + " → " + e.closing())
                        .collect(Collectors.joining("<br>")));
        List<String> years = new ArrayList<>();
        for (YearRule r : calendar.years().rules()) {
            years.add((r.from() == null ? "" : r.from() + "〜: ") + r.startMonth() + " 月始まり");
        }
        row(md, "業務年", String.join("<br>", years));
        md.append('\n');
    }

    private void renderMonths(StringBuilder md, YearMonth startMonth, YearMonth endMonth) {
        String id = calendar.id();
        md.append("## 業務年月\n\n| 業務年月 | 初日 | 末日（締め日） | 日数 | 営業日数 | 備考 |\n| --- | --- | --- | ---: | ---: | --- |\n");
        int totalDays = 0;
        int totalWorkdays = 0;
        boolean complete = true;
        for (YearMonth m = startMonth; !m.isAfter(endMonth); m = m.plusMonths(1)) {
            YearMonth month = m;
            LocalDate first = orNull(() -> bizcal.firstDayOfYearMonth(id, month));
            LocalDate last = orNull(() -> bizcal.lastDayOfYearMonth(id, month));
            String days = "";
            String workdays = "";
            if (first != null && last != null) {
                int d = (int) (last.toEpochDay() - first.toEpochDay() + 1);
                int w = bizcal.getNumberOfWorkday(id, first, last);
                days = Integer.toString(d);
                workdays = Integer.toString(w);
                totalDays += d;
                totalWorkdays += w;
            } else {
                complete = false;
            }
            String note = closingExceptions.containsKey(month) ? "締め日の例外" : "";
            md.append("| ").append(month).append(" | ").append(first == null ? "有効範囲外" : format(first))
                    .append(" | ").append(last == null ? "有効範囲外" : format(last))
                    .append(" | ").append(days).append(" | ").append(workdays).append(" | ").append(note).append(" |\n");
        }
        if (complete) {
            md.append("| **合計** | | | **").append(totalDays).append("** | **").append(totalWorkdays).append("** | |\n");
        }
        md.append('\n');
    }

    private void renderCalendars(StringBuilder md, LocalDate from, LocalDate to) {
        String id = calendar.id();
        md.append("## カレンダー\n\n")
                .append("凡例: `12` 営業日、`~~12~~` 休業日、`◆` 締め日（業務年月の末日）。業務年の範囲外の日は空欄。\n\n");
        for (YearMonth ym = YearMonth.from(from); !ym.isAfter(YearMonth.from(to)); ym = ym.plusMonths(1)) {
            md.append("### ").append(ym.getYear()).append(" 年 ").append(ym.getMonthValue()).append(" 月\n\n");
            md.append("| 月 | 火 | 水 | 木 | 金 | 土 | 日 |\n| :---: | :---: | :---: | :---: | :---: | :---: | :---: |\n");
            LocalDate first = ym.atDay(1);
            int lead = first.getDayOfWeek().getValue() - 1;
            List<String> cells = new ArrayList<>();
            for (int i = 0; i < lead; i++) {
                cells.add(" ");
            }
            List<String> notes = new ArrayList<>();
            int workdays = 0;
            for (LocalDate d = first; !d.isAfter(ym.atEndOfMonth()); d = d.plusDays(1)) {
                if (d.isBefore(from) || d.isAfter(to)) {
                    cells.add(" ");
                    continue;
                }
                boolean workday = bizcal.isWorkday(id, d);
                if (workday) {
                    workdays++;
                }
                boolean closing = bizcal.lastDayOfYearMonth(id, bizcal.yearMonth(id, d)).equals(d);
                String day = Integer.toString(d.getDayOfMonth());
                cells.add((workday ? day : "~~" + day + "~~") + (closing ? " ◆" : ""));
                String reason = reason(d);
                if (reason != null) {
                    notes.add("- " + d.getMonthValue() + "/" + d.getDayOfMonth() + "（" + dow(d.getDayOfWeek()) + "）" + reason);
                }
            }
            while (cells.size() % 7 != 0) {
                cells.add(" ");
            }
            for (int i = 0; i < cells.size(); i += 7) {
                List<String> week = cells.subList(i, i + 7);
                if (week.stream().allMatch(String::isBlank)) {
                    continue; // 表示する日がない週（業務年の範囲外）は出さない
                }
                md.append("| ").append(String.join(" | ", week)).append(" |\n");
            }
            md.append("\n営業日 ").append(workdays).append(" 日\n");
            if (!notes.isEmpty()) {
                md.append('\n').append(String.join("\n", notes)).append('\n');
            }
            md.append('\n');
        }
    }

    /** 営業曜日だけでは説明できない日の理由。説明が不要なら null。 */
    private @Nullable String reason(LocalDate d) {
        Boolean ex = exceptions.get(d);
        if (ex != null) {
            return ex ? "営業（例外）" : "休業（例外）";
        }
        List<String> names = holidayNames.get(d);
        if (names != null) {
            return String.join("、", names);
        }
        return null;
    }

    // ---- 補助 ----

    /** 業務年 Y の開始月 S(Y)。 */
    private YearMonth startMonthOf(int year) {
        List<YearRule> rules = calendar.years().rules();
        int startMonth = rules.getFirst().startMonth();
        for (YearRule r : rules) {
            Year from = r.from();
            if (from != null && from.getValue() <= year) {
                startMonth = r.startMonth();
            }
        }
        return YearMonth.of(year, startMonth);
    }

    /**
     * 業務年の初日が有効範囲外のとき、業務年のうち有効範囲内の最初の日。業務年が有効範囲にかからなければ null。
     * 初日が分かる最初の業務年月の初日か、それより前の業務年月の一部が範囲内なら有効範囲の初日。
     */
    private @Nullable LocalDate firstKnownDay(YearMonth startMonth, YearMonth endMonth, LocalDate coverageFrom) {
        for (YearMonth m = startMonth; !m.isAfter(endMonth); m = m.plusMonths(1)) {
            YearMonth month = m;
            if (orNull(() -> bizcal.lastDayOfYearMonth(calendar.id(), month)) != null) {
                LocalDate first = orNull(() -> bizcal.firstDayOfYearMonth(calendar.id(), month));
                return first != null ? first : coverageFrom;
            }
        }
        return null;
    }

    /**
     * 業務年の末日が有効範囲外のとき、業務年のうち有効範囲内の最後の日。業務年が有効範囲にかからなければ null。
     */
    private @Nullable LocalDate lastKnownDay(YearMonth startMonth, YearMonth endMonth, LocalDate coverageTo) {
        for (YearMonth m = endMonth; !m.isBefore(startMonth); m = m.minusMonths(1)) {
            YearMonth month = m;
            if (orNull(() -> bizcal.firstDayOfYearMonth(calendar.id(), month)) != null) {
                LocalDate last = orNull(() -> bizcal.lastDayOfYearMonth(calendar.id(), month));
                return last != null ? last : coverageTo;
            }
        }
        return null;
    }

    private static String closing(ClosingRule rule) {
        String day = rule.day().endOfMonth() ? "月末" : rule.day().day() + " 日";
        return switch (rule.adjust()) {
            case NONE -> day;
            case PRECEDING -> day + "（休業日なら前営業日）";
            case FOLLOWING -> day + "（休業日なら翌営業日）";
        };
    }

    private static void row(StringBuilder md, String name, String value) {
        md.append("| ").append(name).append(" | ").append(value).append(" |\n");
    }

    private static String format(LocalDate d) {
        return d + "（" + dow(d.getDayOfWeek()) + "）";
    }

    private static String dow(DayOfWeek dow) {
        return dow.getDisplayName(TextStyle.SHORT, Locale.JAPANESE);
    }

    private static @Nullable LocalDate orNull(Supplier<LocalDate> query) {
        try {
            return query.get();
        } catch (OutOfCoverageException e) {
            return null;
        }
    }
}
