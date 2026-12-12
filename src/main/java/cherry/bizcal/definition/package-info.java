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

/**
 * カレンダー定義のモデル。{@link cherry.bizcal.spi.CalendarSource} はこのモデルで定義を返す。
 *
 * <p>このパッケージのレコードは値を運ぶだけで、意味の検証（値の範囲、参照、単調性など）は
 * 読み込み時にまとめて行う。そのため、YAML 以外の供給元でも同じ検証が適用される。</p>
 */
@NullMarked
package cherry.bizcal.definition;

import org.jspecify.annotations.NullMarked;
