package lispm.compiler;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Проверка сгенерированного байт-кода через ASM CheckClassAdapter.
 * Используется в тестах A4.
 */
final class BytecodeVerifier {

    private BytecodeVerifier() {
    }

    /** Проверить класс; при ошибке — fail с подробностями. */
    static void verify(byte[] bytes, String name) {
        StringWriter sw = new StringWriter();
        try {
            ClassReader reader = new ClassReader(bytes);
            CheckClassAdapter.verify(reader, false, new PrintWriter(sw));
        } catch (Exception e) {
            fail("Верификация " + name + " упала: " + e.getMessage()
                    + "\n" + sw);
        }
        String report = sw.toString();
        if (!report.isBlank()) {
            // CheckClassAdapter пишет в writer только при ошибках
            fail("Верификация " + name + " нашла проблемы:\n" + report);
        }
    }
}