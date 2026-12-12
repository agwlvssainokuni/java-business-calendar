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

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 読み直しの結果。
 *
 * @param status 結果の種類
 * @param errors 定義エラー（{@link Status#FAILED} の場合）
 * @param cause  失敗の原因（{@link Status#FAILED} の場合）
 */
public record ReloadResult(Status status, List<DefinitionError> errors, @Nullable Throwable cause) {

    /** 結果の種類。 */
    public enum Status {
        /** 新しいスナップショットに差し替えた。 */
        APPLIED,
        /** 変更がないため差し替えなかった。 */
        UNCHANGED,
        /** 失敗したため、直前のスナップショットを使い続ける。 */
        FAILED
    }

    public ReloadResult {
        Objects.requireNonNull(status, "status");
        errors = List.copyOf(errors);
    }

    /** 差し替えた結果を作る。 */
    public static ReloadResult applied() {
        return new ReloadResult(Status.APPLIED, List.of(), null);
    }

    /** 変更がなかった結果を作る。 */
    public static ReloadResult unchanged() {
        return new ReloadResult(Status.UNCHANGED, List.of(), null);
    }

    /** 失敗した結果を作る。原因が {@link CalendarDefinitionException} なら、その定義エラーを含める。 */
    public static ReloadResult failed(Throwable cause) {
        List<DefinitionError> errors = cause instanceof CalendarDefinitionException e ? e.getErrors() : List.of();
        return new ReloadResult(Status.FAILED, errors, cause);
    }
}
