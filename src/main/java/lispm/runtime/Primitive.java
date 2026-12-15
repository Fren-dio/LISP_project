package lispm.runtime;

import lispm.runtime.error.LispArityError;

import java.util.function.Function;

/**
 * Примитив — функция, реализованная на Java.
 * Хранит имя, ожидаемую арность (или -1 для переменной) и обработчик.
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
        return handler.apply(args);
    }

    @Override
    public String toString() {
        return "#<primitive:" + name + ">";
    }
}