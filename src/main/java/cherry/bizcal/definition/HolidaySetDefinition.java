package cherry.bizcal.definition;

import java.util.List;
import java.util.Objects;

/**
 * 休日セットの定義。
 *
 * @param origin   定義の出所（エラー報告に使う。例: {@code holiday-sets/jp-national.yml}）
 * @param id       識別子
 * @param coverage 有効範囲
 * @param dates    休日
 */
public record HolidaySetDefinition(String origin, String id, DateRange coverage, List<Holiday> dates) {

    public HolidaySetDefinition {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(coverage, "coverage");
        dates = List.copyOf(dates);
    }
}
