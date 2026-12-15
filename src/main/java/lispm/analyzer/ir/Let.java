package lispm.analyzer.ir;

import java.util.List;

/**
 * (let ((name1 val1) (name2 val2) ...) body).
 * Привязки — список Binding(имя, узел значения, boxed).
 * boxed=true означает, что переменная мутируема и хранится в Cell
 * (в JVM local slot лежит ссылка на Cell, а не значение).
 */
public record Let(List<Binding> bindings, IrNode body) implements IrNode {

    public record Binding(String name, IrNode value, boolean boxed) {
    }
}