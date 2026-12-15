package lispm.runtime;

/** Строка Lisp. */
public final class LispString implements LispValue {
    private final String value;

    public LispString(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    @Override
    public String toString() {
        return "\"" + value + "\"";
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LispString other && other.value.equals(value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }
}