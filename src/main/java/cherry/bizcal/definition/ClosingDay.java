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

/**
 * 締め日の規則における「日」。1〜31 または月末。
 *
 * @param value 日（1〜31）。月末なら {@link #END_OF_MONTH}
 */
public record ClosingDay(int value) {

    /** 月末を表す値。 */
    public static final int END_OF_MONTH = 0;

    /** 月末。 */
    public static final ClosingDay END = new ClosingDay(END_OF_MONTH);

    /** 日を指定して作る。 */
    public static ClosingDay of(int day) {
        return new ClosingDay(day);
    }

    /** 月末なら {@code true}。 */
    public boolean isEndOfMonth() {
        return value == END_OF_MONTH;
    }

    @Override
    public String toString() {
        return isEndOfMonth() ? "end" : Integer.toString(value);
    }
}
