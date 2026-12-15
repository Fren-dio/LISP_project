package lispm.analyzer;

import lispm.analyzer.ir.Begin;
import lispm.analyzer.ir.Call;
import lispm.analyzer.ir.Const;
import lispm.analyzer.ir.Define;
import lispm.analyzer.ir.If;
import lispm.analyzer.ir.IrNode;
import lispm.analyzer.ir.Lambda;
import lispm.analyzer.ir.Let;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Analyzer: S-выражение → IR.
 *
 * Поддерживает: константы, quote, if, begin, lambda (с rest-аргументом),
 * let (в т.ч. именованный), and, or, define, вызовы, ссылки на переменные
 * (LOCAL / CAPTURED / CAPTURED_BOXED / GLOBAL).
 *
 * Пока не поддерживает: set!, TCO, макросы — следующими шагами.
 */
public final class Analyzer {

    /** Стек лексических scope'ов. Каждый scope — множество имён. */
    private final List<Set<String>> scopes = new ArrayList<>();

    /** Имена переменных, которые мутируются (set!) — для boxing. Пока пусто. */
    private final Set<String> mutated = new HashSet<>();

    public IrNode analyze(LispValue form) {
        if (form instanceof LispInteger || form instanceof LispString
                || form instanceof LispBoolean || form == LispNil.INSTANCE) {
            return new Const(form);
        }
        if (form instanceof LispSymbol sym) {
            return resolveVar(sym.name());
        }
        if (form instanceof Cons cons) {
            return analyzeCons(cons);
        }
        throw new LispSyntaxError("Не удалось разобрать форму: " + form, 0, 0);
    }

    private IrNode resolveVar(String name) {
        for (int i = scopes.size() - 1; i >= 0; i--) {
            if (scopes.get(i).contains(name)) {
                boolean isLocal = (i == scopes.size() - 1);
                boolean boxed = mutated.contains(name);
                if (isLocal) {
                    return new VarRef(boxed ? VarRef.Scope.CAPTURED_BOXED : VarRef.Scope.LOCAL, name);
                }
                return new VarRef(boxed ? VarRef.Scope.CAPTURED_BOXED : VarRef.Scope.CAPTURED, name);
            }
        }
        return new VarRef(VarRef.Scope.GLOBAL, name);
    }

    private IrNode analyzeCons(Cons cons) {
        LispValue head = cons.car();
        if (head instanceof LispSymbol sym) {
            String name = sym.name();
            switch (name) {
                case "quote" -> { return new Quote(cadr(cons)); }
                case "if" -> { return analyzeIf(cons); }
                case "begin" -> { return analyzeBegin(cons); }
                case "lambda" -> { return analyzeLambda(cons); }
                case "let" -> { return analyzeLet(cons); }
                case "and" -> { return analyzeAnd(cons); }
                case "or" -> { return analyzeOr(cons); }
                case "define" -> { return analyzeDefine(cons); }
                default -> { /* вызов */ }
            }
        }
        return analyzeCall(cons);
    }

    private IrNode analyzeIf(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue cond = car(rest);
        LispValue then = car(cdr(rest));
        LispValue els = cdr(cdr(rest));
        IrNode elseNode = els == LispNil.INSTANCE ? null : analyze(car(els));
        return new If(analyze(cond), analyze(then), elseNode);
    }

