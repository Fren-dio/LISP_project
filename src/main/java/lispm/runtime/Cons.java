package lispm.runtime;

/**
 * Пара (cons-ячейка). Список в Lisp — это цепочка пар,
 * заканчивающаяся на LispNil.
 */
public final class Cons implements LispValue {
    private final LispValue car;
    private final LispValue cdr;

    public Cons(LispValue car, LispValue cdr) {
        this.car = car;
        this.cdr = cdr;
    }

    public LispValue car() {
        return car;
    }

    public LispValue cdr() {
        return cdr;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("(");
        LispValue cur = this;
        boolean first = true;
        while (cur instanceof Cons c) {
            if (!first) sb.append(' ');
            sb.append(c.car);
            first = false;
            cur = c.cdr;
        }
        if (cur != LispNil.INSTANCE) {
            sb.append(" . ").append(cur);
        }
        sb.append(')');
        return sb.toString();
    }
}