package lispm.integration;

/**
 * Заготовка вспомогательного класса для интеграционных тестов.
 * Позволяет выполнить строку на Lisp и получить результат или исключение.
 *
 * Реализация появится после того, как будет готов конвейер
 * read → compile → load → invoke (задачи A1–A3, B1–B4, C1).
 */
public final class LispTestHelper {

    private LispTestHelper() {
    }

    /**
     * Выполнить Lisp-выражение и вернуть результат.
     *
     * @param source исходный код на Lisp
     * @return результат выполнения
     * @throws UnsupportedOperationException пока конвейер не реализован
     */
    public static Object eval(String source) {
        throw new UnsupportedOperationException("eval() появится после готовности конвейера");
    }

    /**
     * Выполнить Lisp-выражение, ожидая исключение.
     *
     * @param source исходный код на Lisp
     * @return выброшенное исключение
     * @throws UnsupportedOperationException пока конвейер не реализован
     */
    public static Throwable evalExpectingError(String source) {
        throw new UnsupportedOperationException("evalExpectingError() появится после готовности конвейера");
    }
}