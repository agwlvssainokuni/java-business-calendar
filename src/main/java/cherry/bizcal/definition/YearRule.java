package cherry.bizcal.definition;

import java.time.Year;

/**
 * 業務年の規則。
 *
 * @param from       適用開始の業務年。先頭の規則は null（それより前のすべての年に適用）
 * @param startMonth 開始月（1〜12）
 */
public record YearRule(Year from, int startMonth) {
}
