package lispm.runtime.error;

/** Обращение к неопределённой переменной (при выполнении). */
public class LispUndefinedVariable extends LispException {
    public LispUndefinedVariable(String name) {
        super("Неопределённая переменная: " + name);
    }
}