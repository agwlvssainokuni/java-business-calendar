package cherry.bizcal.definition;

import java.util.List;

/**
 * 業務年の定義。
 *
 * @param rules 規則（1つ以上。先頭以外は適用開始の昇順）
 */
public record YearsDefinition(List<YearRule> rules) {

    public YearsDefinition {
        rules = List.copyOf(rules);
    }
}
