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
 * 試験で使う YAML の文書。正しい定義の一部を書き換えて誤りを作るのに使う。
 *
 * <p>{@link #replace} は、置き換える文字列がちょうど1回現れることを確かめる。置き換える文字列が見つからない
 * （定義を変えたのに試験を直し忘れた）ときに、書き換えが空振りしたまま試験が進むのを防ぐ。</p>
 *
 * @param text 文書
 */
record YamlText(String text) {

    YamlText {
        Objects.requireNonNull(text, "text");
    }

    static YamlText of(String text) {
        return new YamlText(text);
    }

    /**
     * target を replacement に置き換える。
     *
     * @throws AssertionError target がちょうど1回現れない場合
     */
    YamlText replace(String target, String replacement) {
        int first = text.indexOf(target);
        if (first < 0) {
            throw new AssertionError("置き換える文字列がありません: " + target);
        }
        if (text.indexOf(target, first + 1) >= 0) {
            throw new AssertionError("置き換える文字列が複数あります: " + target);
        }
        return new YamlText(text.substring(0, first) + replacement + text.substring(first + target.length()));
    }

    /** 末尾に追加する。 */
    YamlText append(String more) {
        return new YamlText(text + more);
    }

    @Override
    public String toString() {
        return text;
    }
}
