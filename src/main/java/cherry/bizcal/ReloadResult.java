package cherry.bizcal;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 読み直しの結果。
 *
 * @param status 結果の種類
 * @param errors 定義エラー（{@link Status#FAILED} の場合）
 * @param cause  失敗の原因（{@link Status#FAILED} の場合）
 */
public record ReloadResult(Status status, List<DefinitionError> errors, @Nullable Throwable cause) {

    /** 結果の種類。 */
    public enum Status {
        /** 新しいスナップショットに差し替えた。 */
        APPLIED,
        /** 変更がないため差し替えなかった。 */
        UNCHANGED,
        /** 失敗したため、直前のスナップショットを使い続ける。 */
        FAILED
    }

    public ReloadResult {
        Objects.requireNonNull(status, "status");
        errors = List.copyOf(errors);
    }

    static ReloadResult applied() {
        return new ReloadResult(Status.APPLIED, List.of(), null);
    }

    static ReloadResult unchanged() {
        return new ReloadResult(Status.UNCHANGED, List.of(), null);
    }

    static ReloadResult failed(Throwable cause) {
        List<DefinitionError> errors = cause instanceof CalendarDefinitionException e ? e.getErrors() : List.of();
        return new ReloadResult(Status.FAILED, errors, cause);
    }
}
