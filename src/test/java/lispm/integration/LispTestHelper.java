package lispm.integration;

import lispm.analyzer.Analyzer;
import lispm.analyzer.ir.IrNode;
import lispm.compiler.Compiler;
import lispm.env.Environment;
import lispm.loader.LispClassLoader;
import lispm.macros.SyntaxRules;
import lispm.reader.Parser;
import lispm.reader.Tokenizer;
import lispm.repl.Prelude;
import lispm.repl.ReadPrimitive;
import lispm.runtime.LispValue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Вспомогательный класс для интеграционных тестов:
 * выполнить строку на Lisp → получить результат или исключение.
 *
 * Каждый экземпляр держит своё Environment (с примитивами) и свой ClassLoader,
 * так что определения из одного теста не утекают в другой.
 */
public final class LispTestHelper {

    private final Environment env;
    private final LispClassLoader loader;
    private final Map<String, SyntaxRules> macroTable = new HashMap<>();

    public LispTestHelper() {
        this(null);
    }

    public LispTestHelper(java.io.File dumpDir) {
        this.env = Environment.withPrimitives();
        this.loader = new LispClassLoader(dumpDir != null ? dumpDir.toPath() : null);
        Prelude.load(env, macroTable, loader);
        env.define("read", ReadPrimitive.create());
    }

    /** Выполнить строку (возможно, несколько форм) и вернуть результат последней. */
    public Object eval(String source) {
        try {
            List<LispValue> forms = new Parser(new Tokenizer(source).tokenize()).parseAll();
            Object last = null;
            for (LispValue form : forms) {
                last = evalForm(form);
            }
            return last;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /** Выполнить строку, ожидая исключение. Возвращает выброшенное. */
    public Throwable evalExpectingError(String source) {
        try {
            eval(source);
        } catch (Throwable t) {
            return unwrap(t);
        }
        throw new AssertionError("Ожидалось исключение, но его не было: " + source);
    }

    private Object evalForm(LispValue form) throws Exception {
        IrNode ir = new Analyzer(macroTable).analyze(form);
        Compiler.CompiledProgram prog = Compiler.compile(ir);
        Class<?> main = null;
        for (Compiler.ClassBytes cb : prog.classes()) {
            Class<?> c = loader.define(cb.dotName(), cb.bytes());
            if (cb.dotName().equals(prog.mainClassName())) {
                main = c;
            }
        }
        Method m = main.getMethod("eval", Environment.class);
        try {
            return m.invoke(null, env);
        } catch (InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    private static Throwable unwrap(Throwable t) {
        if (t instanceof InvocationTargetException ite && ite.getCause() != null) {
            return ite.getCause();
        }
        return t;
    }

    /** Доступ к окружению (для проверок вроде env.lookup). */
    public Environment environment() {
        return env;
    }
}