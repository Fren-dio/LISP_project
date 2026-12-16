package lispm.analyzer.ir;

/**
 * Ссылка на переменную.
 * scope: LOCAL (JVM slot, значение), CAPTURED (поле-значение),
 *        CAPTURED_BOXED (поле-Cell), BOXED (JVM slot, Cell), GLOBAL (Environment),
 *        LETREC (Environment — для letrec).
 */
public record VarRef(Scope scope, String name) implements IrNode {

    public enum Scope {
        LOCAL, CAPTURED, CAPTURED_BOXED, BOXED, GLOBAL, LETREC
    }
}