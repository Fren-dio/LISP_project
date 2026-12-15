package lispm.runtime;

/**
 * Целое число Lisp. Диапазон — long (64-битный).
 * По объёму соответствия R5RS — только целые числа.
 */
public final class LispInteger implements LispValue {
    private final long value;

    public LispInteger(long value) {
        this.value = value;
    }

    public long value() {
        return value;
    }

    @Override
    public String toString() {
        return Long.toString(value);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LispInteger other && other.value == value;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(value);
    }
}