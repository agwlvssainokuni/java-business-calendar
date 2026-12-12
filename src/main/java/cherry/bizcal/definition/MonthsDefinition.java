package cherry.bizcal.definition;

import java.util.List;

/**
 * 業務年月の定義。
 *
 * @param rules      規則（1つ以上。先頭以外は適用開始の昇順）
 * @param exceptions 締め日の例外
 */
public record MonthsDefinition(List<MonthRule> rules, List<ClosingException> exceptions) {

    public MonthsDefinition {
        rules = List.copyOf(rules);
        exceptions = List.copyOf(exceptions);
    }
}
