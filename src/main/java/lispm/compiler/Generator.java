package lispm.compiler;

import lispm.analyzer.ir.Begin;
import lispm.analyzer.ir.Const;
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
        // env.lookup(name)
        mv.visitVarInsn(ALOAD, 0); // env (первый параметр eval)
        mv.visitLdcInsn(v.name());
        mv.visitMethodInsn(INVOKEVIRTUAL, "lispm/env/Environment",
                "lookup", "(Ljava/lang/String;)Llispm/runtime/LispValue;", false);
    }

    // ---- if ----

    private void emitIf(If node) {
        Label elseLabel = new Label();
        Label endLabel = new Label();

        // условие: истинно, если не #f
        emit(node.cond());
        // проверяем: v != LispBoolean.FALSE
        mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispBoolean", "FALSE",
                "Llispm/runtime/LispBoolean;");
        mv.visitJumpInsn(IF_ACMPEQ, elseLabel);

        emit(node.then());
        mv.visitJumpInsn(GOTO, endLabel);

        mv.visitLabel(elseLabel);
        if (node.elseNode() != null) {
            emit(node.elseNode());
        } else {
            // нет else — вернуть nil
            mv.visitFieldInsn(GETSTATIC, "lispm/runtime/LispNil", "INSTANCE",
                    "Llispm/runtime/LispNil;");
        }

        mv.visitLabel(endLabel);
    }

    // ---- begin ----

    private void emitBegin(Begin node) {
        var forms = node.forms();
        for (int i = 0; i < forms.size(); i++) {
            emit(forms.get(i));
            if (i < forms.size() - 1) {
                mv.visitInsn(POP); // результат промежуточных выражений не нужен
            }
        }
    }
}