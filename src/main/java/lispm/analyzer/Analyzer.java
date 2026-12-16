package lispm.analyzer;

import lispm.analyzer.ir.Begin;
import lispm.analyzer.ir.Call;
import lispm.analyzer.ir.Const;
import lispm.analyzer.ir.Define;
import lispm.analyzer.ir.If;
import lispm.analyzer.ir.IrNode;
import lispm.analyzer.ir.Lambda;
import lispm.analyzer.ir.Let;
import lispm.analyzer.ir.LetRec;
import lispm.analyzer.ir.Quote;
import lispm.analyzer.ir.SetBang;
import lispm.analyzer.ir.TailCall;
import lispm.analyzer.ir.Parameterize;
import lispm.analyzer.ir.VarRef;
import lispm.macros.MacroExpander;
import lispm.macros.SyntaxRules;
import lispm.runtime.Cons;
import lispm.runtime.LispBoolean;
import lispm.runtime.LispInteger;
import lispm.runtime.LispNil;
import lispm.runtime.LispString;
import lispm.runtime.LispSymbol;
import lispm.runtime.LispValue;
import lispm.runtime.error.LispSyntaxError;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Analyzer: S-выражение → IR.
 *
 * Поддерживает: константы, quote, if, begin, lambda (с rest-аргументом),
 * let (обычный и именованный), define, set!, and, or, вызовы, ссылки на
 * переменные (LOCAL / CAPTURED / CAPTURED_BOXED / GLOBAL), TCO для
 * хвостовых самовызовов define, define-syntax и раскрытие макросов.
 *
 * Именованный let выражается через set!-трансформацию:
 *   (let loop ((n v)) body)  ≡  (let ((loop #f)) (set! loop (lambda (n) body)) (loop v))
 * TCO для именованного let не реализуется (отклонение).
 *
 * or раскрывается через let с gensym-переменной (без двойного вычисления).
 *
 * Мутируемые переменные (set!) — всегда CAPTURED_BOXED (в Cell).
 */
public final class Analyzer {

    private final List<Scope> scopes = new ArrayList<>();
    private String currentFunctionName = null;
    private final Map<String, SyntaxRules> macroTable;

    /** Счётчик gensym-имён (для or). Сбрасывается в analyze. */
    private int gensymCounter = 0;

    public Analyzer() {
        this(new HashMap<>());
    }

    public Analyzer(Map<String, SyntaxRules> macroTable) {
        this.macroTable = macroTable;
    }

    public IrNode analyze(LispValue form) {
        scopes.clear();
        currentFunctionName = null;
        gensymCounter = 0;
        collectMutated(form);
        scopes.clear();
        currentFunctionName = null;
        return analyzeInner(form);
    }

    // ===================== Pre-pass: сбор мутируемых =====================

    private void collectMutated(LispValue form) {
        if (form instanceof Cons cons) {
            LispValue head = cons.car();
            if (head instanceof LispSymbol sym) {
                switch (sym.name()) {
                    case "set!" -> {
                        LispValue target = car(cons.cdr());
                        if (target instanceof LispSymbol t) {
                            markMutated(t.name());
                        }
                        return;
                    }
                    case "lambda" -> {
                        LispValue paramsVal = car(cons.cdr());
                        LispValue bodyVal = cdr(cons.cdr());
                        Scope s = new Scope();
                        LispValue p = paramsVal;
                        while (p instanceof Cons c) {
                            if (c.car() instanceof LispSymbol ps) s.names.add(ps.name());
                            p = c.cdr();
                        }
                        if (p instanceof LispSymbol rest) s.names.add(rest.name());
                        scopes.add(s);
                        collectMutatedBody(bodyVal);
                        scopes.remove(scopes.size() - 1);
                        return;
                    }
                    case "let" -> {
                        LispValue rest = cons.cdr();
                        LispValue first = car(rest);
                        if (first instanceof LispSymbol letName) {
                            LispValue bindingsVal = car(cdr(rest));
                            LispValue bodyVal = cdr(cdr(rest));
                            collectMutatedBindings(bindingsVal);
                            Scope s = new Scope();
                            s.names.add(letName.name());
                            s.mutated.add(letName.name());
                            addBindingNames(bindingsVal, s);
                            scopes.add(s);
                            collectMutatedBody(bodyVal);
                            scopes.remove(scopes.size() - 1);
                        } else {
                            LispValue bindingsVal = first;
                            LispValue bodyVal = cdr(rest);
                            collectMutatedBindings(bindingsVal);
                            Scope s = new Scope();
                            addBindingNames(bindingsVal, s);
                            scopes.add(s);
                            collectMutatedBody(bodyVal);
                            scopes.remove(scopes.size() - 1);
                        }
                        return;
                    }
                    case "letrec" -> {
                        LispValue rest = cons.cdr();
                        LispValue bindingsVal = car(rest);
                        LispValue bodyVal = cdr(rest);
                        collectMutatedBindings(bindingsVal);
                        Scope s = new Scope();
                        addBindingNames(bindingsVal, s);
                        scopes.add(s);
                        collectMutatedBody(bodyVal);
                        scopes.remove(scopes.size() - 1);
                        return;
                    }
                    default -> { }
                }
            }
            LispValue cur = form;
            while (cur instanceof Cons c) {
                collectMutated(c.car());
                cur = c.cdr();
            }
        }
    }

    private void collectMutatedBody(LispValue body) {
        LispValue cur = body;
        while (cur instanceof Cons c) {
            collectMutated(c.car());
            cur = c.cdr();
        }
    }

    private void collectMutatedBindings(LispValue bindingsVal) {
        LispValue cur = bindingsVal;
        while (cur instanceof Cons c) {
            LispValue pair = c.car();
            if (pair instanceof Cons pc) {
                collectMutated(cadr(pc));
            }
            cur = c.cdr();
        }
    }

    private void addBindingNames(LispValue bindingsVal, Scope s) {
        LispValue cur = bindingsVal;
        while (cur instanceof Cons c) {
            LispValue pair = c.car();
            if (pair instanceof Cons pc && pc.car() instanceof LispSymbol sym) {
                s.names.add(sym.name());
            }
            cur = c.cdr();
        }
    }

    private void markMutated(String name) {
        for (int i = scopes.size() - 1; i >= 0; i--) {
            if (scopes.get(i).names.contains(name)) {
                scopes.get(i).mutated.add(name);
                return;
            }
        }
    }

    // ===================== Основной проход =====================

    private IrNode analyzeInner(LispValue form) {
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

    private IrNode analyzeTail(LispValue form) {
        if (form instanceof Cons cons && cons.car() instanceof LispSymbol sym) {
            String name = sym.name();
            if (name.equals("if")) {
                return analyzeIf(cons, true);
            }
            if (name.equals("begin")) {
                return analyzeBeginTail(cons);
            }
            if (currentFunctionName != null && name.equals(currentFunctionName)) {
                List<IrNode> args = new ArrayList<>();
                LispValue cur = cons.cdr();
                while (cur instanceof Cons c) {
                    args.add(analyzeInner(c.car()));
                    cur = c.cdr();
                }
                return new TailCall(new VarRef(VarRef.Scope.GLOBAL, currentFunctionName), args);
            }
        }
        return analyzeInner(form);
    }

    private IrNode resolveVar(String name) {
        for (int i = scopes.size() - 1; i >= 0; i--) {
            Scope s = scopes.get(i);
            if (s.names.contains(name)) {
                boolean boxed = s.mutated.contains(name);
                // Для letrec — всегда LETREC (переменные в Environment)
                // Для обычного let/lambda — LOCAL если текущий scope
                boolean isLetrecScope = s instanceof LetrecScope;
                if (isLetrecScope) {
                    return new VarRef(boxed ? VarRef.Scope.BOXED : VarRef.Scope.LETREC, name);
                }
                boolean isLocal = (i == scopes.size() - 1);
                if (isLocal) {
                    return new VarRef(boxed ? VarRef.Scope.BOXED : VarRef.Scope.LOCAL, name);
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

            if (name.equals("define-syntax")) {
                return analyzeDefineSyntax(cons);
            }

            SyntaxRules rules = macroTable.get(name);
            if (rules != null) {
                LispValue expanded = MacroExpander.expand(cons, rules);
                if (expanded != null) {
                    return analyzeInner(expanded);
                }
            }

            switch (name) {
                case "quote" -> { return new Quote(cadr(cons)); }
                case "if" -> { return analyzeIf(cons, false); }
                case "begin" -> { return analyzeBegin(cons); }
                case "lambda" -> { return analyzeLambda(cons); }
                case "let" -> { return analyzeLet(cons); }
                case "letrec" -> { return analyzeLetRec(cons); }
                case "and" -> { return analyzeAnd(cons); }
                case "or" -> { return analyzeOr(cons); }
                case "define" -> { return analyzeDefine(cons); }
                case "set!" -> { return analyzeSetBang(cons); }
                case "parameterize" -> { return analyzeParameterize(cons); }
                default -> { }
            }
        }
        return analyzeCall(cons);
    }

    private IrNode analyzeDefineSyntax(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue nameVal = car(rest);
        if (!(nameVal instanceof LispSymbol nameSym)) {
            throw new LispSyntaxError("Имя макроса в define-syntax должно быть символом", 0, 0);
        }
        LispValue rulesVal = cadr(rest);
        if (!(rulesVal instanceof Cons rulesCons)
                || !(rulesCons.car() instanceof LispSymbol sr)
                || !sr.name().equals("syntax-rules")) {
            throw new LispSyntaxError("Ожидалось (syntax-rules ...)", 0, 0);
        }

        LispValue literalsVal = car(rulesCons.cdr());
        List<String> literals = new ArrayList<>();
        LispValue lcur = literalsVal;
        while (lcur instanceof Cons lc) {
            if (lc.car() instanceof LispSymbol ls) literals.add(ls.name());
            lcur = lc.cdr();
        }

        List<SyntaxRules.Rule> rules = new ArrayList<>();
        LispValue rcur = cdr(cdr(rulesCons));
        while (rcur instanceof Cons rc) {
            LispValue ruleForm = rc.car();
            LispValue pattern = car(ruleForm);
            LispValue template = cadr(ruleForm);
            rules.add(new SyntaxRules.Rule(pattern, template));
            rcur = rc.cdr();
        }

        macroTable.put(nameSym.name(), new SyntaxRules(literals, rules));
        return new Const(LispNil.INSTANCE);
    }

    private IrNode analyzeIf(Cons cons, boolean tail) {
        LispValue rest = cons.cdr();
        LispValue cond = car(rest);
        LispValue then = car(cdr(rest));
        LispValue els = cdr(cdr(rest));
        IrNode thenNode = tail ? analyzeTail(then) : analyzeInner(then);
        IrNode elseNode = els == LispNil.INSTANCE ? null
                : (tail ? analyzeTail(car(els)) : analyzeInner(car(els)));
        return new If(analyzeInner(cond), thenNode, elseNode);
    }

    private IrNode analyzeBegin(Cons cons) {
        List<IrNode> forms = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            forms.add(analyzeInner(c.car()));
            cur = c.cdr();
        }
        return new Begin(forms);
    }

    private IrNode analyzeBeginTail(Cons cons) {
        List<LispValue> forms = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            forms.add(c.car());
            cur = c.cdr();
        }
        if (forms.isEmpty()) {
            return new Begin(List.of());
        }
        List<IrNode> nodes = new ArrayList<>();
        for (int i = 0; i < forms.size() - 1; i++) {
            nodes.add(analyzeInner(forms.get(i)));
        }
        nodes.add(analyzeTail(forms.get(forms.size() - 1)));
        return nodes.size() == 1 ? nodes.get(0) : new Begin(nodes);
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

        Scope newScope = new Scope();
        newScope.names.addAll(params);
        if (restParam != null) newScope.names.add(restParam);
        markMutatedInForm(bodyVal, newScope);

        scopes.add(newScope);
        IrNode body = analyzeBody(bodyVal);
        scopes.remove(scopes.size() - 1);

        List<String> captured = collectCaptured(body, newScope.names);
        List<String> capturedBoxed = collectCapturedBoxed(body, newScope.names);
        return new Lambda(params, restParam, captured, capturedBoxed, body);
    }

    private IrNode analyzeLet(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue first = car(rest);

        if (first instanceof LispSymbol letName) {
            LispValue bindingsVal = car(cdr(rest));
            LispValue bodyVal = cdr(cdr(rest));
            return analyzeNamedLet(letName.name(), bindingsVal, bodyVal);
        }

        List<String> names = new ArrayList<>();
        List<LispValue> valueForms = new ArrayList<>();
        LispValue cur = first;
        while (cur instanceof Cons c) {
            LispValue pair = c.car();
            if (!(pair instanceof Cons pc) || !(pc.car() instanceof LispSymbol sym)) {
                throw new LispSyntaxError("Некорректная привязка let: " + pair, 0, 0);
            }
            names.add(sym.name());
            valueForms.add(cadr(pc));
            cur = c.cdr();
        }

        List<IrNode> valueNodes = new ArrayList<>();
        for (LispValue vf : valueForms) {
            valueNodes.add(analyzeInner(vf));
        }

        Scope newScope = new Scope();
        newScope.names.addAll(names);
        markMutatedInForm(cdr(rest), newScope);

        List<Let.Binding> bindings = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            boolean boxed = newScope.mutated.contains(names.get(i));
            bindings.add(new Let.Binding(names.get(i), valueNodes.get(i), boxed));
        }

        scopes.add(newScope);
        IrNode body = analyzeBody(cdr(rest));
        scopes.remove(scopes.size() - 1);
        return new Let(bindings, body);
    }

    private IrNode analyzeNamedLet(String name, LispValue bindingsVal, LispValue bodyVal) {
        List<String> names = new ArrayList<>();
        List<LispValue> valueForms = new ArrayList<>();
        LispValue cur = bindingsVal;
        while (cur instanceof Cons c) {
            LispValue pair = c.car();
            if (!(pair instanceof Cons pc) || !(pc.car() instanceof LispSymbol sym)) {
                throw new LispSyntaxError("Некорректная привязка let: " + pair, 0, 0);
            }
            names.add(sym.name());
            valueForms.add(cadr(pc));
            cur = c.cdr();
        }

        List<IrNode> valueNodes = new ArrayList<>();
        for (LispValue vf : valueForms) {
            valueNodes.add(analyzeInner(vf));
        }

        Scope newScope = new Scope();
        newScope.names.add(name);
        newScope.mutated.add(name);
        newScope.names.addAll(names);
        markMutatedInForm(bodyVal, newScope);

        scopes.add(newScope);

        Scope lambdaScope = new Scope();
        lambdaScope.names.addAll(names);
        markMutatedInForm(bodyVal, lambdaScope);
        scopes.add(lambdaScope);
        IrNode body = analyzeBody(bodyVal);
        scopes.remove(scopes.size() - 1);

        List<String> captured = collectCaptured(body, lambdaScope.names);
        List<String> capturedBoxed = collectCapturedBoxed(body, lambdaScope.names);
        Lambda lambda = new Lambda(names, null, captured, capturedBoxed, body);

        SetBang setLoop = new SetBang(VarRef.Scope.CAPTURED_BOXED, name, lambda);

        List<IrNode> callArgs = new ArrayList<>(valueNodes);
        Call call = new Call(new VarRef(VarRef.Scope.CAPTURED_BOXED, name), callArgs);

        Let.Binding loopBinding = new Let.Binding(name, new Const(LispBoolean.FALSE), true);
        Begin letBody = new Begin(List.of(setLoop, call));

        scopes.remove(scopes.size() - 1);
        return new Let(List.of(loopBinding), letBody);
    }

    private IrNode analyzeParameterize(Cons cons) {
        LispValue rest = cons.cdr();
        
        // Парсим bindings: ((param1 val1) (param2 val2) ...)
        List<Parameterize.Binding> bindings = new ArrayList<>();
        LispValue bindingsVal = car(rest);
        rest = cdr(rest);
        
        LispValue cur = bindingsVal;
        while (cur instanceof Cons bc) {
            LispValue binding = bc.car();
            if (binding instanceof Cons pair && pair.cdr() instanceof Cons valCons) {
                IrNode param = analyzeInner(pair.car());
                IrNode value = analyzeTail(valCons.car());
                bindings.add(new Parameterize.Binding(param, value));
            }
            cur = bc.cdr();
        }
        
        // Тело — rest
        IrNode body = analyzeBody(rest);
        
        return new Parameterize(bindings, body);
    }

    private IrNode analyzeLetRec(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue bindingsVal = car(rest);
        LispValue bodyVal = cdr(rest);

        // Парсим bindings
        List<String> names = new ArrayList<>();
        List<LispValue> valueForms = new ArrayList<>();
        LispValue cur = bindingsVal;
        while (cur instanceof Cons c) {
            LispValue pair = c.car();
            if (!(pair instanceof Cons pc) || !(pc.car() instanceof LispSymbol sym)) {
                throw new LispSyntaxError("Некорректная привязка letrec: " + pair, 0, 0);
            }
            names.add(sym.name());
            valueForms.add(cadr(pc));
            cur = c.cdr();
        }

        // Создаём scope для bindings (переменные видны внутри своих значений и тела)
        Scope newScope = new LetrecScope();
        ((LetrecScope) newScope).names.addAll(names);
        markMutatedInForm(cdr(rest), (LetrecScope) newScope);

        // Анализируем значения в этом scope
        List<IrNode> valueNodes = new ArrayList<>();
        LetrecScope letrecScope = (LetrecScope) newScope;
        for (LispValue vf : valueForms) {
            scopes.add(letrecScope);
            valueNodes.add(analyzeInner(vf));
            scopes.remove(scopes.size() - 1);
        }

        // Создаём SetBang для каждой переменной
        List<IrNode> setForms = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            boolean boxed = letrecScope.mutated.contains(names.get(i));
            VarRef ref = new VarRef(
                    boxed ? VarRef.Scope.BOXED : VarRef.Scope.LETREC,
                    names.get(i));
            setForms.add(new SetBang(ref.scope(), names.get(i), valueNodes.get(i)));
        }

        // Анализируем тело в том же scope — переменные видны внутри lambda
        scopes.add(letrecScope);
        IrNode body = analyzeBody(bodyVal);
        scopes.remove(scopes.size() - 1);

        // Result: (begin (define x #f) ... (set! x val1) ... body)
        // Без let — все через Environment
        List<IrNode> defineForms = new ArrayList<>();
        for (String name : names) {
            defineForms.add(new Define(name, new Const(LispBoolean.FALSE)));
        }

        List<IrNode> allForms = new ArrayList<>();
        allForms.addAll(defineForms);
        allForms.addAll(setForms);
        allForms.add(body);
        return new Begin(allForms);
    }

    private IrNode analyzeAnd(Cons cons) {
        List<IrNode> forms = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            forms.add(analyzeInner(c.car()));
            cur = c.cdr();
        }
        if (forms.isEmpty()) return new Const(LispBoolean.TRUE);
        IrNode result = forms.get(forms.size() - 1);
        for (int i = forms.size() - 2; i >= 0; i--) {
            result = new If(forms.get(i), result, null);
        }
        return result;
    }

    /**
     * (or a b c) → (let ((t1 a)) (if t1 t1 (let ((t2 b)) (if t2 t2 c))))
     * Без двойного вычисления (t1/t2 — gensym-имена).
     */
    private IrNode analyzeOr(Cons cons) {
        List<IrNode> forms = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            forms.add(analyzeInner(c.car()));
            cur = c.cdr();
        }
        if (forms.isEmpty()) return new Const(LispBoolean.FALSE);
        IrNode result = forms.get(forms.size() - 1);
        for (int i = forms.size() - 2; i >= 0; i--) {
            String tmp = "or$" + (gensymCounter++);
            IrNode body = new If(
                    new VarRef(VarRef.Scope.LOCAL, tmp),
                    new VarRef(VarRef.Scope.LOCAL, tmp),
                    result);
            result = new Let(
                    List.of(new Let.Binding(tmp, forms.get(i), false)),
                    body);
        }
        return result;
    }

    private IrNode analyzeCall(Cons cons) {
        IrNode fn = analyzeInner(cons.car());
        List<IrNode> args = new ArrayList<>();
        LispValue cur = cons.cdr();
        while (cur instanceof Cons c) {
            args.add(analyzeInner(c.car()));
            cur = c.cdr();
        }
        return new Call(fn, args);
    }

    private IrNode analyzeDefine(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue target = car(rest);

        if (target instanceof LispSymbol sym) {
            LispValue valueForm = car(cdr(cdr(cons)));
            return new Define(sym.name(), analyzeInner(valueForm));
        }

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

            Scope newScope = new Scope();
            newScope.names.addAll(params);
            if (restParam != null) newScope.names.add(restParam);
            markMutatedInForm(bodyVal, newScope);

            scopes.add(newScope);
            String prevFn = currentFunctionName;
            currentFunctionName = fnName.name();
            IrNode body = analyzeBody(bodyVal);
            currentFunctionName = prevFn;
            scopes.remove(scopes.size() - 1);

            List<String> captured = collectCaptured(body, newScope.names);
            List<String> capturedBoxed = collectCapturedBoxed(body, newScope.names);
            return new Define(fnName.name(),
                    new Lambda(params, restParam, captured, capturedBoxed, body));
        }

        throw new LispSyntaxError("Некорректная форма define: " + cons, 0, 0);
    }

    private IrNode analyzeSetBang(Cons cons) {
        LispValue rest = cons.cdr();
        LispValue target = car(rest);
        if (!(target instanceof LispSymbol sym)) {
            throw new LispSyntaxError("Цель set! должна быть символом: " + target, 0, 0);
        }
        IrNode value = analyzeInner(cadr(rest));
        VarRef ref = (VarRef) resolveVar(sym.name());
        return new SetBang(ref.scope(), sym.name(), value);
    }

    private IrNode analyzeBody(LispValue bodyVal) {
        List<LispValue> forms = new ArrayList<>();
        LispValue cur = bodyVal;
        while (cur instanceof Cons c) {
            forms.add(c.car());
            cur = c.cdr();
        }
        if (forms.isEmpty()) {
            throw new LispSyntaxError("Пустое тело", 0, 0);
        }
        List<IrNode> nodes = new ArrayList<>();
        for (int i = 0; i < forms.size() - 1; i++) {
            nodes.add(analyzeInner(forms.get(i)));
        }
        nodes.add(analyzeTail(forms.get(forms.size() - 1)));
        return nodes.size() == 1 ? nodes.get(0) : new Begin(nodes);
    }

    private List<String> collectCaptured(IrNode body, Set<String> ownScope) {
        Set<String> allRefs = new HashSet<>();
        collectVarRefs(body, allRefs);
        allRefs.removeAll(ownScope);
        Set<String> captured = new HashSet<>();
        for (String name : allRefs) {
            if (isInOuterScope(name) && !isMutatedInOuterScope(name)) {
                captured.add(name);
            }
        }
        return new ArrayList<>(captured);
    }

    private List<String> collectCapturedBoxed(IrNode body, Set<String> ownScope) {
        Set<String> allRefs = new HashSet<>();
        collectVarRefs(body, allRefs);
        allRefs.removeAll(ownScope);
        Set<String> boxed = new HashSet<>();
        for (String name : allRefs) {
            if (isInOuterScope(name) && isMutatedInOuterScope(name)) {
                boxed.add(name);
            }
        }
        return new ArrayList<>(boxed);
    }

    private boolean isInOuterScope(String name) {
        for (Scope s : scopes) {
            if (s.names.contains(name)) return true;
        }
        return false;
    }

    private boolean isMutatedInOuterScope(String name) {
        for (Scope s : scopes) {
            if (s.names.contains(name)) return s.mutated.contains(name);
        }
        return false;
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
        } else if (node instanceof TailCall t) {
            collectVarRefs(t.fn(), out);
            for (IrNode a : t.args()) collectVarRefs(a, out);
        } else if (node instanceof Let l) {
            for (Let.Binding b : l.bindings()) collectVarRefs(b.value(), out);
            collectVarRefs(l.body(), out);
        } else if (node instanceof LetRec lr) {
            for (LetRec.Binding b : lr.bindings()) collectVarRefs(b.value(), out);
            collectVarRefs(lr.body(), out);
        } else if (node instanceof Lambda l) {
            collectVarRefs(l.body(), out);
        } else if (node instanceof SetBang s) {
            collectVarRefs(s.value(), out);
        } else if (node instanceof Define d) {
            collectVarRefs(d.value(), out);
        } else if (node instanceof Parameterize p) {
            for (Parameterize.Binding b : p.bindings()) {
                collectVarRefs(b.parameter(), out);
                collectVarRefs(b.value(), out);
            }
            collectVarRefs(p.body(), out);
        }
    }

    private void markMutatedInForm(LispValue form, Scope scope) {
        if (form instanceof Cons cons) {
            if (cons.car() instanceof LispSymbol sym && sym.name().equals("set!")) {
                LispValue target = car(cons.cdr());
                if (target instanceof LispSymbol t && scope.names.contains(t.name())) {
                    scope.mutated.add(t.name());
                }
                return;
            }
            LispValue cur = form;
            while (cur instanceof Cons c) {
                markMutatedInForm(c.car(), scope);
                cur = c.cdr();
            }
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

    private static class Scope {
        final Set<String> names = new HashSet<>();
        final Set<String> mutated = new HashSet<>();
    }

    /** Специальный scope для letrec — переменные хранятся в Environment. */
    private static class LetrecScope extends Scope {
    }
}