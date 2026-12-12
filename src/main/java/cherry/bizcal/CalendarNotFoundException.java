package cherry.bizcal;

import java.io.Serial;

/**
 * 未定義のカレンダー名で問い合わせたときに送出する。
 */
public class CalendarNotFoundException extends BizcalException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String calendarName;

    public CalendarNotFoundException(String calendarName) {
        super("カレンダーが定義されていません: " + calendarName);
        this.calendarName = calendarName;
    }

    /** 問い合わせたカレンダー名。 */
    public String getCalendarName() {
        return calendarName;
    }
}
