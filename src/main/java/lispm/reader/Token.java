package lispm.reader;

/**
 * Токен — единица лексического анализа.
 *
 * @param type     тип токена
 * @param text     исходный текст токена (для чисел/символов — как в исходнике)
 * @param position позиция в исходном тексте (для сообщений об ошибках)
 */
public record Token(TokenType type, String text, Position position) {

    /** Тип токена. */
    public enum TokenType {
        LPAREN,   // (
        RPAREN,   // )
        QUOTE,    // '
        NUMBER,   // 123
        SYMBOL,   // foo, +, define, ...
        STRING,   // "hello"
        BOOLEAN,  // #t или #f
        EOF       // конец ввода
    }

    /**
     * Позиция в исходном тексте: строка и столбец (1-based).
     */
    public record Position(int line, int column) {
        @Override
        public String toString() {
            return line + ":" + column;
        }
    }
}