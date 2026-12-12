package cherry.bizcal;

import java.io.Serial;
import org.jspecify.annotations.Nullable;

/**
 * 業務カレンダー機能が送出する例外の基底クラス。
 */
public class BizcalException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public BizcalException(String message) {
        super(message);
    }

    public BizcalException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
