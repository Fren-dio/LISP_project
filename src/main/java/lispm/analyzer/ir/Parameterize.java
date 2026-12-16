package lispm.analyzer.ir;

import java.util.List;

/**
 * IR-узел для special form parameterize.
 * Синтаксис: (parameterize ((param1 val1) (param2 val2) ...) body...)
 * Временно связывает параметры с значениями в пределах body.
 */
public record Parameterize(List<Binding> bindings, IrNode body) implements IrNode {

    public record Binding(IrNode parameter, IrNode value) implements IrNode {}
}
