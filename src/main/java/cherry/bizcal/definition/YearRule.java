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

import java.time.Year;
import org.jspecify.annotations.Nullable;

/**
 * 業務年の規則。
 *
 * @param from       適用開始の業務年。先頭の規則は null（それより前のすべての年に適用）
 * @param startMonth 開始月（1〜12）
 */
public record YearRule(@Nullable Year from, int startMonth) {
}
