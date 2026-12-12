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

import java.io.Serial;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 定義の読み込み・検証に失敗したときに送出する。見つかったすべてのエラーを保持する。
 */
public class CalendarDefinitionException extends BizcalException {

    @Serial
    private static final long serialVersionUID = 1L;

    @SuppressWarnings("serial")
    private final List<DefinitionError> errors;

    public CalendarDefinitionException(List<DefinitionError> errors) {
        super(format(errors));
        this.errors = List.copyOf(errors);
    }

    public CalendarDefinitionException(List<DefinitionError> errors, Throwable cause) {
        super(format(errors), cause);
        this.errors = List.copyOf(errors);
    }

    /** 見つかったすべてのエラー。 */
    public List<DefinitionError> getErrors() {
        return errors;
    }

    private static String format(List<DefinitionError> errors) {
        return "カレンダー定義にエラーがあります (" + errors.size() + "件)"
                + errors.stream().map(e -> "\n  - " + e).collect(Collectors.joining());
    }
}
