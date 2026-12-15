package lispm.analyzer.ir;

import java.util.List;

/** Вызов функции: (fn arg1 arg2 ...). */
public record Call(IrNode fn, List<IrNode> args) implements IrNode {
}