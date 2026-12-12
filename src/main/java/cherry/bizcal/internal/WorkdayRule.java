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
package cherry.bizcal.internal;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 営業日の判定。例外、休日セット、営業曜日の順に判定する。
 *
 * <p>休日セットの有効範囲の外では、休日かどうかが分からないため、営業日かどうかも分からない（例外の日を除く）。
 * 分かる範囲は、参照する休日セットの有効範囲の共通部分（参照しなければ無制限）。</p>
 *
 * @param weekdays   営業曜日
 * @param holidays   参照する休日セットの休日の和集合
 * @param exceptions 例外（営業するなら true）
 * @param knownFrom  営業日かどうかが分かる範囲の初日
 * @param knownTo    営業日かどうかが分かる範囲の末日
 */
record WorkdayRule(Set<DayOfWeek> weekdays, Set<LocalDate> holidays, Map<LocalDate, Boolean> exceptions,
        LocalDate knownFrom, LocalDate knownTo) {

    WorkdayRule {
        weekdays = Set.copyOf(weekdays);
        holidays = Set.copyOf(holidays);
        exceptions = Map.copyOf(exceptions);
    }

    /** 営業日かどうか。分からなければ null。 */
    @Nullable Boolean workdayOrUnknown(LocalDate d) {
        Boolean ex = exceptions.get(d);
        if (ex != null) {
            return ex;
        }
        if (d.isBefore(knownFrom) || d.isAfter(knownTo)) {
            return null;
        }
        return !holidays.contains(d) && weekdays.contains(d.getDayOfWeek());
    }

    /** 営業日かどうか。分かる範囲の日付だけを渡すこと。 */
    boolean isWorkday(LocalDate d) {
        Boolean w = workdayOrUnknown(d);
        if (w == null) {
            throw new IllegalStateException("営業日が分からない日付です: " + d);
        }
        return w;
    }
}
