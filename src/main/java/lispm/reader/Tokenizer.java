package lispm.reader;

import lispm.reader.Token.Position;
import lispm.reader.Token.TokenType;

import java.util.ArrayList;
import java.util.List;

/**
 * Лексический анализатор: превращает текст в список токенов.
 *
 * Пробелы и комментарии (; до конца строки) пропускаются.
 * Ошибки синтаксиса сообщаются через {@link lispm.runtime.error.LispSyntaxError}.
 */
public final class Tokenizer {

    private final String source;
    private int pos = 0;
    private int line = 1;
    private int column = 1;

    public Tokenizer(String source) {
        this.source = source;
    }

    /** Токенизировать весь ввод. Последний токен — EOF. */
    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();
        while (true) {
            skipWhitespaceAndComments();
            if (isAtEnd()) {
                tokens.add(new Token(TokenType.EOF, "", currentPosition()));
                return tokens;
            }
            tokens.add(nextToken());
        }
    }

    private Token nextToken() {
        Position start = currentPosition();
        char c = peek();

        if (c == '(') { advance(); return new Token(TokenType.LPAREN, "(", start); }
        if (c == ')') { advance(); return new Token(TokenType.RPAREN, ")", start); }
        if (c == '\'') { advance(); return new Token(TokenType.QUOTE, "'", start); }
        if (c == '"') { return readString(start); }
        if (c == '#') { return readBoolean(start); }
        if (isDigit(c) || (c == '-' && isDigit(peekNext()))) {
            return readNumber(start);
        }
        if (isSymbolStart(c)) {
            return readSymbol(start);
        }
        throw new lispm.runtime.error.LispSyntaxError(
                "Неожиданный символ '" + c + "'", start.line(), start.column());
    }

    private Token readBoolean(Position start) {
        advance(); // '#'
        if (isAtEnd()) {
            throw new lispm.runtime.error.LispSyntaxError(
                    "Ожидалось t или f после #", start.line(), start.column());
        }
        char b = advance();
        if (b == 't') return new Token(TokenType.BOOLEAN, "#t", start);
        if (b == 'f') return new Token(TokenType.BOOLEAN, "#f", start);
        throw new lispm.runtime.error.LispSyntaxError(
                "Ожидалось #t или #f, получено #" + b, start.line(), start.column());
    }

    private Token readString(Position start) {
        advance(); // открывающая "
        StringBuilder sb = new StringBuilder();
        while (!isAtEnd() && peek() != '"') {
            char c = advance();
            if (c == '\\' && !isAtEnd()) {
                char esc = advance();
                sb.append(switch (esc) {
                    case 'n' -> '\n';
                    case 't' -> '\t';
                    case '"' -> '"';
                    case '\\' -> '\\';
                    default -> esc;
                });
            } else {
                sb.append(c);
            }
        }
        if (isAtEnd()) {
            throw new lispm.runtime.error.LispSyntaxError(
                    "Незакрытая строка", start.line(), start.column());
        }
        advance(); // закрывающая "
        return new Token(TokenType.STRING, sb.toString(), start);
    }

    private Token readNumber(Position start) {
        StringBuilder sb = new StringBuilder();
        if (peek() == '-') sb.append(advance());
        while (!isAtEnd() && isDigit(peek())) sb.append(advance());
        return new Token(TokenType.NUMBER, sb.toString(), start);
    }

    private Token readSymbol(Position start) {
        StringBuilder sb = new StringBuilder();
        while (!isAtEnd() && isSymbolPart(peek())) sb.append(advance());
        return new Token(TokenType.SYMBOL, sb.toString(), start);
    }

    private void skipWhitespaceAndComments() {
        while (!isAtEnd()) {
            char c = peek();
            if (Character.isWhitespace(c)) {
                advance();
            } else if (c == ';') {
                while (!isAtEnd() && peek() != '\n') advance();
            } else {
                return;
            }
        }
    }

    private boolean isAtEnd() { return pos >= source.length(); }
    private char peek() { return source.charAt(pos); }
    private char peekNext() { return pos + 1 < source.length() ? source.charAt(pos + 1) : '\0'; }

    private char advance() {
        char c = source.charAt(pos++);
        if (c == '\n') { line++; column = 1; } else { column++; }
        return c;
    }

    private Position currentPosition() { return new Position(line, column); }

    private static boolean isDigit(char c) { return c >= '0' && c <= '9'; }
    private static boolean isSymbolStart(char c) {
        return Character.isLetter(c)
                || "+-*/=<>!?_.$%&:".indexOf(c) >= 0;
    }
    private static boolean isSymbolPart(char c) {
        return isSymbolStart(c) || isDigit(c);
    }
}