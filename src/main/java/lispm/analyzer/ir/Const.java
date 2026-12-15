package lispm.analyzer.ir;

import lispm.runtime.LispValue;

/** Константное значение. */
public record Const(LispValue value) implements IrNode {
}