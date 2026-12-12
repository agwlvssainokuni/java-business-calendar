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

package cherry.bizcal.spi;

import cherry.bizcal.CalendarDefinitionException;
import cherry.bizcal.definition.CalendarDefinitions;
import java.util.Optional;

/**
 * カレンダー定義の供給元（YAML ファイル、DB など）。
 *
 * <p>実装は書式の検証（必須項目、値の形式、未知の項目、識別子と出所の一致など）を行い、
 * エラーがあれば見つかったすべてを {@link CalendarDefinitionException} にまとめて送出する。
 * 意味の検証（参照、重複、単調性、実在など）は読み込む側が行う。</p>
 */
public interface CalendarSource {

    /**
     * すべてのカレンダー定義と休日セットを返す。
     *
     * @return 定義
     * @throws CalendarDefinitionException 書式のエラーがある場合
     * @throws java.io.UncheckedIOException 読み込みに失敗した場合
     */
    CalendarDefinitions load();

    /**
     * 定義の版を表す値を返す。値が前回と同じなら、変更確認で読み直しを省略する。
     *
     * <p>既定の実装は空を返す。その場合は毎回 {@link #load()} し、内容を比較して変更を判定する。</p>
     *
     * @return 版を表す値
     */
    default Optional<String> fingerprint() {
        return Optional.empty();
    }
}
