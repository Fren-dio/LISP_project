package lispm.runtime;

/** Булево значение Lisp: #t и #f. */
public final class LispBoolean implements LispValue {
    public static final LispBoolean TRUE = new LispBoolean(true);
    public static final LispBoolean FALSE = new LispBoolean(false);

    private final boolean value;

    private LispBoolean(boolean value) {
        this.value = value;
    }

    public boolean value() {
        return value;
    }

    public static LispBoolean of(boolean b) {
        return b ? TRUE : FALSE;
    }

    @Override
    public String toString() {
        return value ? "#t" : "#f";
    }
}