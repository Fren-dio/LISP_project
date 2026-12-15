package lispm.compiler;

import lispm.analyzer.ir.Lambda;
import lispm.analyzer.ir.VarRef;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Генерация класса замыкания для IR-узла Lambda.
 *
 * Класс: lispm/gen/LambdaN implements LispFunction.
 * Поля: env (Environment) + capturedVars (LispValue) + capturedVarsBoxed (Cell).
 * Порядок полей — по контракту: сначала capturedVars, затем capturedVarsBoxed.
 * Конструктор: (Environment env, LispValue... capturedVars, Cell... capturedVarsBoxed).
 * Метод invoke(Object[] args): проверка арности, распаковка args в слоты,
 * тело.
 */
final class LambdaCompiler implements Opcodes {

    private LambdaCompiler() {
    }

    /** Скомпилировать лямбду; добавить класс в classes; вернуть internal-имя. */
    static String compile(Lambda lambda, List<Compiler.ClassBytes> classes) {
        String internal = Compiler.nextLambdaInternalName();

        List<String> captured = lambda.capturedVars();
        List<String> capturedBoxed = lambda.capturedVarsBoxed();

        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL, internal, null,
                "java/lang/Object", new String[]{"lispm/runtime/LispFunction"});

        // поля
        cw.visitField(ACC_PRIVATE | ACC_FINAL, "env",
                "Llispm/env/Environment;", null, null).visitEnd();
        for (String c : captured) {
            cw.visitField(ACC_PRIVATE | ACC_FINAL, "cap$" + c,
                    "Llispm/runtime/LispValue;", null, null).visitEnd();
        }
        for (String c : capturedBoxed) {
            cw.visitField(ACC_PRIVATE | ACC_FINAL, "capbox$" + c,
                    "Llispm/runtime/Cell;", null, null).visitEnd();
        }

        // конструктор
        StringBuilder ctorDesc = new StringBuilder("(Llispm/env/Environment;");
        for (int i = 0; i < captured.size(); i++) ctorDesc.append("Llispm/runtime/LispValue;");
        for (int i = 0; i < capturedBoxed.size(); i++) ctorDesc.append("Llispm/runtime/Cell;");
        ctorDesc.append(")V");

        MethodVisitor ctor = cw.visitMethod(ACC_PUBLIC, "<init>", ctorDesc.toString(), null, null);
        ctor.visitCode();
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);

        int slot = 1;
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitVarInsn(ALOAD, slot++);
        ctor.visitFieldInsn(PUTFIELD, internal, "env", "Llispm/env/Environment;");

        for (String c : captured) {
            ctor.visitVarInsn(ALOAD, 0);
            ctor.visitVarInsn(ALOAD, slot++);
            ctor.visitFieldInsn(PUTFIELD, internal, "cap$" + c, "Llispm/runtime/LispValue;");
        }
        for (String c : capturedBoxed) {
            ctor.visitVarInsn(ALOAD, 0);
            ctor.visitVarInsn(ALOAD, slot++);
            ctor.visitFieldInsn(PUTFIELD, internal, "capbox$" + c, "Llispm/runtime/Cell;");
        }
        ctor.visitInsn(RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        // invoke
        MethodVisitor invoke = cw.visitMethod(ACC_PUBLIC, "invoke",
                "([Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        invoke.visitCode();

        int params = lambda.params().size();
        boolean hasRest = lambda.restParam() != null;

        // проверка арности
        Label arityOk = new Label();
        invoke.visitVarInsn(ALOAD, 1);          // args
        invoke.visitInsn(ARRAYLENGTH);
        if (hasRest) {
            invoke.visitLdcInsn(params);
            invoke.visitJumpInsn(IF_ICMPGE, arityOk); // args.length >= params
        } else {
            invoke.visitLdcInsn(params);
            invoke.visitJumpInsn(IF_ICMPEQ, arityOk);
        }
        invoke.visitTypeInsn(NEW, "lispm/runtime/error/LispArityError");
        invoke.visitInsn(DUP);
        invoke.visitLdcInsn("Неверное число аргументов: ожидалось "
                + (hasRest ? ">= " : "") + params);
        invoke.visitMethodInsn(INVOKESPECIAL, "lispm/runtime/error/LispArityError",
                "<init>", "(Ljava/lang/String;)V", false);
        invoke.visitInsn(ATHROW);
        invoke.visitLabel(arityOk);

        // слоты: 0 = this, 1 = args, 2.. = параметры
        // локальные переменные: имя → слот
        Map<String, Integer> locals = new HashMap<>();
        // зарезервируем слот 2 под env? нет: env получаем через this.env
        int nextSlot = 2;
        for (int i = 0; i < params; i++) {
            String name = lambda.params().get(i);
            int s = nextSlot++;
            locals.put(name, s);
            invoke.visitVarInsn(ALOAD, 1);
            invoke.visitLdcInsn(i);
            invoke.visitInsn(AALOAD);
            invoke.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
            invoke.visitVarInsn(ASTORE, s);
        }

        // rest-аргумент: собрать оставшиеся args в список
        if (hasRest) {
            String restName = lambda.restParam();
            int restSlot = nextSlot++;
            locals.put(restName, restSlot);
            // построить список из args[params..] — вызовем статический хелпер
            // lispm/runtime/RuntimeSupport.listFromArgs(args, from)
            invoke.visitVarInsn(ALOAD, 1);
            invoke.visitLdcInsn(params);
            invoke.visitMethodInsn(INVOKESTATIC, "lispm/runtime/RuntimeSupport",
                    "listFromArgs", "([Ljava/lang/Object;I)Llispm/runtime/LispValue;", false);
            invoke.visitVarInsn(ASTORE, restSlot);
        }

        // тело: Generator в режиме замыкания
        Generator bodyGen = new Generator(invoke, internal, locals, true,
            captured, capturedBoxed, classes, nextSlot);
        bodyGen.emit(lambda.body());
        invoke.visitInsn(ARETURN);

        invoke.visitMaxs(0, 0);
        invoke.visitEnd();

        cw.visitEnd();
        classes.add(new Compiler.ClassBytes(internal, cw.toByteArray()));
        return internal;
    }
}