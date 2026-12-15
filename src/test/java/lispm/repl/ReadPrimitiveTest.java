package lispm.repl;

import lispm.runtime.InputSource;
import lispm.runtime.LispInteger;
import lispm.runtime.LispSymbol;
import lispm.runtime.error.LispError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.*;

class ReadPrimitiveTest {

    @AfterEach
    void resetInput() {
        InputSource.reset();
    }

    private void feed(String input) {
        InputSource.setReader(new BufferedReader(new StringReader(input)));
    }

    @Test
    void readInteger() {
        feed("42\n");
        Object result = ReadPrimitive.create().invoke(new Object[0]);
        assertEquals(new LispInteger(42), result);
    }

    @Test
    void readSymbol() {
        feed("foo\n");
        Object result = ReadPrimitive.create().invoke(new Object[0]);
        assertEquals(new LispSymbol("foo"), result);
    }

    @Test
    void readList() {
        feed("(1 2 3)\n");
        Object result = ReadPrimitive.create().invoke(new Object[0]);
        assertNotNull(result);
        // это Cons, а не вычисленный результат
        assertInstanceOf(lispm.runtime.Cons.class, result);
    }

    @Test
    void readAtEofThrows() {
        feed("");
        assertThrows(LispError.class, () -> ReadPrimitive.create().invoke(new Object[0]));
    }
}