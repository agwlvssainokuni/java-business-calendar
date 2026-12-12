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

import java.util.function.IntPredicate;

/**
 * 営業日の索引。有効範囲の日を 0 始まりの番号で表す。
 *
 * <ul>
 * <li>営業日の判定: 日ごとのビット列（O(1)）</li>
 * <li>営業日数: 営業日数の累積和 S。count(f, t) = S[t + 1] − S[f]（O(1)）</li>
 * <li>N営業日後・前: 累積和の二分探索（O(log N)）</li>
 * </ul>
 */
final class WorkdayIndex {

    private final int days;
    /** ビット i が立っていれば i 日目は営業日。 */
    private final long[] bits;
    /** cumulative[i] = [0, i) 日目の営業日数。長さは days + 1。 */
    private final int[] cumulative;

    private WorkdayIndex(int days, long[] bits, int[] cumulative) {
        this.days = days;
        this.bits = bits;
        this.cumulative = cumulative;
    }

    /**
     * @param days      日数
     * @param isWorkday i 日目が営業日なら true
     */
    static WorkdayIndex build(int days, IntPredicate isWorkday) {
        long[] bits = new long[(days + 63) >>> 6];
        int[] cumulative = new int[days + 1];
        for (int i = 0; i < days; i++) {
            boolean w = isWorkday.test(i);
            if (w) {
                bits[i >>> 6] |= 1L << i;
            }
            cumulative[i + 1] = cumulative[i] + (w ? 1 : 0);
        }
        return new WorkdayIndex(days, bits, cumulative);
    }

    boolean isWorkday(int i) {
        return (bits[i >>> 6] & (1L << i)) != 0;
    }

    /** [f, t] の営業日数。f &gt; t なら 0。 */
    int count(int f, int t) {
        return f > t ? 0 : cumulative[t + 1] - cumulative[f];
    }

    /** next(f, n) = min{ t ≥ f | count(f, t) = n }。範囲を超えるなら -1。 */
    int next(int f, int n) {
        long target = (long) cumulative[f] + n;
        if (target > cumulative[days]) {
            return -1;
        }
        // cumulative[k] >= target となる最小の k（f + 1 ≤ k ≤ days）
        int lo = f + 1;
        int hi = days;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (cumulative[mid] >= target) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return lo - 1;
    }

    /** previous(f, n) = max{ t ≤ f | count(t, f) = n }。範囲を超えるなら -1。 */
    int previous(int f, int n) {
        long target = (long) cumulative[f + 1] - n;
        if (target < 0) {
            return -1;
        }
        // cumulative[k] <= target となる最大の k（0 ≤ k ≤ f）
        int lo = 0;
        int hi = f;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (cumulative[mid] <= target) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    long bitsBytes() {
        return bits.length * 8L;
    }

    long cumulativeBytes() {
        return cumulative.length * 4L;
    }
}
