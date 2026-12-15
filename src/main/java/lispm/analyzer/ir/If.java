package lispm.analyzer.ir;

/** (if cond then else). else может быть null (нет ветки else). */
public record If(IrNode cond, IrNode then, IrNode elseNode) implements IrNode {
}