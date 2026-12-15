package lispm.runtime;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Источник ввода для примитива read.
 * По умолчанию — System.in; в тестах можно подменить.
 */
public final class InputSource {

    private static BufferedReader reader =
            new BufferedReader(new InputStreamReader(System.in));

    private InputSource() {
    }

    /** Прочитать одну строку (null — конец ввода). */
    public static String readLine() {
        try {
            return reader.readLine();
        } catch (Exception e) {
            throw new RuntimeException("Ошибка чтения: " + e.getMessage(), e);
        }
    }

    /** Подменить источник (для тестов). */
    public static void setReader(BufferedReader r) {
        reader = r;
    }

    /** Сбросить на System.in. */
    public static void reset() {
        reader = new BufferedReader(new InputStreamReader(System.in));
    }
}