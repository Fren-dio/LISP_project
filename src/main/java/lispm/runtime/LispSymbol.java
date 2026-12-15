package lispm.runtime;

/**
 * Символ Lisp. Имя символа — строка.
 * Символы сравниваются по имени (eq? на символах — по имени;
 * при желании позже можно интернировать).
 */
public final class LispSymbol implements LispValue {
    private final String name;

    public LispSymbol(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LispSymbol other && other.name.equals(name);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }
}