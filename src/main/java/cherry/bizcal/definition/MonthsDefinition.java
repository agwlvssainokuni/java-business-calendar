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

import java.util.List;

/**
 * 業務年月の定義。
 *
 * @param rules      規則（1つ以上。先頭以外は適用開始の昇順）
 * @param exceptions 締め日の例外
 */
public record MonthsDefinition(List<MonthRule> rules, List<ClosingException> exceptions) {

    public MonthsDefinition {
        rules = List.copyOf(rules);
        exceptions = List.copyOf(exceptions);
    }
}
