package lispm.compiler;

import lispm.analyzer.ir.Begin;
import lispm.analyzer.ir.Call;
import lispm.analyzer.ir.Const;
import lispm.analyzer.ir.Define;
import lispm.analyzer.ir.If;
import lispm.analyzer.ir.IrNode;
import lispm.analyzer.ir.Quote;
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

import java.util.List;

/**
 * Генератор байт-кода для IR-узлов.
 * Соглашение: emit(node) оставляет результат (Object) на стеке.
 */
final class Generator implements Opcodes {

    private final MethodVisitor mv;
    private final String className;

    Generator(MethodVisitor mv, String className) {
        this.mv = mv;
        this.className = className;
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
        } else {
            throw new UnsupportedOperationException(
                    "Generator: пока не поддерживается " + node.getClass().getSimpleName());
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
        if (v.scope() != VarRef.Scope.GLOBAL) {
            throw new UnsupportedOperationException(
                    "Generator: VarRef scope " + v.scope() + " пока не поддерживается");
        }
        mv.visitVarInsn(ALOAD, 0); // env (первый параметр eval)
        mv.visitLdcInsn(v.name());
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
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
        emit(node.fn());                       // Object (fn)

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
        mv.visitVarInsn(ALOAD, 0);                 // env
        mv.visitLdcInsn(node.name());              // name
        emit(node.value());                        // value (Object)
        mv.visitTypeInsn(CHECKCAST, "lispm/runtime/LispValue");
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "define", "(Ljava/lang/String;Llispm/runtime/LispValue;)V", false);
        // вернуть значение через lookup
        mv.visitVarInsn(ALOAD, 0);
        mv.visitLdcInsn(node.name());
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
    }
}