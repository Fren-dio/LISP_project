package lispm.macros;

import lispm.runtime.LispValue;

import java.util.List;

/**
 * Одно правило syntax-rules: образец (pattern) и шаблон (template).
 * Образец — S-выражение с переменными образца (symbols) и литералами.
 * Шаблон — S-выражение, в которое подставляются значения переменных.
 */
public record SyntaxRules(
        List<String> literals,
        List<Rule> rules) {

    /** Одно правило: pattern → template. */
    public record Rule(LispValue pattern, LispValue template) {
    }
}