package lispm.runtime.error;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ErrorsTest {

    @Test
    void syntaxErrorCarriesPosition() {
        LispSyntaxError e = new LispSyntaxError("незакрытая скобка", 3, 7);
        assertEquals(3, e.line());
        assertEquals(7, e.column());
        assertTrue(e.getMessage().contains("3:7"));
    }

    @Test
    void undefinedVariableMentionsName() {
        LispUndefinedVariable e = new LispUndefinedVariable("foo");
        assertTrue(e.getMessage().contains("foo"));
    }

    @Test
    void allAreLispException() {
        assertInstanceOf(LispException.class, new LispTypeException("bad type"));
        assertInstanceOf(LispException.class, new LispArityError("bad arity"));
    }
}