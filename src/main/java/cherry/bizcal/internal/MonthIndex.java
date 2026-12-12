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

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;

/**
 * 業務年月の索引。有効範囲を含む業務年月の締め日を昇順に持つ。
 *
 * <p>先頭は締め日が有効範囲の初日より前の業務年月、末尾は締め日が有効範囲の末日以降の業務年月。
 * 有効範囲の外の締め日は、営業日が分からず確定できないことがある。日付からの逆引きは二分探索（O(log N)）。</p>
 */
final class MonthIndex {

    /** 配列の先頭に対応する業務年月。 */
    private final YearMonth base;
    /** 業務年月 base + k の締め日。確定できない場合は null。 */
    private final @Nullable LocalDate[] closings;
    /**
     * 二分探索用の締め日（エポック日）。先頭は有効範囲より前、末尾は有効範囲の末日以降であることだけが
     * 分かっていればよいので、番兵値を入れる。
     */
    private final long[] keys;

    /**
     * @param base     先頭の業務年月
     * @param closings 締め日（確定できない場合は null）。先頭と末尾以外は確定していること
     */
    MonthIndex(YearMonth base, @Nullable LocalDate[] closings) {
        this.base = base;
        this.closings = closings;
        int n = closings.length;
        this.keys = new long[n];
        for (int k = 0; k < n; k++) {
            LocalDate c = closings[k];
            if (k == 0) {
                keys[k] = Long.MIN_VALUE;
            } else if (k == n - 1 || c == null) {
                keys[k] = Long.MAX_VALUE;
            } else {
                keys[k] = c.toEpochDay();
            }
        }
    }

    /** 有効範囲内の日付を含む業務年月。 */
    YearMonth monthOf(LocalDate date) {
        long key = date.toEpochDay();
        // keys[k] >= key となる最小の k（先頭は必ず key 未満、末尾は必ず key 以上）
        int lo = 1;
        int hi = keys.length - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (keys[mid] >= key) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return base.plusMonths(lo);
    }

    /** 業務年月の締め日。索引の外か、確定できない場合は null。 */
    @Nullable LocalDate closing(YearMonth month) {
        long k = ChronoUnit.MONTHS.between(base, month);
        return k < 0 || k >= closings.length ? null : closings[(int) k];
    }

    int boundaryCount() {
        return closings.length;
    }
}
