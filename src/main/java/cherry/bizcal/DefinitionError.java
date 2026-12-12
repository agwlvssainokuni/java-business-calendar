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

import java.util.Objects;

/**
 * 定義の検証で見つかった1件のエラー。
 *
 * @param origin  定義の出所（ファイル名など）
 * @param item    項目のパス（例: {@code months.rules[1].closing.day}）。定義全体に関するエラーなら空文字列
 * @param message エラーの内容
 */
public record DefinitionError(String origin, String item, String message) implements java.io.Serializable {

    public DefinitionError {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(message, "message");
    }

    @Override
    public String toString() {
        return item.isEmpty() ? origin + ": " + message : origin + ": " + item + ": " + message;
    }
}
