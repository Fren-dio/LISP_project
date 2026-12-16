package lispm.runtime;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Динамический параметр (parameter) для parameterize.
 * Хранит default-значение и thread-local стек значений.
 * 
 * Пример:
 *   (define current-user (make-parameter "guest"))
 *   (parameterize ((current-user "alice"))
 *     (current-user))  => "alice"
 *   (current-user)  => "guest"
 * 
 * Реализует LispFunction — при вызове возвращает текущее значение.
 */
public final class Parameter implements LispValue, LispFunction {
    private final LispValue defaultValue;
    private final ThreadLocal<Deque<LispValue>> stack = ThreadLocal.withInitial(ArrayDeque::new);

    public Parameter(LispValue defaultValue) {
        this.defaultValue = defaultValue;
    }

    /** Получить текущее значение параметра. */
    public LispValue value() {
        Deque<LispValue> s = stack.get();
        if (s.isEmpty()) {
            return defaultValue;
        }
        return s.peek();
    }

    /** Временное связывание значения (для parameterize). */
    public void bind(LispValue newValue) {
        Deque<LispValue> s = stack.get();
        s.push(newValue);
    }

    /** Убрать последнее связывание. */
    public void unbind() {
        Deque<LispValue> s = stack.get();
        if (!s.isEmpty()) {
            s.pop();
        }
    }

    /** LispFunction.invoke — возвращает текущее значение параметра. */
    @Override
    public Object invoke(Object[] args) {
        if (args.length != 0) {
            throw new lispm.runtime.error.LispArityError(
                    "parameter: expected 0 args, got " + args.length);
        }
        return value();
    }
}
