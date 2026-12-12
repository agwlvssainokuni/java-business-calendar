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

import java.time.LocalTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 業務日付の定義。
 *
 * @param source   決め方
 * @param dayStart 日替わり時刻。指定しない場合は null（{@code clock} では 00:00 とみなす）。
 *                 {@code managed} では指定できない
 */
public record BusinessDateDefinition(BusinessDateSource source, @Nullable LocalTime dayStart) {

    public BusinessDateDefinition {
        Objects.requireNonNull(source, "source");
    }
}
