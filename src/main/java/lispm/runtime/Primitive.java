package lispm.runtime;

import lispm.runtime.error.JavaException;
import lispm.runtime.error.LispArityError;
import lispm.runtime.error.LispException;

import java.util.function.Function;

/**
 * Примитив — функция, реализованная на Java.
 * Хранит имя, ожидаемую арность (или -1 для переменной) и обработчик.
 *
 * Lisp-исключения (LispException) пробрасываются как есть;
 * прочие RuntimeException оборачиваются в JavaException (см. CONTRACT.md, B6).
 */
public final class Primitive implements LispFunction {
    private final String name;
    private final int arity;          // -1 = переменная арность
    private final Function<Object[], Object> handler;

    public Primitive(String name, int arity, Function<Object[], Object> handler) {
        this.name = name;
        this.arity = arity;
        this.handler = handler;
    }

    public String name() {
        return name;
    }

    @Override
    public Object invoke(Object[] args) {
        if (arity >= 0 && args.length != arity) {
            throw new LispArityError(name + ": ожидалось " + arity
                    + " аргумент(ов), получено " + args.length);
        }
        try {
            return handler.apply(args);
        } catch (LispException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new JavaException(e);
        }
    }

    @Override
    public String toString() {
        return "#<primitive:" + name + ">";
    }
}