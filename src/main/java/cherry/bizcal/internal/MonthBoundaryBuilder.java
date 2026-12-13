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

import java.io.Serial;
import cherry.bizcal.definition.ClosingRule;
import cherry.bizcal.definition.DateRange;
import cherry.bizcal.definition.MonthRule;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 有効範囲を含む業務年月の締め日を求め、単調性と実在を検証して {@link MonthIndex} を作る。
 *
 * <p>締め日の補正が有効範囲の外の営業日に依存すると、締め日は1つに決まらず「取りうる範囲」になる
 * （{@link Bound}）。有効範囲内の日付がどの業務年月に属するかが確定しない場合はエラーにする。</p>
 */
final class MonthBoundaryBuilder {

    /** 締め日の補正で営業日を探す最大日数。 */
    private static final int ADJUST_SEARCH_LIMIT = 366;

    /** 有効範囲の前後で業務年月の境界を探す最大月数。 */
    private static final int MONTH_SEARCH_LIMIT = 120;

    /** 締め日を確定できない、または単調でない。メッセージは利用者向け。 */
    static final class BoundaryException extends Exception {
        @Serial
        private static final long serialVersionUID = 1L;

        BoundaryException(String message) {
            super(message, null, false, false);
        }
    }

    /** 締め日の取りうる値の範囲。補正が有効範囲外の営業日に依存すると幅を持つ。 */
    private record Bound(LocalDate lo, LocalDate hi) {

        static Bound exact(LocalDate date) {
            return new Bound(date, date);
        }

        boolean isExact() {
            return lo.equals(hi);
        }

        @Override
        public String toString() {
            String l = lo.equals(LocalDate.MIN) ? "" : lo.toString();
            String h = hi.equals(LocalDate.MAX) ? "" : hi.toString();
            return isExact() ? l : l + "〜" + h;
        }
    }

    private final List<MonthRule> rules;
    private final Map<YearMonth, LocalDate> closingExceptions;
    private final WorkdayRule workdays;
    private final LocalDate from;
    private final LocalDate to;

    /**
     * @param rules             検証済みの業務年月の規則
     * @param closingExceptions 締め日の例外
     * @param workdays          営業日の判定
     * @param coverage          有効範囲
     */
    MonthBoundaryBuilder(List<MonthRule> rules, Map<YearMonth, LocalDate> closingExceptions, WorkdayRule workdays,
            DateRange coverage) {
        this.rules = rules;
        this.closingExceptions = closingExceptions;
        this.workdays = workdays;
        this.from = coverage.from();
        this.to = coverage.to();
    }

    /**
     * 締め日を求めて索引を作る。
     *
     * @throws BoundaryException 締め日を確定できない、または単調でない場合
     */
    MonthIndex build() throws BoundaryException {
        // 締め日が有効範囲の初日より前になりうる業務年月まで遡る。締め日の候補が初日にかかる場合は、
        // 初日がどの業務年月に属するか確定しない。
        YearMonth m = YearMonth.from(from).minusMonths(1);
        Bound b = closing(m);
        int guard = 0;
        while (!b.lo().isBefore(from)) {
            if (++guard > MONTH_SEARCH_LIMIT) {
                throw new BoundaryException("有効範囲の初日 " + from + " より前に締め日がある業務年月が見つかりません");
            }
            m = m.minusMonths(1);
            b = closing(m);
        }
        if (!b.hi().isBefore(from)) {
            throw undetermined(m, b);
        }
        YearMonth base = m;
        List<Bound> bounds = new ArrayList<>();
        bounds.add(b);

        // 締め日が有効範囲の末日以降になる業務年月まで進める。
        long limit = ChronoUnit.MONTHS.between(base, YearMonth.from(to)) + MONTH_SEARCH_LIMIT;
        for (long i = 0; ; i++) {
            if (i > limit) {
                throw new BoundaryException("有効範囲の末日 " + to + " 以降に締め日がある業務年月が見つかりません");
            }
            YearMonth prevMonth = m;
            Bound prev = bounds.getLast();
            m = m.plusMonths(1);
            b = closing(m);

            if (b.hi().isBefore(from)) {
                // まだ有効範囲の前。範囲内の締め日の後に戻るのは単調性の違反
                if (bounds.size() > 1 || !b.hi().isAfter(prev.lo())) {
                    throw notIncreasing(prevMonth, prev, m, b);
                }
                bounds.clear();
                bounds.add(b);
                base = m;
                continue;
            }
            if (!b.hi().isAfter(prev.lo())) {
                throw notIncreasing(prevMonth, prev, m, b);
            }
            if (!b.lo().isBefore(to)) {
                bounds.add(b);
                return index(base, bounds);
            }
            if (!b.isExact()) {
                throw undetermined(m, b);
            }
            bounds.add(b);
        }
    }

