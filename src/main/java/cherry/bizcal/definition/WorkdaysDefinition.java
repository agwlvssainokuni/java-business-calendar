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
