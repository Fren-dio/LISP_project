package lispm.runtime.error;

/** Несовместимые типы операндов, например (+ 1 "а") или (car 5). */
public class LispTypeException extends LispException {
    public LispTypeException(String message) {
        super(message);
    }
}