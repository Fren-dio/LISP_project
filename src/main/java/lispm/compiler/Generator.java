package lispm.compiler;

import lispm.analyzer.ir.Begin;
import lispm.analyzer.ir.Call;
import lispm.analyzer.ir.Const;
import lispm.analyzer.ir.Define;
import lispm.analyzer.ir.If;
import lispm.analyzer.ir.IrNode;
import lispm.analyzer.ir.Lambda;
import lispm.analyzer.ir.Let;
import lispm.analyzer.ir.Quote;
import lispm.analyzer.ir.SetBang;
import lispm.analyzer.ir.TailCall;
import lispm.analyzer.ir.Parameterize;
import lispm.analyzer.ir.VarRef;
import lispm.runtime.Cons;
import lispm.runtime.LispBoolean;
import lispm.runtime.LispInteger;
import lispm.runtime.LispNil;
import lispm.runtime.LispString;
import lispm.runtime.LispSymbol;
import lispm.runtime.LispValue;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Генератор байт-кода для IR-узлов.
 * emit(node) оставляет результат (Object) на стеке.
 *
 * CAPTURED_BOXED: если имя есть в locals — слот содержит Cell (мутируемая
 * локальная); иначе — поле capbox$name замыкания.
 *
 * Внимание: все имена классов в visitTypeInsn/visitFieldInsn/visitMethodInsn
 * должны быть internal-именами (через '/'), а не дескрипторами (L...;).
 */
final class Generator implements Opcodes {

    private final MethodVisitor mv;
    private final String className;
    private final Map<String, Integer> locals;
    private final boolean inLambda;
    private final List<String> captured;
    private final List<String> capturedBoxed;
    private final List<Compiler.ClassBytes> classes;
    private final int[] nextSlot;
    private final Label bodyStart;
    private final List<String> params;
    private final boolean hasRest;

    Generator(MethodVisitor mv, String className, List<Compiler.ClassBytes> classes) {
        this(mv, className, new HashMap<>(), false, List.of(), List.of(), classes,
                1, null, List.of(), false);
    }

    Generator(MethodVisitor mv, String className, Map<String, Integer> locals,
              boolean inLambda, List<String> captured, List<String> capturedBoxed,
              List<Compiler.ClassBytes> classes, int firstFreeSlot, Label bodyStart,
              List<String> params) {
        this(mv, className, locals, inLambda, captured, capturedBoxed, classes,
                firstFreeSlot, bodyStart, params, false);
    }

    Generator(MethodVisitor mv, String className, Map<String, Integer> locals,
              boolean inLambda, List<String> captured, List<String> capturedBoxed,
              List<Compiler.ClassBytes> classes, int firstFreeSlot, Label bodyStart,
              List<String> params, boolean hasRest) {
        this.mv = mv;
        this.className = className;
        this.locals = locals;
        this.inLambda = inLambda;
        this.captured = captured;
        this.capturedBoxed = capturedBoxed;
        this.classes = classes;
        this.nextSlot = new int[]{firstFreeSlot};
        this.bodyStart = bodyStart;
        this.params = params;
        this.hasRest = hasRest;
    }

    void emit(IrNode node) {
        if (node instanceof Const c) {
            emitConst(c.value());
        } else if (node instanceof Quote q) {
            emitConst(q.datum());
        } else if (node instanceof VarRef v) {
            emitVarRef(v);
        } else if (node instanceof If i) {
            emitIf(i);
        } else if (node instanceof Begin b) {
            emitBegin(b);
        } else if (node instanceof Call c) {
            emitCall(c);
        } else if (node instanceof Define d) {
            emitDefine(d);
        } else if (node instanceof Lambda l) {
            emitLambda(l);
        } else if (node instanceof Let l) {
            emitLet(l);
        } else if (node instanceof SetBang s) {
            emitSetBang(s);
        } else if (node instanceof TailCall t) {
            emitTailCall(t);
        } else if (node instanceof Parameterize p) {
            emitParameterize(p);
        } else {
            throw new UnsupportedOperationException(
                    "Generator: пока не поддерживается " + node.getClass().getSimpleName());
        }
    }

    private void loadEnv() {
        if (inLambda) {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitFieldInsn(GETFIELD, className, "env", "Llispm/env/Environment;");
        } else {
            mv.visitVarInsn(ALOAD, 0);
        }
    }

