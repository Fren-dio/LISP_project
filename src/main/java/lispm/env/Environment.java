package lispm.env;

import lispm.runtime.LispFunction;
import lispm.runtime.LispValue;
import lispm.runtime.Primitives;
import lispm.runtime.error.LispUndefinedVariable;

import java.util.HashMap;
import java.util.Map;

/**
 * Глобальное окружение: lookup / define / set (см. CONTRACT.md).
 *
 * Локальные и захваченные переменные сюда не попадают — они живут
 * в JVM local slots и полях замыканий соответственно.
 */
public final class Environment {

    private final Map<String, LispValue> bindings = new HashMap<>();

    public LispValue lookup(String name) {
        LispValue v = bindings.get(name);
        if (v == null) {
            throw new LispUndefinedVariable(name);
        }
        return v;
    }

    public void define(String name, LispValue value) {
        bindings.put(name, value);
    }

    public void set(String name, LispValue value) {
        if (!bindings.containsKey(name)) {
            throw new LispUndefinedVariable(name);
        }
        bindings.put(name, value);
    }

    public boolean isDefined(String name) {
        return bindings.containsKey(name);
    }

    /**
     * Создать глобальное окружение со всеми примитивами,
     * зарегистрированными под их именами.
     */
    public static Environment withPrimitives() {
        Environment env = new Environment();
        for (Map.Entry<String, LispFunction> e : Primitives.all().entrySet()) {
            env.define(e.getKey(), e.getValue());
        }
        return env;
    }
}