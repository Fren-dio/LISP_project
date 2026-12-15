package lispm.runtime;

/** Вспомогательные методы, вызываемые из сгенерированного байт-кода. */
public final class RuntimeSupport {

    private RuntimeSupport() {
    }

    /** Собрать список из args[from..] (для rest-аргумента). */
    public static LispValue listFromArgs(Object[] args, int from) {
        LispValue result = LispNil.INSTANCE;
        for (int i = args.length - 1; i >= from; i--) {
            result = new Cons((LispValue) args[i], result);
        }
        return result;
    }
}