package lispm.runtime.error;

/**
 * Исключение, порождённое (raise obj). Хранит произвольный объект-значение.
 * Сообщение — строковое представление объекта.
 */
public class LispRaise extends LispException {
    private final Object value;

    public LispRaise(Object value) {
        super("raise: " + value);
        this.value = value;
    }

    public Object value() {
        return value;
    }
}