    private IrNode analyzeBegin(Cons cons) {
        List<IrNode> forms = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            forms.add(analyze(c.car()));
            cur = c.cdr();
        }
        return new Begin(forms);
    }

    private IrNode analyzeLambda(Cons cons) {
        LispValue paramsVal = car(cons.cdr());
        LispValue bodyVal = cdr(cons.cdr());

        List<String> params = new ArrayList<>();
        String restParam = null;
        LispValue p = paramsVal;
        while (p instanceof Cons c) {
            LispValue item = c.car();
            if (item instanceof LispSymbol s) {
                params.add(s.name());
            } else {
                throw new LispSyntaxError("Параметр lambda должен быть символом: " + item, 0, 0);
            }
            p = c.cdr();
        }
        if (p instanceof LispSymbol rest) {
            restParam = rest.name();
        } else if (p != LispNil.INSTANCE) {
            throw new LispSyntaxError("Некорректный список параметров lambda", 0, 0);
        }

        Set<String> newScope = new HashSet<>(params);
        if (restParam != null) newScope.add(restParam);
        scopes.add(newScope);

        IrNode body = analyzeBody(bodyVal);

        scopes.remove(scopes.size() - 1);

        List<String> captured = collectCaptured(body, newScope);
        return new Lambda(params, restParam, captured, List.of(), body);
    }

    private IrNode analyzeLet(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue first = car(rest);

        // Именованный let: (let name ((x 1)) body)
        if (first instanceof LispSymbol letName) {
            LispValue bindingsVal = car(cdr(rest));
            LispValue bodyVal = cdr(cdr(rest));
            return analyzeNamedLet(letName.name(), bindingsVal, bodyVal);
        }

        // Обычный let: (let ((x 1) (y 2)) body)
        List<Let.Binding> bindings = parseBindings(first);
        Set<String> newScope = new HashSet<>();
        for (Let.Binding b : bindings) newScope.add(b.name());
        scopes.add(newScope);
        IrNode body = analyzeBody(cdr(rest));
        scopes.remove(scopes.size() - 1);
        return new Let(bindings, body);
    }

    private IrNode analyzeNamedLet(String name, LispValue bindingsVal, LispValue bodyVal) {
        List<Let.Binding> bindings = parseBindings(bindingsVal);
        Set<String> newScope = new HashSet<>();
        newScope.add(name);
        for (Let.Binding b : bindings) newScope.add(b.name());
        scopes.add(newScope);
        IrNode body = analyzeBody(bodyVal);
        scopes.remove(scopes.size() - 1);
        return new Let(bindings, body);
    }

    private IrNode analyzeAnd(Cons cons) {
        List<IrNode> forms = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            forms.add(analyze(c.car()));
            cur = c.cdr();
        }
        if (forms.isEmpty()) return new Const(LispBoolean.TRUE);
        IrNode result = forms.get(forms.size() - 1);
        for (int i = forms.size() - 2; i >= 0; i--) {
            result = new If(forms.get(i), result, null);
        }
        return result;
    }

    private IrNode analyzeOr(Cons cons) {
        List<IrNode> forms = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            forms.add(analyze(c.car()));
            cur = c.cdr();
        }
        if (forms.isEmpty()) return new Const(LispBoolean.FALSE);
        IrNode result = forms.get(forms.size() - 1);
        for (int i = forms.size() - 2; i >= 0; i--) {
            result = new If(forms.get(i), forms.get(i), result);
        }
        return result;
    }

    private IrNode analyzeDefine(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue target = car(rest);

        // (define x value)
        if (target instanceof LispSymbol sym) {
            LispValue valueForm = car(cdr(cdr(cons))); // третий элемент: (define x value)
            return new Define(sym.name(), analyze(valueForm));
        }

        // (define (f x y) body ...)
        if (target instanceof Cons) {
            LispValue fnHead = car(target);
            if (!(fnHead instanceof LispSymbol fnName)) {
                throw new LispSyntaxError("Имя функции в define должно быть символом", 0, 0);
            }
            LispValue paramsVal = cdr(target);
            LispValue bodyVal = cdr(rest);

            List<String> params = new ArrayList<>();
            String restParam = null;
            LispValue p = paramsVal;
            while (p instanceof Cons c) {
                if (c.car() instanceof LispSymbol s) {
                    params.add(s.name());
                } else {
                    throw new LispSyntaxError("Параметр define-функции должен быть символом: " + c.car(), 0, 0);
                }
                p = c.cdr();
            }
            if (p instanceof LispSymbol restSym) {
                restParam = restSym.name();
            }

            Set<String> newScope = new HashSet<>(params);
            if (restParam != null) newScope.add(restParam);
            scopes.add(newScope);
            IrNode body = analyzeBody(bodyVal);
            scopes.remove(scopes.size() - 1);

            List<String> captured = collectCaptured(body, newScope);
            return new Define(fnName.name(), new Lambda(params, restParam, captured, List.of(), body));
        }

        throw new LispSyntaxError("Некорректная форма define: " + cons, 0, 0);
    }

    private IrNode analyzeCall(Cons cons) {
        IrNode fn = analyze(cons.car());
        List<IrNode> args = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            args.add(analyze(c.car()));
            cur = c.cdr();
        }
        return new Call(fn, args);
    }

    private IrNode analyzeBody(LispValue bodyVal) {
        List<IrNode> forms = new ArrayList<>();
        LispValue cur = bodyVal;
        while (cur instanceof Cons c) {
            forms.add(analyze(c.car()));
            cur = c.cdr();
        }
        if (forms.isEmpty()) {
            throw new LispSyntaxError("Пустое тело", 0, 0);
        }
        return forms.size() == 1 ? forms.get(0) : new Begin(forms);
    }

    private List<Let.Binding> parseBindings(LispValue bindingsVal) {
        List<Let.Binding> bindings = new ArrayList<>();
        LispValue cur = bindingsVal;
        while (cur instanceof Cons c) {
            LispValue pair = c.car();
            if (!(pair instanceof Cons pc) || !(pc.car() instanceof LispSymbol sym)) {
                throw new LispSyntaxError("Некорректная привязка let: " + pair, 0, 0);
            }
            bindings.add(new Let.Binding(sym.name(), analyze(cadr(pc))));
            cur = c.cdr();
        }
        return bindings;
    }

    private List<String> collectCaptured(IrNode body, Set<String> ownScope) {
        Set<String> captured = new HashSet<>();
        collectVarRefs(body, captured);
        captured.removeAll(ownScope);
        return new ArrayList<>(captured);
    }

    private void collectVarRefs(IrNode node, Set<String> out) {
        if (node instanceof VarRef v) {
            out.add(v.name());
        } else if (node instanceof If i) {
            collectVarRefs(i.cond(), out);
            collectVarRefs(i.then(), out);
            if (i.elseNode() != null) collectVarRefs(i.elseNode(), out);
        } else if (node instanceof Begin b) {
            for (IrNode f : b.forms()) collectVarRefs(f, out);
        } else if (node instanceof Call c) {
            collectVarRefs(c.fn(), out);
            for (IrNode a : c.args()) collectVarRefs(a, out);
        } else if (node instanceof Let l) {
            for (Let.Binding b : l.bindings()) collectVarRefs(b.value(), out);
            collectVarRefs(l.body(), out);
        } else if (node instanceof Lambda l) {
            collectVarRefs(l.body(), out);
        } else if (node instanceof Define d) {
            collectVarRefs(d.value(), out);
        }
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
}