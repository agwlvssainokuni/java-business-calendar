package cherry.bizcal.definition;

import java.time.LocalDate;
import java.util.Objects;

/**
 * 1つのカレンダーだけに適用する、日付単位の営業・休業の指定。
 *
 * @param date    日付
 * @param workday 営業するなら {@code true}
 */
public record WorkdayException(LocalDate date, boolean workday) {

    public WorkdayException {
        Objects.requireNonNull(date, "date");
    }
}
