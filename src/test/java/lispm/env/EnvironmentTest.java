package lispm.env;

import lispm.runtime.LispFunction;
import lispm.runtime.LispInteger;
import lispm.runtime.error.LispUndefinedVariable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnvironmentTest {

    @Test
    void defineLookupSet() {
        Environment env = new Environment();
        env.define("x", new LispInteger(10));
        assertEquals(new LispInteger(10), env.lookup("x"));
        env.set("x", new LispInteger(20));
        assertEquals(new LispInteger(20), env.lookup("x"));
    }

    @Test
    void lookupUndefinedThrows() {
        Environment env = new Environment();
        assertThrows(LispUndefinedVariable.class, () -> env.lookup("nope"));
    }

    @Test
    void setUndefinedThrows() {
        Environment env = new Environment();
        assertThrows(LispUndefinedVariable.class, () -> env.set("nope", new LispInteger(1)));
    }

    @Test
    void withPrimitivesRegistersArithmetic() {
        Environment env = Environment.withPrimitives();
        LispFunction plus = (LispFunction) env.lookup("+");
        assertEquals(new LispInteger(3), plus.invoke(new Object[]{new LispInteger(1), new LispInteger(2)}));
    }

    @Test
    void withPrimitivesRegistersListOps() {
        Environment env = Environment.withPrimitives();
        assertInstanceOf(LispFunction.class, env.lookup("cons"));
        assertInstanceOf(LispFunction.class, env.lookup("car"));
        assertInstanceOf(LispFunction.class, env.lookup("display"));
    }
}