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

import cherry.bizcal.AdjustMethod;
import java.util.Objects;

/**
 * 締め日の規則。
 *
 * @param day    日
 * @param adjust 営業日への補正方法
 */
public record ClosingRule(ClosingDay day, AdjustMethod adjust) {

    public ClosingRule {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(adjust, "adjust");
    }
}
