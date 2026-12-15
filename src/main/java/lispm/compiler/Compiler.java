package lispm.compiler;

import lispm.analyzer.ir.IrNode;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Компилятор IR → Java байт-код (через ASM).
 *
 * Каждое верхнеуровневое выражение компилируется в отдельный класс
 * lispm.gen.ProgramN с методом:
 *   public static Object eval(lispm.env.Environment env)
 */
public final class Compiler {

    private static final AtomicInteger COUNTER = new AtomicInteger();

    private Compiler() {
    }

    /** Скомпилировать IR в байт-код класса. */
    public static byte[] compile(IrNode node) {
        String className = "lispm/gen/Program" + COUNTER.incrementAndGet();
        return compile(node, className);
    }

    /** Скомпилировать IR в байт-код класса с заданным именем (для тестов). */
    public static byte[] compile(IrNode node, String internalName) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null,
                "java/lang/Object", null);

        // public static Object eval(Environment env)
        MethodVisitor mv = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "eval",
                "(Llispm/env/Environment;)Ljava/lang/Object;",
                null, null);
        mv.visitCode();

        Generator gen = new Generator(mv, internalName);
        gen.emit(node);
        mv.visitInsn(Opcodes.ARETURN);

        mv.visitMaxs(0, 0);
        mv.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }
}