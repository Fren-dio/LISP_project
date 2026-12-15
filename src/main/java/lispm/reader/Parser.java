package lispm.reader;

import lispm.reader.Token.TokenType;
import lispm.runtime.Cons;
import lispm.runtime.LispBoolean;
import lispm.runtime.LispInteger;
import lispm.runtime.LispNil;
import lispm.runtime.LispString;
import lispm.runtime.LispSymbol;
import lispm.runtime.LispValue;
import lispm.runtime.error.LispSyntaxError;

import java.util.ArrayList;
import java.util.List;

/**
 * Парсер S-выражений: список токенов → список LispValue.
 *
 * Поддерживает: числа, символы, строки, булевы #t/#f, списки,
 * dotted pairs (x . rest), quote-сахар ('x → (quote x)).
 */
public final class Parser {

    private final List<Token> tokens;
    private int pos = 0;

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    /** Разобрать все выражения из потока токенов. */
    public List<LispValue> parseAll() {
        List<LispValue> result = new ArrayList<>();
        while (!isAtEnd()) {
            result.add(parseExpr());
        }
        return result;
    }

    private LispValue parseExpr() {
        Token t = peek();
        return switch (t.type()) {
            case NUMBER -> { advance(); yield new LispInteger(Long.parseLong(t.text())); }
            case STRING -> { advance(); yield new LispString(t.text()); }
            case SYMBOL -> { advance(); yield new LispSymbol(t.text()); }
            case BOOLEAN -> { advance(); yield t.text().equals("#t")
                    ? LispBoolean.TRUE : LispBoolean.FALSE; }
            case LPAREN -> parseList();
            case QUOTE -> parseQuote();
            case RPAREN -> throw new LispSyntaxError("Лишняя закрывающая скобка",
                    t.position().line(), t.position().column());
            case EOF -> throw new LispSyntaxError("Неожиданный конец ввода",
                    t.position().line(), t.position().column());
        };
    }

    private LispValue parseList() {
        Token open = advance(); // (
        List<LispValue> elements = new ArrayList<>();
        while (!isAtEnd() && peek().type() != TokenType.RPAREN) {
            if (isDot(peek())) {
                advance(); // .
                if (isAtEnd() || peek().type() == TokenType.RPAREN) {
                    throw new LispSyntaxError("Ожидалось выражение после '.'",
                            peek().position().line(), peek().position().column());
                }
                LispValue tail = parseExpr();
                if (isAtEnd() || peek().type() != TokenType.RPAREN) {
                    throw new LispSyntaxError("После dotted pair ожидалась ')'",
                            peek().position().line(), peek().position().column());
                }
                advance(); // )
                LispValue result = tail;
                for (int i = elements.size() - 1; i >= 0; i--) {
                    result = new Cons(elements.get(i), result);
                }
                return result;
            }
            elements.add(parseExpr());
        }
        if (isAtEnd()) {
            throw new LispSyntaxError("Незакрытая скобка",
                    open.position().line(), open.position().column());
        }
        advance(); // )
        LispValue result = LispNil.INSTANCE;
        for (int i = elements.size() - 1; i >= 0; i--) {
            result = new Cons(elements.get(i), result);
        }
        return result;
    }

    private LispValue parseQuote() {
        Token q = advance(); // '
        if (isAtEnd()) {
            throw new LispSyntaxError("Ожидалось выражение после '",
                    q.position().line(), q.position().column());
        }
        LispValue inner = parseExpr();
        return new Cons(new LispSymbol("quote"), new Cons(inner, LispNil.INSTANCE));
    }

    private static boolean isDot(Token t) {
        return t.type() == TokenType.SYMBOL && t.text().equals(".");
    }

    private boolean isAtEnd() {
        return pos >= tokens.size() || tokens.get(pos).type() == TokenType.EOF;
    }

    private Token peek() { return tokens.get(pos); }
    private Token advance() { return tokens.get(pos++); }
}