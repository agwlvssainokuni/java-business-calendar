package cherry.bizcal.definition;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;

/**
 * 業務年月の締め日の例外。営業日による補正はしない。
 *
 * @param month   業務年月
 * @param closing 締め日
 */
public record ClosingException(YearMonth month, LocalDate closing) {

    public ClosingException {
        Objects.requireNonNull(month, "month");
        Objects.requireNonNull(closing, "closing");
    }
}
