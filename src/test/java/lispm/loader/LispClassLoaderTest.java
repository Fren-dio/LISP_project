package lispm.loader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LispClassLoaderTest {

    /**
     * Сгенерировать класс:
     *   public class Hello {
     *       public static int answer() { return 42; }
     *   }
     */
    private static byte[] generateHello() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "Hello", null, "java/lang/Object", null);

        MethodVisitor mv = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "answer", "()I", null, null);
        mv.visitCode();
        mv.visitIntInsn(Opcodes.BIPUSH, 42);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(1, 0);
        mv.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    @Test
    void defineAndInvokeGeneratedClass() throws Exception {
        LispClassLoader loader = new LispClassLoader();
        Class<?> hello = loader.define("Hello", generateHello());
        Method m = hello.getMethod("answer");
        assertEquals(42, m.invoke(null));
    }

    @Test
    void dumpWritesClassFile(@TempDir Path tmp) throws Exception {
        LispClassLoader loader = new LispClassLoader(tmp);
        loader.define("Hello", generateHello());
        Path classFile = tmp.resolve("Hello.class");
        assertTrue(Files.exists(classFile), "ожидался дамп Hello.class");
        assertTrue(Files.size(classFile) > 0);
    }
}