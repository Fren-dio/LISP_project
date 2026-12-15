package lispm.runtime;

/** Пустой список nil (он же '()). Синглтон. */
public final class LispNil implements LispValue {
    public static final LispNil INSTANCE = new LispNil();

    private LispNil() {
    }

    @Override
    public String toString() {
        return "()";
    }
}