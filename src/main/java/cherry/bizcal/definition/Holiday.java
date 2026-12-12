package cherry.bizcal.definition;

import java.time.LocalDate;
import java.util.Objects;

/**
 * 休日セットに含まれる1日。
 *
 * @param date 日付
 * @param name 名称（任意。null 可）
 */
public record Holiday(LocalDate date, String name) {

    public Holiday {
        Objects.requireNonNull(date, "date");
    }
}
