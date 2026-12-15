package lispm.runtime.error;

/** Неверное число аргументов при вызове функции. */
public class LispArityError extends LispException {
    public LispArityError(String message) {
        super(message);
    }
}