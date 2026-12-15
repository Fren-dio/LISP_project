package lispm.runtime.error;

/**
 * Java-исключение, достигшее Lisp. Хранит исходный Throwable и сообщение.
 */
public class JavaException extends LispException {
    private final Throwable cause;

    public JavaException(Throwable cause) {
        super("Java exception: " + cause.getClass().getName()
                + (cause.getMessage() != null ? ": " + cause.getMessage() : ""));
        this.cause = cause;
    }

    public Throwable cause() {
        return cause;
    }
}