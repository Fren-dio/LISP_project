package lispm.runtime;

import lispm.runtime.error.LispArityError;
import lispm.runtime.error.LispTypeException;
import org.junit.jupiter.api.Test;
import lispm.runtime.error.LispError;
import lispm.runtime.error.LispRaise;
import lispm.runtime.error.JavaException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PrimitivesTest {

    private final Map<String, LispFunction> P = Primitives.all();

    private Object call(String name, Object... args) {
        return P.get(name).invoke(args);
    }

    private static LispInteger i(long n) { return new LispInteger(n); }

    @Test
    void consCarCdr() {
        Object pair = call("cons", i(1), i(2));
        assertEquals(i(1), call("car", pair));
        assertEquals(i(2), call("cdr", pair));
    }

    @Test
    void carOnNonPairThrows() {
        assertThrows(LispTypeException.class, () -> call("car", i(5)));
    }

    @Test
    void arithmetic() {
        assertEquals(i(6), call("+", i(1), i(2), i(3)));
        assertEquals(i(0), call("+"));
        assertEquals(i(-1), call("-", i(1)));
        assertEquals(i(1), call("-", i(3), i(2)));
        assertEquals(i(24), call("*", i(2), i(3), i(4)));
        assertEquals(i(2), call("/", i(8), i(4)));
    }

    @Test
    void divisionByZeroThrows() {
        assertThrows(LispTypeException.class, () -> call("/", i(1), i(0)));
    }

    @Test
    void arithmeticOnNonIntegerThrows() {
        assertThrows(LispTypeException.class, () -> call("+", i(1), new LispString("a")));
    }

    @Test
    void comparisons() {
        assertEquals(LispBoolean.TRUE, call("=", i(3), i(3)));
        assertEquals(LispBoolean.FALSE, call("=", i(3), i(4)));
        assertEquals(LispBoolean.TRUE, call("<", i(2), i(3)));
        assertEquals(LispBoolean.TRUE, call(">", i(3), i(2)));
    }

    @Test
    void predicates() {
        assertEquals(LispBoolean.TRUE, call("null?", LispNil.INSTANCE));
        assertEquals(LispBoolean.FALSE, call("null?", i(1)));
        assertEquals(LispBoolean.TRUE, call("pair?", new Cons(i(1), i(2))));
        assertEquals(LispBoolean.FALSE, call("pair?", i(1)));
        assertEquals(LispBoolean.TRUE, call("not", LispBoolean.FALSE));
        assertEquals(LispBoolean.FALSE, call("not", LispBoolean.TRUE));
        // в Scheme всё, кроме #f, — истина
        assertEquals(LispBoolean.FALSE, call("not", i(0)));
    }

    @Test
    void eq() {
        assertEquals(LispBoolean.TRUE, call("eq?", i(1), i(1)));
        assertEquals(LispBoolean.FALSE, call("eq?", i(1), i(2)));
        assertEquals(LispBoolean.TRUE, call("eq?", new LispSymbol("a"), new LispSymbol("a")));
    }

    @Test
    void arityError() {
        assertThrows(LispArityError.class, () -> call("car"));            // 0 аргументов
        assertThrows(LispArityError.class, () -> call("car", i(1), i(2))); // 2 аргумента
    }

    @Test
    void displayAndNewlineDoNotThrow() {
        assertDoesNotThrow(() -> call("display", new LispString("hi")));
        assertDoesNotThrow(() -> call("newline"));
    }

    @Test
    void errorThrowsLispError() {
        LispError e = assertThrows(LispError.class, () -> call("error", new LispString("boom")));
        assertTrue(e.getMessage().contains("boom"));
        assertEquals(new LispString("boom"), e.value());
    }

    @Test
    void raiseThrowsLispRaise() {
        LispRaise e = assertThrows(LispRaise.class, () -> call("raise", i(42)));
        assertEquals(i(42), e.value());
    }

    @Test
    void javaExceptionIsWrapped() {
        // car от числа бросает LispTypeException (это LispException) — не оборачивается
        assertThrows(LispTypeException.class, () -> call("car", i(5)));
        // А вот если примитив бросает NPE/ArithmeticException — обернётся в JavaException.
        // Проверим на делении на ноль: у нас там LispTypeException, так что
        // проверим JavaException напрямую через примитив, который бросает Java-ошибку.
        Primitive boom = new Primitive("boom", 0, args -> { throw new IllegalStateException("java boom"); });
        JavaException e = assertThrows(JavaException.class, () -> boom.invoke(new Object[0]));
        assertTrue(e.getMessage().contains("java boom"));
        assertInstanceOf(IllegalStateException.class, e.cause());
    }
}