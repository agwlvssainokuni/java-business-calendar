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
 * <p>月末は {@code endOfMonth} で表し、日の値に特別な意味を持たせない。そのため、供給元が誤って
 * 0 などを渡しても月末とはみなされず、検証でエラーになる。</p>
 *
 * @param day        日（1〜31）。月末なら使わない（0）
 * @param endOfMonth 月末なら {@code true}
 */
public record ClosingDay(int day, boolean endOfMonth) {

    /** 月末。 */
    public static final ClosingDay END = new ClosingDay(0, true);

    /** 日を指定して作る。 */
    public static ClosingDay of(int day) {
        return new ClosingDay(day, false);
    }

    /** 月末なら {@code true}。 */
    public boolean isEndOfMonth() {
        return endOfMonth;
    }

    @Override
    public String toString() {
        return endOfMonth ? "end" : Integer.toString(day);
    }
}
