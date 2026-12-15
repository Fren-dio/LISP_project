package lispm.compiler;

import lispm.analyzer.ir.IrNode;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Компилятор IR → Java байт-код (через ASM).
 *
 * Каждое верхнеуровневое выражение компилируется в главный класс
 * lispm/gen/ProgramN с методом:
 *   public static Object eval(lispm.env.Environment env)
 *
 * Вложенные лямбды компилируются в отдельные классы lispm/gen/LambdaM;
 * все они возвращаются в CompiledProgram, чтобы загрузчик определил их разом.
 */
public final class Compiler {

    private static final AtomicInteger PROGRAM_COUNTER = new AtomicInteger();
    private static final AtomicInteger LAMBDA_COUNTER = new AtomicInteger();

    private Compiler() {
    }

    /** Результат компиляции: главный класс + все вложенные классы. */
    public record CompiledProgram(String mainClassName, List<ClassBytes> classes) {
    }

    /** Байт-код одного класса: internal-имя (с '/') и байты. */
    public record ClassBytes(String internalName, byte[] bytes) {
        public String dotName() {
            return internalName.replace('/', '.');
        }
    }

    /** Скомпилировать IR в набор классов. */
    public static CompiledProgram compile(IrNode node) {
        String internal = "lispm/gen/Program" + PROGRAM_COUNTER.incrementAndGet();
        return compile(node, internal);
    }

    /** Скомпилировать IR с заданным internal-именем главного класса (для тестов). */
    public static CompiledProgram compile(IrNode node, String mainInternalName) {
        List<ClassBytes> classes = new ArrayList<>();

        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, mainInternalName, null,
                "java/lang/Object", null);

        MethodVisitor mv = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "eval",
                "(Llispm/env/Environment;)Ljava/lang/Object;",
                null, null);
        mv.visitCode();

        // верхний уровень: env — это ALOAD 0, замыканий нет
        Generator gen = new Generator(mv, mainInternalName, classes);
        gen.emit(node);
        mv.visitInsn(Opcodes.ARETURN);

        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();

        classes.add(new ClassBytes(mainInternalName, cw.toByteArray()));
        return new CompiledProgram(mainInternalName.replace('/', '.'), classes);
    }

    /** Следующее имя для класса замыкания. */
    static String nextLambdaInternalName() {
        return "lispm/gen/Lambda" + LAMBDA_COUNTER.incrementAndGet();
    }
}