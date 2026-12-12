package cherry.bizcal.definition;

import java.time.LocalDate;
import java.util.Objects;

/**
 * 両端を含む日付の範囲。
 *
 * @param from 初日
 * @param to   末日
 */
public record DateRange(LocalDate from, LocalDate to) {

    public DateRange {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
    }

    /** 日付が範囲に含まれるなら {@code true}。 */
    public boolean contains(LocalDate date) {
        return !date.isBefore(from) && !date.isAfter(to);
    }

    /** 他の範囲を完全に覆うなら {@code true}。 */
    public boolean covers(DateRange other) {
        return !other.from.isBefore(from) && !other.to.isAfter(to);
    }

    @Override
    public String toString() {
        return from + "〜" + to;
    }
}
