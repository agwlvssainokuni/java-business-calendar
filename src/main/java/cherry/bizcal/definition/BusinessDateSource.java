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
 * 業務日付の決め方。
 */
public enum BusinessDateSource {

    /** 現在時刻から日替わり時刻を引いた日時の日付を業務日付とする。 */
    CLOCK,

    /** {@link cherry.bizcal.spi.BusinessDateStore} が保持する日付を業務日付とする。 */
    MANAGED
}
