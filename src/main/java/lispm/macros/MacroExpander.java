package lispm.macros;

import lispm.runtime.Cons;
import lispm.runtime.LispNil;
import lispm.runtime.LispSymbol;
import lispm.runtime.LispValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Раскрытие макросов syntax-rules (эллипсис одного уровня).
 *
 * expand(form, rules): если form соответствует pattern какого-то правила —
 * подставить template с привязками из сопоставления и вернуть результат.
 * Если ни одно правило не подошло — вернуть null (не макрос).
 */
public final class MacroExpander {

    private MacroExpander() {
    }

    /** Раскрыть форму по правилам; null — если ни одно правило не подошло. */
    public static LispValue expand(LispValue form, SyntaxRules rules) {
        for (SyntaxRules.Rule rule : rules.rules()) {
            Map<String, Object> bindings = new HashMap<>();
            if (match(rule.pattern(), form, rules.literals(), bindings)) {
                return substitute(rule.template(), bindings);
            }
        }
        return null;
    }

    // ---- сопоставление ----

    /**
     * Сопоставить pattern с form. При успехе заполнить bindings и вернуть true.
     * Значение в bindings: LispValue для обычной переменной,
     * List<Object> (список привязок) для переменной под эллипсисом.
     */
    private static boolean match(LispValue pattern, LispValue form,
                                 List<String> literals, Map<String, Object> bindings) {
        // символ
        if (pattern instanceof LispSymbol ps) {
            String name = ps.name();
            if (name.equals("_")) {
                return true; // wildcard — что угодно
            }
            if (literals.contains(name)) {
                return form instanceof LispSymbol fs && fs.name().equals(name);
            }
            // переменная образца
            bindings.put(name, form);
            return true;
        }
        // список
        if (pattern instanceof Cons pc) {
            if (!(form instanceof Cons fc)) return false;
            return matchList(pc, fc, literals, bindings);
        }
        // константа (число, строка, nil, ...)
        return pattern.equals(form);
    }

    /**
     * Сопоставить список pattern со списком form. Поддерживает эллипсис:
     * элемент pattern, за которым следует "...", повторяется 0+ раз.
     */
    private static boolean matchList(Cons pattern, Cons form,
                                     List<String> literals, Map<String, Object> bindings) {
        // Разложим оба списка в массивы
        List<LispValue> pItems = toList(pattern);
        List<LispValue> fItems = toList(form);

        // Найдём позицию эллипсиса в pattern
        int ellipsisAt = -1;
        for (int i = 0; i < pItems.size() - 1; i++) {
            if (pItems.get(i + 1) instanceof LispSymbol s && s.name().equals("...")) {
                ellipsisAt = i;
                break;
            }
        }

        if (ellipsisAt < 0) {
            // без эллипсиса — длины должны совпадать
            if (pItems.size() != fItems.size()) return false;
            for (int i = 0; i < pItems.size(); i++) {
                if (!match(pItems.get(i), fItems.get(i), literals, bindings)) return false;
            }
            return true;
        }

        // с эллипсисом: pItems[ellipsisAt] повторяется
        // prefix: pItems[0..ellipsisAt-1] — фиксированные
        // suffix: pItems[ellipsisAt+2..] — фиксированные в конце
        int prefix = ellipsisAt;
        int suffix = pItems.size() - ellipsisAt - 2;

        if (fItems.size() < prefix + suffix) return false;

        for (int i = 0; i < prefix; i++) {
            if (!match(pItems.get(i), fItems.get(i), literals, bindings)) return false;
        }
        for (int i = 0; i < suffix; i++) {
            if (!match(pItems.get(pItems.size() - 1 - i),
                    fItems.get(fItems.size() - 1 - i), literals, bindings)) return false;
        }

        // средняя часть — под эллипсис
        LispValue repeatedPattern = pItems.get(ellipsisAt);
        List<Object> collected = new ArrayList<>();
        int midStart = prefix;
        int midEnd = fItems.size() - suffix;
        for (int i = midStart; i < midEnd; i++) {
            Map<String, Object> sub = new HashMap<>();
            if (!match(repeatedPattern, fItems.get(i), literals, sub)) return false;
            // собираем привязки: для каждой переменной в repeatedPattern — значение
            // (упрощённо: берём единственную переменную из sub)
            collected.add(sub);
        }
        // Если repeatedPattern — символ, соберём значения этой переменной
        if (repeatedPattern instanceof LispSymbol rs) {
            List<Object> values = new ArrayList<>();
            for (Object sub : collected) {
                values.add(((Map<?, ?>) sub).get(rs.name()));
            }
            bindings.put(rs.name(), values);
        } else {
            // сложный повторяющийся образец — не поддерживаем (упрощение)
            throw new UnsupportedOperationException(
                    "Повторяющийся образец сложной формы пока не поддерживается");
        }
        return true;
    }

    // ---- подстановка ----

    private static LispValue substitute(LispValue template, Map<String, Object> bindings) {
        if (template instanceof LispSymbol sym) {
            if (bindings.containsKey(sym.name())) {
                return (LispValue) bindings.get(sym.name());
            }
            return sym;
        }
        if (template instanceof Cons cons) {
            List<LispValue> items = toList(cons);
            List<LispValue> result = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                LispValue item = items.get(i);
                // эллипсис после элемента?
                if (i + 1 < items.size()
                        && items.get(i + 1) instanceof LispSymbol es
                        && es.name().equals("...")) {
                    // развернуть список привязок
                    if (item instanceof LispSymbol vs) {
                        Object bound = bindings.get(vs.name());
                        if (bound instanceof List<?> list) {
                            for (Object o : list) {
                                result.add((LispValue) o);
                            }
                        } else {
                            // не список — просто подставить
                            result.add(substitute(item, bindings));
                        }
                    } else {
                        throw new UnsupportedOperationException(
                                "Эллипсис для сложного шаблона пока не поддерживается");
                    }
                    i++; // пропустить "..."
                } else {
                    result.add(substitute(item, bindings));
                }
            }
            return fromList(result);
        }
        return template;
    }

    // ---- утилиты ----

    private static List<LispValue> toList(LispValue v) {
        List<LispValue> out = new ArrayList<>();
        LispValue cur = v;
        while (cur instanceof Cons c) {
            out.add(c.car());
            cur = c.cdr();
        }
        return out;
    }

    private static LispValue fromList(List<LispValue> items) {
        LispValue result = LispNil.INSTANCE;
        for (int i = items.size() - 1; i >= 0; i--) {
            result = new Cons(items.get(i), result);
        }
        return result;
    }
}