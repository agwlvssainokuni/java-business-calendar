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
