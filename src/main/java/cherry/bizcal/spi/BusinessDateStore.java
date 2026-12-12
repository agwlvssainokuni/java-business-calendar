package cherry.bizcal.spi;

import java.time.LocalDate;
import java.util.Optional;

/**
 * {@code managed} 方式の業務日付の保存先。
 *
 * <p>業務日付の更新は日替わり処理の責務であり、{@link cherry.bizcal.Bizcal} は参照だけを行う。
 * 実装は複数のスレッドから同時に呼び出せなければならない。</p>
 */
public interface BusinessDateStore {

    /**
     * カレンダーの業務日付を返す。
     *
     * @param calendarId カレンダーの識別子
     * @return 業務日付。保持していなければ空
     */
    Optional<LocalDate> getBusinessDate(String calendarId);

    /**
     * カレンダーの業務日付を更新する。
     *
     * @param calendarId カレンダーの識別子
     * @param date       業務日付
     */
    void setBusinessDate(String calendarId, LocalDate date);
}
