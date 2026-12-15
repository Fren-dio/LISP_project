package lispm.analyzer.ir;

/** (set! name value). */
public record SetBang(VarRef.Scope scope, String name, IrNode value) implements IrNode {
}