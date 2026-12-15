package lispm.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ValuesTest {

    @Test
    void integerValueAndEquality() {
        assertEquals(42, new LispInteger(42).value());
        assertEquals(new LispInteger(42), new LispInteger(42));
        assertNotEquals(new LispInteger(1), new LispInteger(2));
        assertEquals("42", new LispInteger(42).toString());
    }

    @Test
    void stringValueAndEquality() {
        assertEquals("hi", new LispString("hi").value());
        assertEquals(new LispString("hi"), new LispString("hi"));
        assertEquals("\"hi\"", new LispString("hi").toString());
    }

    @Test
    void booleansAreSingletons() {
        assertSame(LispBoolean.TRUE, LispBoolean.of(true));
        assertSame(LispBoolean.FALSE, LispBoolean.of(false));
        assertEquals("#t", LispBoolean.TRUE.toString());
        assertEquals("#f", LispBoolean.FALSE.toString());
    }

    @Test
    void symbolEqualityByName() {
        assertEquals(new LispSymbol("foo"), new LispSymbol("foo"));
        assertNotEquals(new LispSymbol("foo"), new LispSymbol("bar"));
        assertEquals("foo", new LispSymbol("foo").toString());
    }

    @Test
    void nilIsSingleton() {
        assertSame(LispNil.INSTANCE, LispNil.INSTANCE);
        assertEquals("()", LispNil.INSTANCE.toString());
    }

    @Test
    void consCarCdr() {
        Cons c = new Cons(new LispInteger(1), new LispInteger(2));
        assertEquals(new LispInteger(1), c.car());
        assertEquals(new LispInteger(2), c.cdr());
    }

    @Test
    void listToString() {
        // (1 2 3)
        Cons list = new Cons(new LispInteger(1),
                new Cons(new LispInteger(2),
                        new Cons(new LispInteger(3), LispNil.INSTANCE)));
        assertEquals("(1 2 3)", list.toString());
    }

    @Test
    void improperListToString() {
        // (1 . 2)
        Cons pair = new Cons(new LispInteger(1), new LispInteger(2));
        assertEquals("(1 . 2)", pair.toString());
    }

    @Test
    void cellHoldsAndMutatesValue() {
        Cell c = new Cell(new LispInteger(1));
        assertEquals(new LispInteger(1), c.value());
        c.setValue(new LispInteger(2));
        assertEquals(new LispInteger(2), c.value());
    }
}