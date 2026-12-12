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
package cherry.bizcal.internal;

import cherry.bizcal.CalendarDefinitionException;
import cherry.bizcal.DefinitionError;
import java.util.ArrayList;
import java.util.List;

/** 検証で見つかったエラーを、読み込み全体で集める。 */
final class DefinitionErrors {

    private final List<DefinitionError> errors = new ArrayList<>();

    void add(String origin, String item, String message) {
        errors.add(new DefinitionError(origin, item, message));
    }

    /** これまでに見つかったエラーの数。ある時点からエラーが増えたかを調べるのに使う。 */
    int count() {
        return errors.size();
    }

    /** エラーがあれば、すべてをまとめて送出する。 */
    void throwIfAny() {
        if (!errors.isEmpty()) {
            throw new CalendarDefinitionException(errors);
        }
    }
}
