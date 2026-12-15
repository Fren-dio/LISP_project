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
 * Соглашение: emit(node) оставляет результат (Object) на стеке.
 *
 * inLambda=false: верхний уровень, ALOAD 0 = Environment (параметр eval).
 * inLambda=true:  внутри invoke замыкания, ALOAD 0 = this (замыкание),
 *                 env берётся через this.env.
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

    // верхний уровень
    Generator(MethodVisitor mv, String className, List<Compiler.ClassBytes> classes) {
        this(mv, className, new HashMap<>(), false, List.of(), List.of(),
                classes, 1, null, List.of());
    }

    // внутри замыкания
    Generator(MethodVisitor mv, String className, Map<String, Integer> locals,
              boolean inLambda, List<String> captured, List<String> capturedBoxed,
              List<Compiler.ClassBytes> classes, int firstFreeSlot,
              Label bodyStart, List<String> params) {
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
        } else {
            throw new UnsupportedOperationException(
                    "Generator: пока не поддерживается " + node.getClass().getSimpleName());
        }
    }

    // ---- загрузка env ----

    private void loadEnv() {
        if (inLambda) {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitFieldInsn(GETFIELD, className, "env", "Llispm/env/Environment;");
        } else {
            mv.visitVarInsn(ALOAD, 0);
        }
    }

    // ---- константы ----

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

    // ---- переменные ----

    private void emitVarRef(VarRef v) {
        switch (v.scope()) {
            case GLOBAL -> {
                loadEnv();
                mv.visitLdcInsn(v.name());
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                        "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
            }
            case LOCAL -> {
                Integer slot = locals.get(v.name());
                if (slot == null) {
                    throw new IllegalStateException("LOCAL переменная не найдена: " + v.name());
                }
                mv.visitVarInsn(ALOAD, slot);
            }
            case CAPTURED -> {
                if (!inLambda || !captured.contains(v.name())) {
                    throw new IllegalStateException("CAPTURED переменная не найдена: " + v.name());
                }
                mv.visitVarInsn(ALOAD, 0);
                mv.visitFieldInsn(GETFIELD, className, "cap$" + v.name(),
                        "Llispm/runtime/LispValue;");
            }
            case CAPTURED_BOXED -> {
                if (!inLambda || !capturedBoxed.contains(v.name())) {
                    throw new IllegalStateException("CAPTURED_BOXED переменная не найдена: " + v.name());
                }
                mv.visitVarInsn(ALOAD, 0);
                mv.visitFieldInsn(GETFIELD, className, "capbox$" + v.name(),
                        "Llispm/runtime/Cell;");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                        "value", "()Llispm/runtime/LispValue;", false);
            }
        }
    }

    // ---- if ----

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

    // ---- begin ----

    private void emitBegin(Begin node) {
        List<IrNode> forms = node.forms();
        for (int i = 0; i < forms.size(); i++) {
            emit(forms.get(i));
            if (i < forms.size() - 1) {
                mv.visitInsn(POP);
            }
        }
    }

    // ---- call ----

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

    // ---- define ----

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

    // ---- lambda ----

    private void emitLambda(Lambda l) {
        String lambdaInternal = LambdaCompiler.compile(l, classes);

        mv.visitTypeInsn(NEW, lambdaInternal);
        mv.visitInsn(DUP);

        loadEnv();

        for (String c : l.capturedVars()) {
            emitCapturedRef(c);
        }
        for (String c : l.capturedVarsBoxed()) {
            emitCapturedBoxedRef(c);
        }

        StringBuilder ctorDesc = new StringBuilder("(Llispm/env/Environment;");
        for (int i = 0; i < l.capturedVars().size(); i++)
            ctorDesc.append("Llispm/runtime/LispValue;");
        for (int i = 0; i < l.capturedVarsBoxed().size(); i++)
            ctorDesc.append("Llispm/runtime/Cell;");
        ctorDesc.append(")V");

        mv.visitMethodInsn(INVOKESPECIAL, lambdaInternal, "<init>",
                ctorDesc.toString(), false);
    }

    /** Загрузить значение захваченной (немутируемой) переменной из текущего контекста. */
    private void emitCapturedRef(String name) {
        Integer slot = locals.get(name);
        if (slot != null) {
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
            mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                    "value", "()Llispm/runtime/LispValue;", false);
            return;
        }
        loadEnv();
        mv.visitLdcInsn(name);
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
    }

    /** Загрузить Cell захваченной мутируемой переменной. */
    private void emitCapturedBoxedRef(String name) {
        if (inLambda && capturedBoxed.contains(name)) {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitFieldInsn(GETFIELD, className, "capbox$" + name,
                    "Llispm/runtime/Cell;");
            return;
        }
        // локальная мутируемая в Cell — на этом этапе не поддерживается
        throw new IllegalStateException(
                "CAPTURED_BOXED: не найдена ячейка для " + name);
    }

    // ---- let ----

    private void emitLet(Let node) {
        Map<String, Integer> savedLocals = new HashMap<>(locals);

        for (Let.Binding b : node.bindings()) {
            emit(b.value());
            int slot = nextSlot[0]++;
            mv.visitVarInsn(ASTORE, slot);
            locals.put(b.name(), slot);
        }

        emit(node.body());

        locals.clear();
        locals.putAll(savedLocals);
    }

    // ---- set! ----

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
            case CAPTURED -> throw new IllegalStateException(
                    "SetBang CAPTURED невозможен (мутируемая должна быть CAPTURED_BOXED): " + node.name());
            case CAPTURED_BOXED -> {
                if (!inLambda || !capturedBoxed.contains(node.name())) {
                    throw new IllegalStateException(
                            "SetBang CAPTURED_BOXED не найдена: " + node.name());
                }
                mv.visitVarInsn(ALOAD, 0);
                mv.visitFieldInsn(GETFIELD, className, "capbox$" + node.name(),
                        "Llispm/runtime/Cell;");
                emit(node.value());
                mv.visitTypeInsn(CHECKCAST, "Llispm/runtime/LispValue");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                        "setValue", "(Llispm/runtime/LispValue;)V", false);
                mv.visitVarInsn(ALOAD, 0);
                mv.visitFieldInsn(GETFIELD, className, "capbox$" + node.name(),
                        "Llispm/runtime/Cell;");
                mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/runtime/Cell",
                        "value", "()Llispm/runtime/LispValue;", false);
            }
        }
    }

    // ---- tail call ----

    private void emitTailCall(TailCall node) {
        if (!inLambda || bodyStart == null) {
            throw new IllegalStateException("TailCall вне функции");
        }
        List<IrNode> args = node.args();
        if (args.size() != params.size()) {
            throw new UnsupportedOperationException(
                    "TailCall с rest-аргументом пока не поддерживается");
        }
        // 1. Вычислить новые значения во временные слоты
        List<Integer> tempSlots = new ArrayList<>();
        for (IrNode arg : args) {
            emit(arg);
            int slot = nextSlot[0]++;
            mv.visitVarInsn(ASTORE, slot);
            tempSlots.add(slot);
        }
        // 2. Присвоить слотам параметров
        for (int i = 0; i < params.size(); i++) {
            String pname = params.get(i);
            Integer pslot = locals.get(pname);
            if (pslot == null) {
                throw new IllegalStateException("Параметр не найден: " + pname);
            }
            mv.visitVarInsn(ALOAD, tempSlots.get(i));
            mv.visitVarInsn(ASTORE, pslot);
        }
        // 3. GOTO на начало тела
        mv.visitJumpInsn(GOTO, bodyStart);
        mv.visitInsn(ACONST_NULL);
    }
}