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
