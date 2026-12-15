package lispm.runtime;

/**
 * Функция Lisp. Замыкание — объект, реализующий этот интерфейс.
 * Проверка арности — внутри invoke (см. CONTRACT.md).
 */
public interface LispFunction extends LispValue {
    Object invoke(Object[] args);
}