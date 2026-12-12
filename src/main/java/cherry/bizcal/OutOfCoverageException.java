package cherry.bizcal;

import java.io.Serial;
import java.time.LocalDate;

/**
 * 有効範囲外の日付で問い合わせたとき、または結果が有効範囲外になるときに送出する。
 */
public class OutOfCoverageException extends BizcalException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String calendarName;
    private final LocalDate coverageFrom;
    private final LocalDate coverageTo;

    public OutOfCoverageException(String calendarName, LocalDate coverageFrom, LocalDate coverageTo, String detail) {
        super(detail + " (カレンダー: " + calendarName + ", 有効範囲: " + coverageFrom + "〜" + coverageTo + ")");
        this.calendarName = calendarName;
        this.coverageFrom = coverageFrom;
        this.coverageTo = coverageTo;
    }

    /** カレンダー名。 */
    public String getCalendarName() {
        return calendarName;
    }

    /** 有効範囲の初日。 */
    public LocalDate getCoverageFrom() {
        return coverageFrom;
    }

    /** 有効範囲の末日。 */
    public LocalDate getCoverageTo() {
        return coverageTo;
    }
}
