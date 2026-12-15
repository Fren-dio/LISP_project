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

    /** Полный конвейер: текст → parse → analyze → compile → load → eval. */
    private Object eval(String src) throws Exception {
        LispValue form = new Parser(new Tokenizer(src).tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir);
        Class<?> main = load(prog);
        Method m = main.getMethod("eval", Environment.class);
        return m.invoke(null, env);
    }

    private Class<?> load(Compiler.CompiledProgram prog) {
        Class<?> main = null;
        for (Compiler.ClassBytes cb : prog.classes()) {
            Class<?> c = loader.define(cb.dotName(), cb.bytes());
            if (cb.dotName().equals(prog.mainClassName())) {
                main = c;
            }
        }
        assertNotNull(main, "главный класс не найден среди " + prog.classes().size());
        return main;
    }

    @Test
    void constInteger() throws Exception {
        assertEquals(new LispInteger(42), eval("42"));
    }

    @Test
    void constString() throws Exception {
        Object r = eval("\"hi\"");
        assertEquals("hi", r.toString().replace("\"", ""));
    }

    @Test
    void quote() throws Exception {
        Object r = eval("(quote (1 2 3))");
        assertNotNull(r);
        assertEquals("(1 2 3)", r.toString());
    }

    @Test
    void ifTrueBranch() throws Exception {
        assertEquals(new LispInteger(2), eval("(if 1 2 3)"));
    }

    @Test
    void ifFalseBranch() throws Exception {
        // () — это не #f, истина в Scheme → ветка then
        assertEquals(new LispInteger(2), eval("(if () 2 3)"));
    }

    @Test
    void ifWithoutElse() throws Exception {
        // (if 1 2) — ветка then
        assertEquals(new LispInteger(2), eval("(if 1 2)"));
    }

    @Test
    void beginReturnsLast() throws Exception {
        assertEquals(new LispInteger(3), eval("(begin 1 2 3)"));
    }

    @Test
    void callPlus() throws Exception {
        assertEquals(new LispInteger(3), eval("(+ 1 2)"));
    }

    @Test
    void callNested() throws Exception {
        assertEquals(new LispInteger(6), eval("(+ 1 (+ 2 3))"));
    }

    @Test
    void callDisplay() throws Exception {
        // display возвращает #t (заглушка), главное — не падает
        assertDoesNotThrow(() -> eval("(display 42)"));
    }

    @Test
    void defineVariableThenLookup() throws Exception {
        Environment localEnv = Environment.withPrimitives();
        LispValue form = new Parser(new Tokenizer("(define x 42)").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir);
        Class<?> main = load(prog);
        Method m = main.getMethod("eval", Environment.class);
        Object result = m.invoke(null, localEnv);
        assertEquals(new LispInteger(42), result);
        assertEquals(new LispInteger(42), localEnv.lookup("x"));
    }

    @Test
    void lambdaSimpleCall() throws Exception {
        // ((lambda (x) (+ x 1)) 41) → 42
        assertEquals(new LispInteger(42), eval("((lambda (x) (+ x 1)) 41)"));
    }

    @Test
    void lambdaTwoParams() throws Exception {
        // ((lambda (x y) (+ x y)) 20 22) → 42
        assertEquals(new LispInteger(42), eval("((lambda (x y) (+ x y)) 20 22)"));
    }

    @Test
    void lambdaWithRest() throws Exception {
        // ((lambda (x . rest) x) 1 2 3) → 1
        assertEquals(new LispInteger(1), eval("((lambda (x . rest) x) 1 2 3)"));
    }

    @Test
    void defineFunctionThenCall() throws Exception {
        // (define (f x) (+ x 1)) затем (f 41) — но каждый eval компилирует
        // отдельный класс, поэтому определяем и вызываем в одном выражении:
        // (begin (define (f x) (+ x 1)) (f 41)) → 42
        assertEquals(new LispInteger(42),
                eval("(begin (define (f x) (+ x 1)) (f 41))"));
    }

    @Test
    void lambdaArityError() throws Exception {
        // ((lambda (x y) (+ x y)) 1) — мало аргументов → LispArityError
        Exception e = assertThrows(Exception.class,
                () -> eval("((lambda (x y) (+ x y)) 1)"));
        // InvocationTargetException оборачивает LispArityError
        Throwable cause = e.getCause() != null ? e.getCause() : e;
        assertTrue(cause.getClass().getSimpleName().contains("Arity")
                        || cause.getMessage().contains("аргумент"),
                "ожидалась ошибка арности, получено: " + cause);
    }

    @Test
    void letSimple() throws Exception {
        LispValue form = new Parser(new Tokenizer("(let ((x 1)) x)").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir, "lispm/gen/TestLet");
        Class<?> cls = load(prog);
        Method m = cls.getMethod("eval", Environment.class);
        assertEquals(new LispInteger(1), m.invoke(null, env));
    }

    @Test
    void letTwoBindings() throws Exception {
        LispValue form = new Parser(new Tokenizer("(let ((x 1) (y 2)) (+ x y))").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir, "lispm/gen/TestLet2");
        Class<?> cls = load(prog);
        Method m = cls.getMethod("eval", Environment.class);
        assertEquals(new LispInteger(3), m.invoke(null, env));
    }

    @Test
    void setGlobal() throws Exception {
        // (begin (define x 1) (set! x 42)) → 42, и x = 42 в env
        Environment localEnv = Environment.withPrimitives();
        LispValue form = new Parser(new Tokenizer("(begin (define x 1) (set! x 42))").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir, "lispm/gen/TestSetGlobal");
        Class<?> cls = load(prog);
        Method m = cls.getMethod("eval", Environment.class);
        Object result = m.invoke(null, localEnv);
        assertEquals(new LispInteger(42), result);
        assertEquals(new LispInteger(42), localEnv.lookup("x"));
    }

    @Test
    void setLocal() throws Exception {
        // (let ((x 1)) (set! x 42) x) → 42
        LispValue form = new Parser(new Tokenizer("(let ((x 1)) (set! x 42) x)").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir, "lispm/gen/TestSetLocal");
        Class<?> cls = load(prog);
        Method m = cls.getMethod("eval", Environment.class);
        assertEquals(new LispInteger(42), m.invoke(null, env));
    }
}