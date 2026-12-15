package lispm.compiler;

import lispm.analyzer.Analyzer;
import lispm.analyzer.ir.IrNode;
import lispm.env.Environment;
import lispm.loader.LispClassLoader;
import lispm.reader.Parser;
import lispm.reader.Tokenizer;
import lispm.runtime.LispInteger;
import lispm.runtime.LispValue;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class CompilerTest {

    private final LispClassLoader loader = new LispClassLoader();
    private final Environment env = Environment.withPrimitives();

    /**
     * Скомпилировать и выполнить выражение.
     * Имя класса — уникальное (по счётчику), чтобы тесты не конфликтовали.
     */
    private Object eval(String src, String simpleName) throws Exception {
        LispValue form = new Parser(new Tokenizer(src).tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        String internal = "lispm/gen/" + simpleName;
        String binary = "lispm.gen." + simpleName;
        byte[] bytes = Compiler.compile(ir, internal);
        Class<?> cls = loader.define(binary, bytes);
        Method m = cls.getMethod("eval", Environment.class);
        return m.invoke(null, env);
    }

    @Test
    void constInteger() throws Exception {
        assertEquals(new LispInteger(42), eval("42", "TestConst"));
    }

    @Test
    void ifTrueBranch() throws Exception {
        assertEquals(new LispInteger(2), eval("(if 1 2 3)", "TestIf1"));
    }

    @Test
    void ifNilIsTruthy() throws Exception {
        // в Scheme только #f — ложь; () — истина
        assertEquals(new LispInteger(2), eval("(if () 2 3)", "TestIf2"));
    }

    @Test
    void ifWithoutElseReturnsNil() throws Exception {
        // (if 1 2) → 2; (if () 2) → 2
        assertEquals(new LispInteger(2), eval("(if () 2)", "TestIf3"));
    }

    @Test
    void beginReturnsLast() throws Exception {
        assertEquals(new LispInteger(3), eval("(begin 1 2 3)", "TestBegin"));
    }

    @Test
    void callPlus() throws Exception {
        // (+ 1 2) — "+" зарегистрирован в env.withPrimitives()
        LispValue form = new Parser(new Tokenizer("(+ 1 2)").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        byte[] bytes = Compiler.compile(ir, "lispm/gen/TestCallPlus");
        Class<?> cls = loader.define("lispm.gen.TestCallPlus", bytes);
        Method m = cls.getMethod("eval", Environment.class);
        assertEquals(new LispInteger(3), m.invoke(null, env));
    }

    @Test
    void callNested() throws Exception {
        // (+ 1 (+ 2 3)) → 6
        LispValue form = new Parser(new Tokenizer("(+ 1 (+ 2 3))").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        byte[] bytes = Compiler.compile(ir, "lispm/gen/TestCallNested");
        Class<?> cls = loader.define("lispm.gen.TestCallNested", bytes);
        Method m = cls.getMethod("eval", Environment.class);
        assertEquals(new LispInteger(6), m.invoke(null, env));
    }

    @Test
    void defineVariableThenLookup() throws Exception {
        // (define x 42) — потом в том же env проверим, что x есть
        Environment localEnv = Environment.withPrimitives();
        LispValue form = new Parser(new Tokenizer("(define x 42)").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        byte[] bytes = Compiler.compile(ir, "lispm/gen/TestDefine");
        Class<?> cls = loader.define("lispm.gen.TestDefine", bytes);
        Method m = cls.getMethod("eval", Environment.class);
        Object result = m.invoke(null, localEnv);
        assertEquals(new LispInteger(42), result);
        assertEquals(new LispInteger(42), localEnv.lookup("x"));
    }
}