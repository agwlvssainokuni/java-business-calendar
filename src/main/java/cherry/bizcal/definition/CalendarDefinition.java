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

import java.time.ZoneId;
import java.util.Objects;

/**
 * カレンダーの定義一式。
 *
 * @param origin       定義の出所（エラー報告に使う。例: {@code calendars/tokyo-head.yml}）
 * @param id           識別子
 * @param timezone     タイムゾーン
 * @param coverage     有効範囲
 * @param businessDate 業務日付の定義
 * @param workdays     営業日の定義
 * @param months       業務年月の定義
 * @param years        業務年の定義
 */
public record CalendarDefinition(
        String origin,
        String id,
        ZoneId timezone,
        DateRange coverage,
        BusinessDateDefinition businessDate,
        WorkdaysDefinition workdays,
        MonthsDefinition months,
        YearsDefinition years) {

    public CalendarDefinition {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(timezone, "timezone");
        Objects.requireNonNull(coverage, "coverage");
        Objects.requireNonNull(businessDate, "businessDate");
        Objects.requireNonNull(workdays, "workdays");
        Objects.requireNonNull(months, "months");
        Objects.requireNonNull(years, "years");
    }
}
