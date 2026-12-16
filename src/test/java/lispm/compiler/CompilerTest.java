package lispm.compiler;

import lispm.analyzer.Analyzer;
import lispm.analyzer.ir.IrNode;
import lispm.env.Environment;
import lispm.loader.LispClassLoader;
import lispm.reader.Parser;
import lispm.reader.Tokenizer;
import lispm.runtime.LispInteger;
import lispm.runtime.LispString;
import lispm.runtime.LispValue;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class CompilerTest {

    private final LispClassLoader loader = new LispClassLoader();
    private final Environment env = Environment.withPrimitives();

    /** Загрузить все классы из CompiledProgram; вернуть главный. */
    private Class<?> load(Compiler.CompiledProgram prog) {
        Class<?> main = null;
        for (Compiler.ClassBytes cb : prog.classes()) {
            Class<?> c = loader.define(cb.dotName(), cb.bytes());
            if (cb.dotName().equals(prog.mainClassName())) {
                main = c;
            }
        }
        return main;
    }

    /** Скомпилировать и выполнить выражение в данном окружении. */
    private Object eval(String src, Environment localEnv) throws Exception {
        LispValue form = new Parser(new Tokenizer(src).tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir,
                "lispm/gen/Test" + System.nanoTime());
        Class<?> cls = load(prog);
        Method m = cls.getMethod("eval", Environment.class);
        return m.invoke(null, localEnv);
    }

    @Test
    void constInteger() throws Exception {
        assertEquals(new LispInteger(42), eval("42", env));
    }

    @Test
    void ifTrueBranch() throws Exception {
        assertEquals(new LispInteger(2), eval("(if 1 2 3)", env));
    }

    @Test
    void ifFalseBranch() throws Exception {
        assertEquals(new LispInteger(2), eval("(if () 2 3)", env));
    }

    @Test
    void callPlus() throws Exception {
        assertEquals(new LispInteger(3), eval("(+ 1 2)", env));
    }

    @Test
    void callNested() throws Exception {
        assertEquals(new LispInteger(6), eval("(+ 1 (+ 2 3))", env));
    }

    @Test
    void defineVariableThenLookup() throws Exception {
        Environment localEnv = Environment.withPrimitives();
        assertEquals(new LispInteger(42), eval("(define x 42)", localEnv));
        assertEquals(new LispInteger(42), localEnv.lookup("x"));
    }

    @Test
    void defineFunctionThenLookup() throws Exception {
        Environment localEnv = Environment.withPrimitives();
        eval("(define (f x) x)", localEnv);
        assertTrue(localEnv.isDefined("f"), "f должен быть в env");
    }

    @Test
    void lambdaSimple() throws Exception {
        assertEquals(new LispInteger(42), eval("((lambda (x) (+ x 1)) 41)", env));
    }

    @Test
    void lambdaWithRest() throws Exception {
        assertEquals(new LispInteger(1), eval("((lambda (x . rest) x) 1 2 3)", env));
    }

    @Test
    void letSimple() throws Exception {
        assertEquals(new LispInteger(1), eval("(let ((x 1)) x)", env));
    }

    @Test
    void letTwoBindings() throws Exception {
        assertEquals(new LispInteger(3), eval("(let ((x 1) (y 2)) (+ x y))", env));
    }

    @Test
    void setGlobal() throws Exception {
        Environment localEnv = Environment.withPrimitives();
        Object result = eval("(begin (define x 1) (set! x 42))", localEnv);
        assertEquals(new LispInteger(42), result);
        assertEquals(new LispInteger(42), localEnv.lookup("x"));
    }

    @Test
    void setLocal() throws Exception {
        assertEquals(new LispInteger(42), eval("(let ((x 1)) (set! x 42) x)", env));
    }

    @Test
    void tailCallLoop() throws Exception {
        Environment localEnv = Environment.withPrimitives();
        eval("(define (loop n) (if (= n 0) 0 (loop (- n 1))))", localEnv);
        assertTrue(localEnv.isDefined("loop"), "loop должен быть определён");
        Object result = eval("(loop 100000)", localEnv);
        assertEquals(new LispInteger(0), result);
    }

    @Test
    void javapOnDumpedClass(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp) throws Exception {
        // компилируем (+ 1 2) и дампим
        LispValue form = new Parser(new Tokenizer("(+ 1 2)").tokenize()).parseAll().get(0);
        IrNode ir = new Analyzer().analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir, "lispm/gen/JavapTest");
        for (Compiler.ClassBytes cb : prog.classes()) {
            java.nio.file.Path file = tmp.resolve(cb.dotName().replace('.', '/') + ".class");
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.write(file, cb.bytes());
        }
        // запускаем javap -c на главном классе
        Process p = new ProcessBuilder("javap", "-c",
                "-cp", tmp.toString(), prog.mainClassName())
                .redirectErrorStream(true)
                .start();
        String output = new String(p.getInputStream().readAllBytes());
        int exit = p.waitFor();
        assertEquals(0, exit, "javap упал: " + output);
        assertTrue(output.contains("eval"), "javap должен показать метод eval:\n" + output);
    }

    @Test
    void javaCall() throws Exception {
        // Создаём StringBuilder и вызываем append через java-call
        Environment localEnv = Environment.withPrimitives();
        Object result = eval("(java-call (java-new \"java.lang.StringBuilder\") \"append\" \"hello\")", localEnv);
        // append возвращает StringBuilder, который мы приводим к строке
        assertTrue(result instanceof java.lang.StringBuilder);
    }
}