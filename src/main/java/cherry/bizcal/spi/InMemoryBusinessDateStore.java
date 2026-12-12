package cherry.bizcal.spi;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * メモリ上に業務日付を保持する {@link BusinessDateStore}。試験や単一プロセスの用途に使う。
 */
public final class InMemoryBusinessDateStore implements BusinessDateStore {

    private final ConcurrentMap<String, LocalDate> dates = new ConcurrentHashMap<>();

    @Override
    public Optional<LocalDate> getBusinessDate(String calendarId) {
        return Optional.ofNullable(dates.get(calendarId));
    }

    @Override
    public void setBusinessDate(String calendarId, LocalDate date) {
        dates.put(Objects.requireNonNull(calendarId, "calendarId"), Objects.requireNonNull(date, "date"));
    }
}
