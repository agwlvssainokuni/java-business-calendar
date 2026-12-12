package cherry.bizcal;

import java.io.Serial;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 定義の読み込み・検証に失敗したときに送出する。見つかったすべてのエラーを保持する。
 */
public class CalendarDefinitionException extends BizcalException {

    @Serial
    private static final long serialVersionUID = 1L;

    @SuppressWarnings("serial")
    private final List<DefinitionError> errors;

    public CalendarDefinitionException(List<DefinitionError> errors) {
        super(format(errors));
        this.errors = List.copyOf(errors);
    }

    public CalendarDefinitionException(List<DefinitionError> errors, Throwable cause) {
        super(format(errors), cause);
        this.errors = List.copyOf(errors);
    }

    /** 見つかったすべてのエラー。 */
    public List<DefinitionError> getErrors() {
        return errors;
    }

    private static String format(List<DefinitionError> errors) {
        return "カレンダー定義にエラーがあります (" + errors.size() + "件)"
                + errors.stream().map(e -> "\n  - " + e).collect(Collectors.joining());
    }
}
