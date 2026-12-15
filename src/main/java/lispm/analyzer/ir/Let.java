package lispm.analyzer.ir;

import java.util.List;

/**
 * (let ((name1 val1) (name2 val2) ...) body).
 * Привязки — список пар (имя, узел значения).
 */
public record Let(List<Binding> bindings, IrNode body) implements IrNode {

    public record Binding(String name, IrNode value) {
    }
}