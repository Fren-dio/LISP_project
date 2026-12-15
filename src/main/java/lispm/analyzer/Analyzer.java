package lispm.analyzer;

import lispm.analyzer.ir.Begin;
import lispm.analyzer.ir.Call;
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
import lispm.runtime.error.LispSyntaxError;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Analyzer: S-выражение → IR.
 *
 * На этом шаге поддерживаются: константы (числа, строки, булевы, nil),
 * quote, if, begin, ссылки на переменные (пока только GLOBAL),
 * вызовы функций. lambda/let/set!/define/TCO/макросы — следующими шагами.
 */
public final class Analyzer {

    /** Стек лексических scope'ов: множество имён локальных переменных. */
    private final Deque<Scope> scopes = new ArrayDeque<>();

    public IrNode analyze(LispValue form) {
        if (form instanceof LispInteger || form instanceof LispString
                || form instanceof LispBoolean || form == LispNil.INSTANCE) {
            return new Const(form);
        }
        if (form instanceof LispSymbol sym) {
            return new VarRef(VarRef.Scope.GLOBAL, sym.name());
        }
        if (form instanceof Cons cons) {
            return analyzeCons(cons);
        }
        throw new LispSyntaxError("Не удалось разобрать форму: " + form, 0, 0);
    }

    private IrNode analyzeCons(Cons cons) {
        LispValue head = cons.car();
        if (head instanceof LispSymbol sym) {
            String name = sym.name();
            switch (name) {
                case "quote" -> {
                    return new Quote(cadr(cons));
                }
                case "if" -> {
                    LispValue rest = cons.cdr();
                    LispValue cond = car(rest);
                    LispValue then = car(cdr(rest));
                    LispValue els = cdr(cdr(rest));
                    IrNode elseNode = els == LispNil.INSTANCE ? null : analyze(car(els));
                    return new If(analyze(cond), analyze(then), elseNode);
                }
                case "begin" -> {
                    List<IrNode> forms = new ArrayList<>();
                    LispValue cur = cons.cdr();
                    while (cur instanceof Cons c) {
                        forms.add(analyze(c.car()));
                        cur = c.cdr();
                    }
                    return new Begin(forms);
                }
                default -> {
                    // вызов функции
                    IrNode fn = analyze(head);
                    List<IrNode> args = new ArrayList<>();
                    LispValue cur = cons.cdr();
                    while (cur instanceof Cons c) {
                        args.add(analyze(c.car()));
                        cur = c.cdr();
                    }
                    return new Call(fn, args);
                }
            }
        }
        // голова — не символ: вызов выражения
        IrNode fn = analyze(head);
        List<IrNode> args = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            args.add(analyze(c.car()));
            cur = c.cdr();
        }
        return new Call(fn, args);
    }

    private static LispValue car(LispValue v) {
        if (v instanceof Cons c) return c.car();
        throw new LispSyntaxError("Ожидалась пара, получено: " + v, 0, 0);
    }

    private static LispValue cdr(LispValue v) {
        if (v instanceof Cons c) return c.cdr();
        throw new LispSyntaxError("Ожидалась пара, получено: " + v, 0, 0);
    }

    private static LispValue cadr(LispValue v) {
        return car(cdr(v));
    }

    /** Scope — множество локальных имён (пока не используется, задел на lambda/let). */
    private static final class Scope {
        final java.util.Set<String> names = new java.util.HashSet<>();
    }
}