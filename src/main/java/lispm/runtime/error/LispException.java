package lispm.runtime.error;

/** Базовое исключение всех ошибок Lisp. */
public class LispException extends RuntimeException {
    public LispException(String message) {
        super(message);
    }

    public LispException(String message, Throwable cause) {
        super(message, cause);
    }
}