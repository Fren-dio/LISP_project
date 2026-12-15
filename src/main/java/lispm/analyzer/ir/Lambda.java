package lispm.analyzer.ir;

import java.util.List;

/**
 * (lambda (params...) body).
 * restParam — имя rest-аргумента (или null, если его нет).
 * capturedVars / capturedVarsBoxed — имена захваченных переменных
 * (немутируемые и мутируемые соответственно), порядок фиксирован Analyzer'ом
 * (см. CONTRACT.md, раздел «Замыкания»).
 */
public record Lambda(
        List<String> params,
        String restParam,
        List<String> capturedVars,
        List<String> capturedVarsBoxed,
        IrNode body) implements IrNode {
}