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

package cherry.bizcal.yaml;

import cherry.bizcal.AdjustMethod;
import cherry.bizcal.CalendarDefinitionException;
import cherry.bizcal.DefinitionError;
import cherry.bizcal.definition.BusinessDateDefinition;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.ClosingDay;
import cherry.bizcal.definition.ClosingException;
import cherry.bizcal.definition.ClosingRule;
import cherry.bizcal.definition.DateRange;
import cherry.bizcal.definition.Holiday;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.definition.MonthRule;
import cherry.bizcal.definition.MonthsDefinition;
import cherry.bizcal.definition.WorkdayException;
import cherry.bizcal.definition.WorkdaysDefinition;
import cherry.bizcal.definition.YearRule;
import cherry.bizcal.definition.YearsDefinition;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import org.snakeyaml.engine.v2.nodes.Tag;
import org.snakeyaml.engine.v2.schema.FailsafeSchema;

/**
 * YAML で書かれたカレンダー定義・休日セットを解析し、書式を検証する。
 *
 * <p>スカラー値はすべて文字列として読み、この解析器が型を解釈する（YAML の暗黙の型変換は使わない）。
 * そのため、日付が JVM のタイムゾーンに左右されることはない。日付は {@code 2025-01-01}、年月は
 * {@code 2025-04} の ISO 8601 形式だけを受け付ける。未知の項目はエラーにする。</p>
 */
public final class YamlDefinitionParser {

    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern YEAR_MONTH = Pattern.compile("\\d{4}-\\d{2}");
    private static final Pattern YEAR = Pattern.compile("\\d{4}");
    private static final Pattern TIME = Pattern.compile("\\d{2}:\\d{2}");
    private static final Pattern NUMBER = Pattern.compile("\\d{1,4}");
    private static final Map<String, DayOfWeek> WEEKDAYS = Map.of(
            "MON", DayOfWeek.MONDAY, "TUE", DayOfWeek.TUESDAY, "WED", DayOfWeek.WEDNESDAY,
            "THU", DayOfWeek.THURSDAY, "FRI", DayOfWeek.FRIDAY, "SAT", DayOfWeek.SATURDAY, "SUN", DayOfWeek.SUNDAY);

    private final String origin;
    private final List<DefinitionError> errors;

    private YamlDefinitionParser(String origin, List<DefinitionError> errors) {
        this.origin = origin;
        this.errors = errors;
    }

    /**
     * カレンダー定義を解析する。
     *
     * @param origin     定義の出所（エラー報告に使う）
     * @param expectedId 期待する id（ファイル名から求めたもの）。照合しないなら null
     * @param yaml       YAML 文書
     * @return 定義
     * @throws CalendarDefinitionException 書式のエラーがある場合
     */
    public static CalendarDefinition parseCalendar(String origin, @Nullable String expectedId, String yaml) {
        List<DefinitionError> errors = new ArrayList<>();
        CalendarDefinition def = parseCalendar(origin, expectedId, yaml, errors);
        if (!errors.isEmpty()) {
            throw new CalendarDefinitionException(errors);
        }
        return Objects.requireNonNull(def);
    }

    /**
     * 休日セットを解析する。
     *
     * @param origin     定義の出所（エラー報告に使う）
     * @param expectedId 期待する id（ファイル名から求めたもの）。照合しないなら null
     * @param yaml       YAML 文書
     * @return 定義
     * @throws CalendarDefinitionException 書式のエラーがある場合
     */
    public static HolidaySetDefinition parseHolidaySet(String origin, @Nullable String expectedId, String yaml) {
        List<DefinitionError> errors = new ArrayList<>();
        HolidaySetDefinition def = parseHolidaySet(origin, expectedId, yaml, errors);
        if (!errors.isEmpty()) {
            throw new CalendarDefinitionException(errors);
        }
        return Objects.requireNonNull(def);
    }

