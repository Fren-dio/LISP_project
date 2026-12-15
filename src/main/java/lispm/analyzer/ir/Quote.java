package lispm.analyzer.ir;

import lispm.runtime.LispValue;

/** (quote datum). */
public record Quote(LispValue datum) implements IrNode {
}