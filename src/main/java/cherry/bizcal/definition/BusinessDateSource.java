package cherry.bizcal.definition;

/**
 * 業務日付の決め方。
 */
public enum BusinessDateSource {

    /** 現在時刻から日替わり時刻を引いた日時の日付を業務日付とする。 */
    CLOCK,

    /** {@link cherry.bizcal.spi.BusinessDateStore} が保持する日付を業務日付とする。 */
    MANAGED
}
