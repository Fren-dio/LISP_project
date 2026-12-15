package lispm.analyzer.ir;

/**
 * Ссылка на переменную.
 * scope: LOCAL (JVM slot), CAPTURED (поле-значение),
 *        CAPTURED_BOXED (поле-Cell), GLOBAL (Environment).
 */
public record VarRef(Scope scope, String name) implements IrNode {

    public enum Scope {
        LOCAL, CAPTURED, CAPTURED_BOXED, GLOBAL
    }
}