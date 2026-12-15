package lispm.analyzer.ir;

import java.util.List;

/** Хвостовой самовызов — компилируется в GOTO на начало метода. */
public record TailCall(IrNode fn, List<IrNode> args) implements IrNode {
}