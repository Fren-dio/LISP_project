package lispm.analyzer.ir;

import java.util.List;

/** (begin e1 e2 ... en) — выполняет по порядку, возвращает последнее. */
public record Begin(List<IrNode> forms) implements IrNode {
}