package lispm.reader;

import org.junit.jupiter.api.Test;
import lispm.reader.Token.TokenType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TokenizerTest {

    private List<Token> tokenize(String src) {
        return new Tokenizer(src).tokenize();
    }

    @Test
    void emptyInputYieldsEof() {
        List<Token> tokens = tokenize("");
        assertEquals(1, tokens.size());
        assertEquals(TokenType.EOF, tokens.get(0).type());
    }

    @Test
    void parensAndQuote() {
        List<Token> tokens = tokenize("('a)");
        assertEquals(TokenType.LPAREN, tokens.get(0).type());
        assertEquals(TokenType.QUOTE, tokens.get(1).type());
        assertEquals(TokenType.SYMBOL, tokens.get(2).type());
        assertEquals("a", tokens.get(2).text());
        assertEquals(TokenType.RPAREN, tokens.get(3).type());
        assertEquals(TokenType.EOF, tokens.get(4).type());
    }

    @Test
    void numbers() {
        List<Token> tokens = tokenize("42 -7 0");
        assertEquals("42", tokens.get(0).text());
        assertEquals("-7", tokens.get(1).text());
        assertEquals("0", tokens.get(2).text());
        assertEquals(TokenType.NUMBER, tokens.get(0).type());
    }

    @Test
    void strings() {
        List<Token> tokens = tokenize("\"hello world\"");
        assertEquals(TokenType.STRING, tokens.get(0).type());
        assertEquals("hello world", tokens.get(0).text());
    }

    @Test
    void commentsAreSkipped() {
        List<Token> tokens = tokenize("; comment\n42 ; another\n");
        assertEquals(2, tokens.size());
        assertEquals(TokenType.NUMBER, tokens.get(0).type());
        assertEquals(TokenType.EOF, tokens.get(1).type());
    }

    @Test
    void symbols() {
        List<Token> tokens = tokenize("define + foo-bar x?");
        assertEquals("define", tokens.get(0).text());
        assertEquals("+", tokens.get(1).text());
        assertEquals("foo-bar", tokens.get(2).text());
        assertEquals("x?", tokens.get(3).text());
    }

    @Test
    void positionIsTracked() {
        List<Token> tokens = tokenize("(\n  a)");
        Token a = tokens.get(1);
        assertEquals(2, a.position().line());
        assertEquals(3, a.position().column());
    }
}