    private void emitConst(LispValue v) {
        if (v instanceof LispInteger i) {
            mv.visitTypeInsn(NEW, "lispm/runtime/LispInteger");
            mv.visitInsn(DUP);
            mv.visitLdcInsn(i.value());
            mv.visitMethodInsn(INVOKESPECIAL, "lispm/runtime/LispInteger",
                    "<init>", "(J)V", false);
        } else if (v instanceof LispString s) {
            mv.visitTypeInsn(NEW, "lispm/runtime/LispString");
            mv.visitInsn(DUP);
            mv.visitLdcInsn(s.value());
            mv.visitMethodInsn(INVOKESPECIAL, "lispm/runtime/LispString",
                    "<init>", "(Ljava/lang/String;)V", false);
        } else if (v instanceof LispSymbol sym) {
            mv.visitTypeInsn(NEW, "lispm/runtime/LispSymbol");
            mv.visitInsn(DUP);
            mv.visitLdcInsn(sym.name());
            mv.visitMethodInsn(INVOKESPECIAL, "lispm/runtime/LispSymbol",
                    "<init>", "(Ljava/lang/String;)V", false);
        } else if (v == LispBoolean.TRUE) {
            mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispBoolean", "TRUE",
                    "Llispm/runtime/LispBoolean;");
        } else if (v == LispBoolean.FALSE) {
            mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispBoolean", "FALSE",
                    "Llispm/runtime/LispBoolean;");
        } else if (v == LispNil.INSTANCE) {
            mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispNil", "INSTANCE",
                    "Llispm/runtime/LispNil;");
        } else if (v instanceof Cons cons) {
            mv.visitTypeInsn(NEW, "lispm/runtime/Cons");
            mv.visitInsn(DUP);
            emitConst(cons.car());
            emitConst(cons.cdr());
            mv.visitMethodInsn(INVOKESPECIAL, "lispm/runtime/Cons",
                    "<init>", "(Llispm/runtime/LispValue;Llispm/runtime/LispValue;)V", false);
        } else {
            throw new UnsupportedOperationException("emitConst: " + v.getClass());
        }
    }

    private void emitVarRef(VarRef v) {
        // CAPTURED_BOXED — всегда из Environment (для loop в namedLet)
        if (v.scope() == VarRef.Scope.CAPTURED_BOXED) {
            loadEnv();
            mv.visitLdcInsn(v.name());
            mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                    "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            return;
        }
        // Остальные — проверяем locals
        Integer slot = locals.get(v.name());
        if (slot != null) {
            mv.visitVarInsn(ALOAD, slot);
            if (v.scope() == VarRef.Scope.BOXED) {
                // Cell → value()
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                        "value", "()Llispm/runtime/LispValue;", false);
            }
            return;
        }
        switch (v.scope()) {
            case GLOBAL -> {
                loadEnv();
                mv.visitLdcInsn(v.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
            case LOCAL -> {
                Integer localSlot = locals.get(v.name());
                if (localSlot == null) {
                    throw new IllegalStateException("LOCAL не найдена: " + v.name());
                }
                mv.visitVarInsn(ALOAD, localSlot);
            }
            case BOXED -> {
                Integer localSlot = locals.get(v.name());
                if (localSlot == null) {
                    throw new IllegalStateException("BOXED не найдена: " + v.name());
                }
                // слот содержит Cell → value()
                mv.visitVarInsn(ALOAD, localSlot);
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                        "value", "()Llispm/runtime/LispValue;", false);
            }
            case CAPTURED -> {
                if (!inLambda || !captured.contains(v.name())) {
                    throw new IllegalStateException("CAPTURED не найдена: " + v.name());
                }
                mv.visitVarInsn(ALOAD, 0);
                mv.visitFieldInsn(GETFIELD, className, "cap$" + v.name(),
                        "Llispm/runtime/LispValue;");
            }
            case CAPTURED_BOXED -> {
                // Загружаем из Environment (для loop в namedLet)
                loadEnv();
                mv.visitLdcInsn(v.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
            case LETREC -> {
                // LETREC — переменная в Environment (для letrec)
                loadEnv();
                mv.visitLdcInsn(v.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
        }
    }

    private void emitIf(If node) {
        Label elseLabel = new Label();
        Label endLabel = new Label();

        emit(node.cond());
        mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispBoolean", "FALSE",
                "Llispm/runtime/LispBoolean;");
        mv.visitJumpInsn(IF_ACMPEQ, elseLabel);

        emit(node.then());
        mv.visitJumpInsn(GOTO, endLabel);

        mv.visitLabel(elseLabel);
        if (node.elseNode() != null) {
            emit(node.elseNode());
        } else {
            mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispNil", "INSTANCE",
                    "Llispm/runtime/LispNil;");
        }

        mv.visitLabel(endLabel);
    }

    private void emitBegin(Begin node) {
        List<IrNode> forms = node.forms();
        for (int i = 0; i < forms.size(); i++) {
            emit(forms.get(i));
            if (i < forms.size() - 1) {
                mv.visitInsn(POP);
            }
        }
    }

    private void emitCall(Call node) {
        emit(node.fn());

        mv.visitInsn(DUP);
        mv.visitTypeInsn(INSTANCEOF, "lispm/runtime/LispFunction");
        Label ok = new Label();
        mv.visitJumpInsn(IFNE, ok);

        mv.visitTypeInsn(NEW, "lispm/runtime/error/LispTypeException");
        mv.visitInsn(DUP);
        mv.visitLdcInsn("Вызов не-функции");
        mv.visitMethodInsn(INVOKESPECIAL, "lispm/runtime/error/LispTypeException",
                "<init>", "(Ljava/lang/String;)V", false);
        mv.visitInsn(ATHROW);

        mv.visitLabel(ok);
        mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispFunction");

        List<IrNode> args = node.args();
        mv.visitLdcInsn(args.size());
        mv.visitTypeInsn(ANEWARRAY, "java/lang/Object");
        for (int i = 0; i < args.size(); i++) {
            mv.visitInsn(DUP);
            mv.visitLdcInsn(i);
            emit(args.get(i));
            mv.visitInsn(AASTORE);
        }

        mv.visitMethodInsn(INVOKEINTERFACE, "lispm/runtime/LispFunction",
                "invoke", "([Ljava/lang/Object;)Ljava/lang/Object;", true);
    }

    private void emitDefine(Define node) {
        loadEnv();
        mv.visitLdcInsn(node.name());
        emit(node.value());
        mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "define", "(Ljava/lang/String;Llispm/runtime/LispValue;)V", false);

        loadEnv();
        mv.visitLdcInsn(node.name());
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
    }

    private void emitLambda(Lambda l) {
        String lambdaInternal = LambdaCompiler.compile(l, classes);

        mv.visitTypeInsn(NEW, lambdaInternal);
        mv.visitInsn(DUP);

        loadEnv();

        for (String c : l.capturedVars()) {
            emitCapturedRef(c, false);
        }
        for (String c : l.capturedVarsBoxed()) {
            emitCapturedRef(c, true);
        }

        StringBuilder ctorDesc = new StringBuilder("(Llispm/env/Environment;");
        for (int i = 0; i < l.capturedVars().size(); i++)
            ctorDesc.append("Llispm/runtime/LispValue;");
        for (int i = 0; i < l.capturedVarsBoxed().size(); i++)
            ctorDesc.append("Llispm/runtime/Cell;");
        ctorDesc.append(")V");

        mv.visitMethodInsn(INVOKESPECIAL, lambdaInternal, "<init>", ctorDesc.toString(), false);
    }

    private void emitCapturedRef(String name, boolean boxed) {
        Integer slot = locals.get(name);
        if (slot != null) {
            // Local slot — всегда Cell для конструктора лямбды
            mv.visitVarInsn(ALOAD, slot);
            return;
        }
        if (inLambda && captured.contains(name)) {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitFieldInsn(GETFIELD, className, "cap$" + name,
                    "Llispm/runtime/LispValue;");
            return;
        }
        if (inLambda && capturedBoxed.contains(name)) {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitFieldInsn(GETFIELD, className, "capbox$" + name,
                    "Llispm/runtime/Cell;");
            return;
        }
        // BOXED переменная (локальная мутируемая) — загружаем Cell из слота
        Integer boxedSlot = locals.get(name);
        if (boxedSlot != null) {
            mv.visitVarInsn(ALOAD, boxedSlot);
            return;
        }
        loadEnv();
        mv.visitLdcInsn(name);
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
    }

    private void emitLet(Let node) {
        Map<String, Integer> savedLocals = new HashMap<>(locals);

        for (Let.Binding b : node.bindings()) {
            if (b.boxed()) {
                mv.visitTypeInsn(NEW, "lispm/runtime/Cell");
                mv.visitInsn(DUP);
                emit(b.value());
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
                mv.visitMethodInsn(INVOKESPECIAL, "lispm/runtime/Cell",
                        "<init>", "(Llispm/runtime/LispValue;)V", false);
                int slot = nextSlot[0]++;
                mv.visitVarInsn(ASTORE, slot);
                locals.put(b.name(), slot);
            } else {
                emit(b.value());
                int slot = nextSlot[0]++;
                mv.visitVarInsn(ASTORE, slot);
                locals.put(b.name(), slot);
            }
        }

        emit(node.body());

        // Восстанавливаем предыдущие locals
        locals.clear();
        locals.putAll(savedLocals);
    }

    private void emitSetBang(SetBang node) {
        switch (node.scope()) {
            case GLOBAL -> {
                loadEnv();
                mv.visitLdcInsn(node.name());
                emit(node.value());
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "set", "(Ljava/lang/String;Llispm/runtime/LispValue;)V", false);
                loadEnv();
                mv.visitLdcInsn(node.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
            case CAPTURED -> {
                // CAPTURED в letrec — переменная в Environment
                loadEnv();
                mv.visitLdcInsn(node.name());
                emit(node.value());
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "set", "(Ljava/lang/String;Llispm/runtime/LispValue;)V", false);
                loadEnv();
                mv.visitLdcInsn(node.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
            case LETREC -> {
                // LETREC — переменная в Environment (для letrec)
                loadEnv();
                mv.visitLdcInsn(node.name());
                emit(node.value());
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "set", "(Ljava/lang/String;Llispm/runtime/LispValue;)V", false);
                loadEnv();
                mv.visitLdcInsn(node.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
            case LOCAL -> {
                Integer slot = locals.get(node.name());
                if (slot == null) {
                    throw new IllegalStateException("SetBang LOCAL не найдена: " + node.name());
                }
                emit(node.value());
                mv.visitInsn(DUP);
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
                mv.visitVarInsn(ASTORE, slot);
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
            }
            case BOXED -> {
                Integer slot = locals.get(node.name());
                if (slot == null) {
                    throw new IllegalStateException("SetBang BOXED не найдена: " + node.name());
                }
                // слот содержит Cell
                mv.visitVarInsn(ALOAD, slot);
                emit(node.value());
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                        "setValue", "(Llispm/runtime/LispValue;)V", false);
                // вернуть новое значение
                mv.visitVarInsn(ALOAD, slot);
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                        "value", "()Llispm/runtime/LispValue;", false);
            }
            case CAPTURED_BOXED -> {
                // CAPTURED_BOXED — добавляем в Environment (для loop в namedLet)
                loadEnv();
                mv.visitLdcInsn(node.name());
                emit(node.value());
                mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "define", "(Ljava/lang/String;Llispm/runtime/LispValue;)V", false);
                loadEnv();
                mv.visitLdcInsn(node.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
        }
    }

    private void emitParameterize(Parameterize node) {
        int saveSlot = nextSlot[0]++;
        int[] paramSlots = new int[node.bindings().size()];
        int[] valueSlots = new int[node.bindings().size()];
        
        // Предварительно выделяем слоты
        for (int i = 0; i < node.bindings().size(); i++) {
            paramSlots[i] = nextSlot[0]++;
            valueSlots[i] = nextSlot[0]++;
        }
        
        // Для каждого binding: evaluate parameter, evaluate value, save both
        for (int i = 0; i < node.bindings().size(); i++) {
            Parameterize.Binding binding = node.bindings().get(i);
            emit(binding.parameter());
            mv.visitInsn(DUP);
            mv.visitVarInsn(ASTORE, paramSlots[i]);
            
            emit(binding.value());
            mv.visitInsn(DUP);
            mv.visitVarInsn(ASTORE, valueSlots[i]);
        }
        
        // Bind each parameter
        for (int i = 0; i < node.bindings().size(); i++) {
            mv.visitVarInsn(ALOAD, paramSlots[i]);
            mv.visitVarInsn(ALOAD, valueSlots[i]);
            mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Parameter",
                    "bind", "(Llispm/runtime/LispValue;)V", false);
        }
        
        // Emit body
        emit(node.body());
        
        // Unbind in reverse order
        for (int i = node.bindings().size() - 1; i >= 0; i--) {
            mv.visitVarInsn(ALOAD, paramSlots[i]);
            mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Parameter",
                    "unbind", "()V", false);
        }
    }

    private void emitTailCall(TailCall node) {
        if (!inLambda || bodyStart == null) {
            throw new IllegalStateException("TailCall вне функции");
        }
        List<IrNode> args = node.args();
        int numParams = params.size();
        if (numParams == 0) {
            throw new IllegalStateException("TailCall с нулём параметров");
        }
        
        // Выделяем временные слоты для всех аргументов
        List<Integer> tempSlots = new ArrayList<>();
        for (IrNode arg : args) {
            emit(arg);
            int slot = nextSlot[0]++;
            mv.visitVarInsn(ASTORE, slot);
            tempSlots.add(slot);
        }
        
        if (hasRest) {
            // Rest-аргумент: последние N-1 args копируются в locals, extra → список
            int regularCount = numParams - 1;
            for (int i = 0; i < Math.min(regularCount, args.size()); i++) {
                String pname = params.get(i);
                Integer pslot = locals.get(pname);
                if (pslot == null) {
                    throw new IllegalStateException("Параметр не найден: " + pname);
                }
                mv.visitVarInsn(ALOAD, tempSlots.get(i));
                mv.visitVarInsn(ASTORE, pslot);
            }
            
            // Rest-аргумент: собираем список из extra args
            String restName = params.get(numParams - 1);
            Integer restSlot = locals.get(restName);
            if (restSlot == null) {
                throw new IllegalStateException("Rest-параметр не найден: " + restName);
            }
            
            int extraArgs = args.size() - regularCount;
            if (extraArgs <= 0) {
                // Нет extra args → пустой список
                mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispNil", "INSTANCE",
                        "Llispm/runtime/LispValue;");
            } else {
                // Собираем список из extra args
                // Создаём массив общего размера и заполняем все args
                mv.visitLdcInsn(args.size());
                mv.visitTypeInsn(ANEWARRAY, "java/lang/Object");
                mv.visitInsn(DUP);
                // Копируем все regular args в массив
                for (int i = 0; i < regularCount && i < args.size(); i++) {
                    mv.visitInsn(DUP);
                    mv.visitLdcInsn(i);
                    mv.visitVarInsn(ALOAD, tempSlots.get(i));
                    mv.visitInsn(AASTORE);
                }
                // Копируем extra args в массив
                for (int i = 0; i < extraArgs; i++) {
                    mv.visitInsn(DUP);
                    mv.visitLdcInsn(regularCount + i);
                    mv.visitVarInsn(ALOAD, tempSlots.get(regularCount + i));
                    mv.visitInsn(AASTORE);
                }
                // Вызываем listFromArgs с offset = regularCount
                mv.visitMethodInsn(INVOKESTATIC, "lispm/runtime/RuntimeSupport",
                        "listFromArgs", "([Ljava/lang/Object;I)Llispm/runtime/LispValue;", false);
            }
            mv.visitVarInsn(ASTORE, restSlot);
        } else {
            // Без rest: точное совпадение
            if (args.size() != numParams) {
                throw new UnsupportedOperationException(
                        "TailCall с неверным числом аргументов: ожидалось " + numParams
                        + ", получено " + args.size());
            }
            for (int i = 0; i < numParams; i++) {
                String pname = params.get(i);
                Integer pslot = locals.get(pname);
                if (pslot == null) {
                    throw new IllegalStateException("Параметр не найден: " + pname);
                }
                mv.visitVarInsn(ALOAD, tempSlots.get(i));
                mv.visitVarInsn(ASTORE, pslot);
            }
        }
        
        mv.visitJumpInsn(GOTO, bodyStart);
        mv.visitInsn(ACONST_NULL);
    }
}