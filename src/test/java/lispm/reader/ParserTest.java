package lispm.reader;

import lispm.runtime.Cons;
import lispm.runtime.LispInteger;
import lispm.runtime.LispNil;
import lispm.runtime.LispString;
import lispm.runtime.LispSymbol;
import lispm.runtime.LispValue;
import lispm.runtime.error.LispSyntaxError;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParserTest {

    private List<LispValue> parse(String src) {
        return new Parser(new Tokenizer(src).tokenize()).parseAll();
    }

    private LispValue parseOne(String src) {
        List<LispValue> all = parse(src);
        assertEquals(1, all.size(), "ожидалось одно выражение");
        return all.get(0);
    }

    @Test
    void integer() {
        assertEquals(new LispInteger(42), parseOne("42"));
    }

    @Test
    void string() {
        assertEquals(new LispString("hi"), parseOne("\"hi\""));
    }

    @Test
    void symbol() {
        assertEquals(new LispSymbol("foo"), parseOne("foo"));
    }

    @Test
    void emptyListIsNil() {
        assertSame(LispNil.INSTANCE, parseOne("()"));
    }

    @Test
    void listOfNumbers() {
        // (1 2 3)
        LispValue v = parseOne("(1 2 3)");
        assertInstanceOf(Cons.class, v);
        Cons c = (Cons) v;
        assertEquals(new LispInteger(1), c.car());
        Cons rest = (Cons) c.cdr();
        assertEquals(new LispInteger(2), rest.car());
        Cons rest2 = (Cons) rest.cdr();
        assertEquals(new LispInteger(3), rest2.car());
        assertSame(LispNil.INSTANCE, rest2.cdr());
    }

    @Test
    void nestedList() {
        // (1 (2 3))
        LispValue v = parseOne("(1 (2 3))");
        Cons c = (Cons) v;
        assertEquals(new LispInteger(1), c.car());
        Cons inner = (Cons) c.cdr();
        assertInstanceOf(Cons.class, inner.car()); // (2 3)
    }

    @Test
    void quoteSugar() {
        // 'x → (quote x)
        LispValue v = parseOne("'x");
        Cons c = (Cons) v;
        assertEquals(new LispSymbol("quote"), c.car());
        Cons rest = (Cons) c.cdr();
        assertEquals(new LispSymbol("x"), rest.car());
        assertSame(LispNil.INSTANCE, rest.cdr());
    }

    @Test
    void multipleExpressions() {
        List<LispValue> all = parse("1 2 3");
        assertEquals(3, all.size());
    }

    @Test
    void unbalancedOpenThrows() {
        assertThrows(LispSyntaxError.class, () -> parse("(1 2"));
    }

    @Test
    void unbalancedCloseThrows() {
        assertThrows(LispSyntaxError.class, () -> parse("1)"));
    }

    @Test
    void quoteWithoutExpressionThrows() {
        assertThrows(LispSyntaxError.class, () -> parse("'"));
    }

    @Test
    void dottedPairInParams() {
        LispValue v = parseOne("(x . rest)");
        // ожидаем Cons(x, rest), а не список из трёх элементов (x, ., rest)
        assertInstanceOf(Cons.class, v);
        Cons c = (Cons) v;
        assertEquals(new LispSymbol("x"), c.car());
        assertEquals(new LispSymbol("rest"), c.cdr());
    }
}