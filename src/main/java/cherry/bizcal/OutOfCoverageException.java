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
