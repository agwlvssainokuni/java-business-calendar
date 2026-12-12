package cherry.bizcal.definition;

import java.time.YearMonth;
import java.util.Objects;

/**
 * 業務年月の規則。
 *
 * @param from    適用開始の業務年月。先頭の規則は null（それより前のすべての月に適用）
 * @param closing 締め日の規則
 */
public record MonthRule(YearMonth from, ClosingRule closing) {

    public MonthRule {
        Objects.requireNonNull(closing, "closing");
    }
}
