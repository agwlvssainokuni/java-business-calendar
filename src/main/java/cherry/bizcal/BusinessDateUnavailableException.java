package cherry.bizcal;

import java.io.Serial;
import org.jspecify.annotations.Nullable;

/**
 * {@code managed} 方式の業務日付を取得できないときに送出する。
 */
public class BusinessDateUnavailableException extends BizcalException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String calendarName;

    public BusinessDateUnavailableException(String calendarName, String detail, @Nullable Throwable cause) {
        super("業務日付を取得できません: " + calendarName + " (" + detail + ")", cause);
        this.calendarName = calendarName;
    }

    /** カレンダー名。 */
    public String getCalendarName() {
        return calendarName;
    }
}