    /** エラーを errors に追加し、エラーがあれば null を返す。 */
    static @Nullable CalendarDefinition parseCalendar(String origin, @Nullable String expectedId, String yaml,
            List<DefinitionError> errors) {
        YamlDefinitionParser p = new YamlDefinitionParser(origin, errors);
        int before = errors.size();
        CalendarDefinition def = p.calendar(p.load(yaml), expectedId);
        return errors.size() == before ? def : null;
    }

    /** エラーを errors に追加し、エラーがあれば null を返す。 */
    static @Nullable HolidaySetDefinition parseHolidaySet(String origin, @Nullable String expectedId, String yaml,
            List<DefinitionError> errors) {
        YamlDefinitionParser p = new YamlDefinitionParser(origin, errors);
        int before = errors.size();
        HolidaySetDefinition def = p.holidaySet(p.load(yaml), expectedId);
        return errors.size() == before ? def : null;
    }

    // ---- 文書 ----

    private @Nullable Object load(String yaml) {
        LoadSettings settings = LoadSettings.builder()
                .setLabel(origin)
                .setSchema(new FailsafeSchema())
                // FailsafeSchema には null の構築方法がないため、空の値（"key:"）や空の文書を null として読む。
                // 空の値は、項目ごとに「値がありません」として報告する。
                .setTagConstructors(Map.of(Tag.NULL, node -> null))
                .setAllowDuplicateKeys(false)
                .setMaxAliasesForCollections(10)
                .build();
        try {
            Object doc = new Load(settings).loadFromString(yaml);
            if (doc == null) {
                error("", "定義が空です");
            }
            return doc;
        } catch (YamlEngineException e) {
            error("", "YAML として解析できません: " + e.getMessage());
            return null;
        } catch (RuntimeException e) {
            // ライブラリの想定外の例外も、定義エラーとして報告する
            error("", "YAML として解析できません: " + e);
            return null;
        }
    }

    private @Nullable CalendarDefinition calendar(@Nullable Object doc, @Nullable String expectedId) {
        if (doc == null) {
            return null;
        }
        Map<String, @Nullable Object> m = map(doc, "");
        if (m == null || !keys(m, "", Set.of("id", "timezone", "coverage", "businessDate", "workdays", "months", "years"),
                Set.of("id", "timezone", "coverage", "businessDate", "workdays", "months", "years"))) {
            return null;
        }
        String id = id(m.get("id"), expectedId);
        ZoneId timezone = timezone(m.get("timezone"), "timezone");
        DateRange coverage = range(m.get("coverage"), "coverage");
        BusinessDateDefinition businessDate = businessDate(m.get("businessDate"), "businessDate");
        WorkdaysDefinition workdays = workdays(m.get("workdays"), "workdays");
        MonthsDefinition months = months(m.get("months"), "months");
        YearsDefinition years = years(m.get("years"), "years");
        if (id == null || timezone == null || coverage == null || businessDate == null || workdays == null
                || months == null || years == null) {
            return null;
        }
        return new CalendarDefinition(origin, id, timezone, coverage, businessDate, workdays, months, years);
    }

    private @Nullable HolidaySetDefinition holidaySet(@Nullable Object doc, @Nullable String expectedId) {
        if (doc == null) {
            return null;
        }
        Map<String, @Nullable Object> m = map(doc, "");
        if (m == null || !keys(m, "", Set.of("id", "coverage", "dates"), Set.of("id", "coverage"))) {
            return null;
        }
        String id = id(m.get("id"), expectedId);
        DateRange coverage = range(m.get("coverage"), "coverage");
        List<Holiday> dates = m.containsKey("dates") ? list(m.get("dates"), "dates", this::holiday) : List.of();
        if (id == null || coverage == null || dates == null) {
            return null;
        }
        return new HolidaySetDefinition(origin, id, coverage, dates);
    }

