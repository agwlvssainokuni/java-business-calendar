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

/**
 * 日付を営業日に補正する方法。
 */
public enum AdjustMethod {

    /** 補正しない。 */
    NONE,

    /** 休業日なら翌営業日に補正する。営業日ならそのまま。 */
    FOLLOWING,

    /** 休業日なら前営業日に補正する。営業日ならそのまま。 */
    PRECEDING
}
