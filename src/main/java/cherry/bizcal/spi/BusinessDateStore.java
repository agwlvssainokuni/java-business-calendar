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
import java.util.Optional;

/**
 * {@code managed} 方式の業務日付の保存先。
 *
 * <p>業務日付の更新は日替わり処理の責務であり、{@link cherry.bizcal.Bizcal} は参照だけを行う。
 * 実装は複数のスレッドから同時に呼び出せなければならない。</p>
 */
public interface BusinessDateStore {

    /**
     * カレンダーの業務日付を返す。
     *
     * @param calendarId カレンダーの識別子
     * @return 業務日付。保持していなければ空
     */
    Optional<LocalDate> getBusinessDate(String calendarId);

    /**
     * カレンダーの業務日付を更新する。
     *
     * @param calendarId カレンダーの識別子
     * @param date       業務日付
     */
    void setBusinessDate(String calendarId, LocalDate date);
}
