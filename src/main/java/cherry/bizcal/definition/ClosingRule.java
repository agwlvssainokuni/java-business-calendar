package cherry.bizcal.definition;

import cherry.bizcal.AdjustMethod;
import java.util.Objects;

/**
 * 締め日の規則。
 *
 * @param day    日
 * @param adjust 営業日への補正方法
 */
public record ClosingRule(ClosingDay day, AdjustMethod adjust) {

    public ClosingRule {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(adjust, "adjust");
    }
}
