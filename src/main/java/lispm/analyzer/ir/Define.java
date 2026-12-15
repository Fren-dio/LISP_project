package lispm.analyzer.ir;

/**
 * (define name value).
 * Для (define (f x) body) Analyzer преобразует в Define("f", Lambda(...)).
 */
public record Define(String name, IrNode value) implements IrNode {
}