    private static MonthIndex index(YearMonth base, List<Bound> bounds) {
        @Nullable LocalDate[] closings = new LocalDate[bounds.size()];
        for (int k = 0; k < closings.length; k++) {
            Bound b = bounds.get(k);
            closings[k] = b.isExact() ? b.lo() : null;
        }
        return new MonthIndex(base, closings);
    }

    private MonthRule monthRule(YearMonth m) {
        MonthRule rule = rules.getFirst();
        for (int i = 1; i < rules.size() && !Objects.requireNonNull(rules.get(i).from()).isAfter(m); i++) {
            rule = rules.get(i);
        }
        return rule;
    }

    /** 業務年月 m の締め日 C(m) の取りうる範囲。 */
    private Bound closing(YearMonth m) throws BoundaryException {
        LocalDate ex = closingExceptions.get(m);
        if (ex != null) {
            return Bound.exact(ex);
        }
        ClosingRule rule = monthRule(m).closing();
        LocalDate raw = rule.day().endOfMonth()
                ? m.atEndOfMonth()
                : m.atDay(Math.min(rule.day().day(), m.lengthOfMonth()));
        return switch (rule.adjust()) {
            case NONE -> Bound.exact(raw);
            case PRECEDING -> walk(m, raw, -1);
            case FOLLOWING -> walk(m, raw, 1);
        };
    }

    /**
     * raw から step の向きに最初の営業日を探す。営業日かどうか分からない日は、営業日である場合と
     * そうでない場合の両方を考え、取りうる値の範囲を返す。
     */
    private Bound walk(YearMonth m, LocalDate raw, int step) throws BoundaryException {
        LocalDate first = null;
        LocalDate last = null;
        LocalDate d = raw;
        for (int i = 0; i <= ADJUST_SEARCH_LIMIT; i++) {
            Boolean w = workdays.workdayOrUnknown(d);
            if (w == null) {
                if (first == null) {
                    first = d;
                }
                boolean leaving = step < 0 ? d.isBefore(workdays.knownFrom()) : d.isAfter(workdays.knownTo());
                if (leaving) {
                    last = step < 0 ? LocalDate.MIN : LocalDate.MAX;
                    break;
                }
            } else if (w) {
                if (first == null) {
                    first = d;
                }
                last = d;
                break;
            }
            d = d.plusDays(step);
        }
        if (first == null || last == null) {
            throw new BoundaryException("業務年月 " + m + " の締め日を補正する営業日が " + raw + " から "
                    + ADJUST_SEARCH_LIMIT + " 日以内に見つかりません");
        }
        return step < 0 ? new Bound(last, first) : new Bound(first, last);
    }

    private static BoundaryException undetermined(YearMonth m, Bound b) {
        return new BoundaryException("業務年月 " + m + " の締め日が、有効範囲外の営業日に依存するため確定できません（候補: "
                + b + "）。有効範囲を調整するか、months.exceptions で締め日を指定してください");
    }

    private static BoundaryException notIncreasing(YearMonth m1, Bound c1, YearMonth m2, Bound c2) {
        return new BoundaryException("締め日が厳密に増加していません: 業務年月 " + m1 + " の締め日 " + c1
                + "、業務年月 " + m2 + " の締め日 " + c2);
    }
}
