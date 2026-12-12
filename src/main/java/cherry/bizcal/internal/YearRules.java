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

import cherry.bizcal.definition.YearRule;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/** 業務年の規則。業務年 Y の開始月 S(Y) を求める。 */
final class YearRules {

    /** 規則の適用開始年（先頭は Integer.MIN_VALUE）。 */
    private final int[] from;
    /** 規則の開始月。 */
    private final int[] startMonth;

    /** 検証済みの規則から作る（先頭以外は from があり昇順、startMonth は 1〜12）。 */
    YearRules(List<YearRule> rules) {
        this.from = new int[rules.size()];
        this.startMonth = new int[rules.size()];
        for (int i = 0; i < rules.size(); i++) {
            YearRule r = rules.get(i);
            from[i] = i == 0 ? Integer.MIN_VALUE : Objects.requireNonNull(r.from()).getValue();
            startMonth[i] = r.startMonth();
        }
    }

    /** 業務年 Y の開始月 S(Y)。適用開始が Y 以前の規則のうち最も新しいものを使う。 */
    YearMonth startOf(int year) {
        int k = 0;
        for (int i = 1; i < from.length && from[i] <= year; i++) {
            k = i;
        }
        return YearMonth.of(year, startMonth[k]);
    }
}
