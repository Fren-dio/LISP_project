package lispm.runtime.error;

/**
 * Ошибка, порождённая примитивом error или (raise obj) с сообщением.
 * Хранит произвольное значение-объект (Object), переданное в error/raise.
 */
public class LispError extends LispException {
    private final Object value;

    public LispError(String message, Object value) {
        super(message);
        this.value = value;
    }

    public Object value() {
        return value;
    }
}