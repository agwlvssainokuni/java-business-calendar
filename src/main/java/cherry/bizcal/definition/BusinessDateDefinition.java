package cherry.bizcal.definition;

import java.time.LocalTime;
import java.util.Objects;

/**
 * 業務日付の定義。
 *
 * @param source   決め方
 * @param dayStart 日替わり時刻。指定しない場合は null（{@code clock} では 00:00 とみなす）。
 *                 {@code managed} では指定できない
 */
public record BusinessDateDefinition(BusinessDateSource source, LocalTime dayStart) {

    public BusinessDateDefinition {
        Objects.requireNonNull(source, "source");
    }
}
