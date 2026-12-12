package cherry.bizcal.definition;

import java.util.List;

/**
 * 供給元が返す、すべてのカレンダー定義と休日セット。
 *
 * @param calendars   カレンダー定義
 * @param holidaySets 休日セット
 */
public record CalendarDefinitions(List<CalendarDefinition> calendars, List<HolidaySetDefinition> holidaySets) {

    public CalendarDefinitions {
        calendars = List.copyOf(calendars);
        holidaySets = List.copyOf(holidaySets);
    }
}
