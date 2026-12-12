package cherry.bizcal.definition;

import java.time.DayOfWeek;
import java.util.List;

/**
 * 営業日の定義。
 *
 * @param weekdays    営業曜日（1つ以上）
 * @param holidaySets 参照する休日セットの識別子
 * @param exceptions  例外
 */
public record WorkdaysDefinition(List<DayOfWeek> weekdays, List<String> holidaySets, List<WorkdayException> exceptions) {

    public WorkdaysDefinition {
        weekdays = List.copyOf(weekdays);
        holidaySets = List.copyOf(holidaySets);
        exceptions = List.copyOf(exceptions);
    }
}
