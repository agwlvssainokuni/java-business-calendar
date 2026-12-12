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

package cherry.bizcal.spi;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * メモリ上に業務日付を保持する {@link BusinessDateStore}。試験や単一プロセスの用途に使う。
 */
public final class InMemoryBusinessDateStore implements BusinessDateStore {

    private final ConcurrentMap<String, LocalDate> dates = new ConcurrentHashMap<>();

    @Override
    public Optional<LocalDate> getBusinessDate(String calendarId) {
        return Optional.ofNullable(dates.get(calendarId));
    }

    @Override
    public void setBusinessDate(String calendarId, LocalDate date) {
        dates.put(Objects.requireNonNull(calendarId, "calendarId"), Objects.requireNonNull(date, "date"));
    }
}