    private @Nullable Holiday holiday(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("date", "name"), Set.of("date"))) {
            return null;
        }
        LocalDate date = date(m.get("date"), child(path, "date"));
        String name = m.containsKey("name") ? scalar(m.get("name"), child(path, "name")) : null;
        if (date == null || (m.containsKey("name") && name == null)) {
            return null;
        }
        return new Holiday(date, name);
    }

    // ---- カレンダーの各項目 ----

    private @Nullable String id(@Nullable Object v, @Nullable String expectedId) {
        String id = scalar(v, "id");
        if (id == null) {
            return null;
        }
        if (expectedId != null && !id.equals(expectedId)) {
            error("id", "id がファイル名と一致しません: id=" + id + ", ファイル名=" + expectedId);
            return null;
        }
        return id;
    }

    private @Nullable ZoneId timezone(@Nullable Object v, String path) {
        String s = scalar(v, path);
        if (s == null) {
            return null;
        }
        if (!ZoneId.getAvailableZoneIds().contains(s)) {
            error(path, "IANA のタイムゾーン名で指定してください: " + s);
            return null;
        }
        return ZoneId.of(s);
    }

    private @Nullable DateRange range(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("from", "to"), Set.of("from", "to"))) {
            return null;
        }
        LocalDate from = date(m.get("from"), child(path, "from"));
        LocalDate to = date(m.get("to"), child(path, "to"));
        return from == null || to == null ? null : new DateRange(from, to);
    }

    private @Nullable BusinessDateDefinition businessDate(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("source", "dayStart"), Set.of("source"))) {
            return null;
        }
        BusinessDateSource source = switch (scalarOrEmpty(m.get("source"), child(path, "source"))) {
            case "clock" -> BusinessDateSource.CLOCK;
            case "managed" -> BusinessDateSource.MANAGED;
            case "" -> null;
            case String s -> {
                error(child(path, "source"), "clock または managed で指定してください: " + s);
                yield null;
            }
        };
        LocalTime dayStart = null;
        if (m.containsKey("dayStart")) {
            dayStart = time(m.get("dayStart"), child(path, "dayStart"));
            if (dayStart == null) {
                return null;
            }
        }
        return source == null ? null : new BusinessDateDefinition(source, dayStart);
    }

    private @Nullable WorkdaysDefinition workdays(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("weekdays", "holidaySets", "exceptions"), Set.of("weekdays"))) {
            return null;
        }
        List<DayOfWeek> weekdays = list(m.get("weekdays"), child(path, "weekdays"), this::weekday);
        List<String> holidaySets = m.containsKey("holidaySets")
                ? list(m.get("holidaySets"), child(path, "holidaySets"), this::scalar) : List.of();
        List<WorkdayException> exceptions = m.containsKey("exceptions")
                ? list(m.get("exceptions"), child(path, "exceptions"), this::workdayException) : List.of();
        if (weekdays == null || holidaySets == null || exceptions == null) {
            return null;
        }
        return new WorkdaysDefinition(weekdays, holidaySets, exceptions);
    }

    private @Nullable DayOfWeek weekday(@Nullable Object v, String path) {
        String s = scalar(v, path);
        if (s == null) {
            return null;
        }
        DayOfWeek dow = WEEKDAYS.get(s);
        if (dow == null) {
            error(path, "曜日は MON〜SUN で指定してください: " + s);
        }
        return dow;
    }

    private @Nullable WorkdayException workdayException(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("date", "workday"), Set.of("date", "workday"))) {
            return null;
        }
        LocalDate date = date(m.get("date"), child(path, "date"));
        Boolean workday = bool(m.get("workday"), child(path, "workday"));
        return date == null || workday == null ? null : new WorkdayException(date, workday);
    }

    private @Nullable MonthsDefinition months(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("rules", "exceptions"), Set.of("rules"))) {
            return null;
        }
        List<MonthRule> rules = list(m.get("rules"), child(path, "rules"), this::monthRule);
        List<ClosingException> exceptions = m.containsKey("exceptions")
                ? list(m.get("exceptions"), child(path, "exceptions"), this::closingException) : List.of();
        if (rules == null || exceptions == null) {
            return null;
        }
        if (rules.isEmpty()) {
            error(child(path, "rules"), "規則を1つ以上指定してください");
            return null;
        }
        return new MonthsDefinition(rules, exceptions);
    }

    private @Nullable MonthRule monthRule(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("from", "closing"), Set.of("closing"))) {
            return null;
        }
        YearMonth from = null;
        if (m.containsKey("from")) {
            from = yearMonth(m.get("from"), child(path, "from"));
            if (from == null) {
                return null;
            }
        }
        ClosingRule closing = closingRule(m.get("closing"), child(path, "closing"));
        return closing == null ? null : new MonthRule(from, closing);
    }

    private @Nullable ClosingRule closingRule(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("day", "adjust"), Set.of("day"))) {
            return null;
        }
        String dayPath = child(path, "day");
        String dayText = scalar(m.get("day"), dayPath);
        ClosingDay day = null;
        if (dayText != null) {
            if (dayText.equals("end")) {
                day = ClosingDay.END;
            } else if (NUMBER.matcher(dayText).matches() && Integer.parseInt(dayText) >= 1
                    && Integer.parseInt(dayText) <= 31) {
                day = ClosingDay.of(Integer.parseInt(dayText));
            } else {
                error(dayPath, "1〜31 または end で指定してください: " + dayText);
            }
        }
        AdjustMethod adjust = AdjustMethod.NONE;
        if (m.containsKey("adjust")) {
            String adjustPath = child(path, "adjust");
            adjust = switch (scalarOrEmpty(m.get("adjust"), adjustPath)) {
                case "none" -> AdjustMethod.NONE;
                case "preceding" -> AdjustMethod.PRECEDING;
                case "following" -> AdjustMethod.FOLLOWING;
                case "" -> null;
                case String s -> {
                    error(adjustPath, "none、preceding、following のいずれかで指定してください: " + s);
                    yield null;
                }
            };
        }
        return day == null || adjust == null ? null : new ClosingRule(day, adjust);
    }

    private @Nullable ClosingException closingException(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("month", "closing"), Set.of("month", "closing"))) {
            return null;
        }
        YearMonth month = yearMonth(m.get("month"), child(path, "month"));
        LocalDate closing = date(m.get("closing"), child(path, "closing"));
        return month == null || closing == null ? null : new ClosingException(month, closing);
    }

    private @Nullable YearsDefinition years(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("rules"), Set.of("rules"))) {
            return null;
        }
        List<YearRule> rules = list(m.get("rules"), child(path, "rules"), this::yearRule);
        if (rules == null) {
            return null;
        }
        if (rules.isEmpty()) {
            error(child(path, "rules"), "規則を1つ以上指定してください");
            return null;
        }
        return new YearsDefinition(rules);
    }

    private @Nullable YearRule yearRule(@Nullable Object v, String path) {
        Map<String, @Nullable Object> m = map(v, path);
        if (m == null || !keys(m, path, Set.of("from", "startMonth"), Set.of("startMonth"))) {
            return null;
        }
        Year from = null;
        if (m.containsKey("from")) {
            String fromPath = child(path, "from");
            String s = scalar(m.get("from"), fromPath);
            if (s == null) {
                return null;
            }
            if (!YEAR.matcher(s).matches()) {
                error(fromPath, "年は 2025 の形式で指定してください: " + s);
                return null;
            }
            from = Year.of(Integer.parseInt(s));
        }
        String smPath = child(path, "startMonth");
        String sm = scalar(m.get("startMonth"), smPath);
        if (sm == null) {
            return null;
        }
        if (!NUMBER.matcher(sm).matches() || Integer.parseInt(sm) < 1 || Integer.parseInt(sm) > 12) {
            error(smPath, "1〜12 で指定してください: " + sm);
            return null;
        }
        return new YearRule(from, Integer.parseInt(sm));
    }

    // ---- 値 ----

    private @Nullable LocalDate date(@Nullable Object v, String path) {
        String s = scalar(v, path);
        if (s == null) {
            return null;
        }
        if (DATE.matcher(s).matches()) {
            try {
                return LocalDate.parse(s);
            } catch (DateTimeException e) {
                // 下でエラーにする
            }
        }
        error(path, "日付は 2025-01-01 の形式で指定してください: " + s);
        return null;
    }

    private @Nullable YearMonth yearMonth(@Nullable Object v, String path) {
        String s = scalar(v, path);
        if (s == null) {
            return null;
        }
        if (YEAR_MONTH.matcher(s).matches()) {
            try {
                return YearMonth.parse(s);
            } catch (DateTimeException e) {
                // 下でエラーにする
            }
        }
        error(path, "年月は 2025-04 の形式で指定してください: " + s);
        return null;
    }

    private @Nullable LocalTime time(@Nullable Object v, String path) {
        String s = scalar(v, path);
        if (s == null) {
            return null;
        }
        if (TIME.matcher(s).matches()) {
            try {
                return LocalTime.parse(s);
            } catch (DateTimeException e) {
                // 下でエラーにする
            }
        }
        error(path, "時刻は HH:mm の形式で指定してください: " + s);
        return null;
    }

    private @Nullable Boolean bool(@Nullable Object v, String path) {
        String s = scalar(v, path);
        if (s == null) {
            return null;
        }
        return switch (s) {
            case "true" -> Boolean.TRUE;
            case "false" -> Boolean.FALSE;
            default -> {
                error(path, "true または false で指定してください: " + s);
                yield null;
            }
        };
    }

    // ---- 構造 ----

    private @Nullable String scalar(@Nullable Object v, String path) {
        if (v instanceof String s && !s.isEmpty()) {
            return s;
        }
        if (v == null || (v instanceof String s && s.isEmpty())) {
            error(path, "値がありません");
        } else {
            error(path, "単一の値で指定してください");
        }
        return null;
    }

    /** scalar と同じだが、エラーの場合は空文字列を返す（switch で使う）。 */
    private String scalarOrEmpty(@Nullable Object v, String path) {
        String s = scalar(v, path);
        return s == null ? "" : s;
    }

    @SuppressWarnings("unchecked")
    private @Nullable Map<String, @Nullable Object> map(@Nullable Object v, String path) {
        if (v instanceof Map<?, ?> m) {
            for (Object key : m.keySet()) {
                if (!(key instanceof String)) {
                    error(path, "項目名が文字列ではありません: " + key);
                    return null;
                }
            }
            return (Map<String, @Nullable Object>) m;
        }
        error(path, v == null || "".equals(v) ? "値がありません" : "マッピングで指定してください");
        return null;
    }

    private <T> @Nullable List<T> list(@Nullable Object v, String path, BiFunction<@Nullable Object, String, @Nullable T> element) {
        if (!(v instanceof List<?> l)) {
            error(path, v == null || "".equals(v) ? "値がありません" : "リストで指定してください");
            return null;
        }
        List<T> result = new ArrayList<>(l.size());
        boolean ok = true;
        for (int i = 0; i < l.size(); i++) {
            T t = element.apply(l.get(i), path + "[" + i + "]");
            if (t == null) {
                ok = false;
            } else {
                result.add(t);
            }
        }
        return ok ? result : null;
    }

    /** 未知の項目と必須項目を検証する。エラーがあれば false。 */
    private boolean keys(Map<String, @Nullable Object> m, String path, Set<String> allowed, Set<String> required) {
        boolean ok = true;
        for (String key : m.keySet()) {
            if (!allowed.contains(key)) {
                error(child(path, key), "未知の項目です");
                ok = false;
            }
        }
        for (String key : required.stream().sorted().toList()) {
            if (!m.containsKey(key)) {
                error(child(path, key), "必須項目がありません");
                ok = false;
            }
        }
        return ok;
    }

    private static String child(String path, String key) {
        return path.isEmpty() ? key : path + "." + key;
    }

    private void error(String item, String message) {
        errors.add(new DefinitionError(origin, item, message));
    }
}
