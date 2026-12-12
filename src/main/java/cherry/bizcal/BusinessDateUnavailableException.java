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
