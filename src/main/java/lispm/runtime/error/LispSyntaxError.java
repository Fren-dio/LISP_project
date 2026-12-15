package lispm.runtime.error;

/** Ошибка чтения/синтаксиса с позицией в исходном тексте. */
public class LispSyntaxError extends LispException {
    private final int line;
    private final int column;

    public LispSyntaxError(String message, int line, int column) {
        super(message + " (позиция " + line + ":" + column + ")");
        this.line = line;
        this.column = column;
    }

    public int line() { return line; }
    public int column() { return column; }
}