package cherry.bizcal;

/**
 * 日付を営業日に補正する方法。
 */
public enum AdjustMethod {

    /** 補正しない。 */
    NONE,

    /** 休業日なら翌営業日に補正する。営業日ならそのまま。 */
    FOLLOWING,

    /** 休業日なら前営業日に補正する。営業日ならそのまま。 */
    PRECEDING
}
