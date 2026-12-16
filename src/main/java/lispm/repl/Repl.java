package lispm.repl;

import lispm.analyzer.Analyzer;
import lispm.analyzer.ir.IrNode;
import lispm.compiler.Compiler;
import lispm.env.Environment;
import lispm.loader.LispClassLoader;
import lispm.macros.SyntaxRules;
import lispm.reader.Parser;
import lispm.reader.Tokenizer;
import lispm.runtime.LispValue;
import lispm.runtime.error.LispException;

import java.io.BufferedReader;
import java.lang.reflect.InvocationTargetException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * REPL: цикл read → analyze → compile → load → invoke → print.
 * Ошибки компиляции и выполнения перехватываются, печатаются, цикл продолжается.
 * Поддерживает многострочный ввод (по балансу скобок).
 */
public final class Repl {

    private final Environment env;
    private final LispClassLoader loader;
    private final PrintStream out;
    private final Map<String, SyntaxRules> macroTable = new HashMap<>();

    public Repl() {
        this(Environment.withPrimitives(),
                new LispClassLoader(),
                System.out);
    }

    public Repl(Environment env, LispClassLoader loader, PrintStream out) {
        this.env = env;
        this.loader = loader;
        this.out = out;
        Prelude.load(env, macroTable, loader);
        env.define("read", ReadPrimitive.create());
    }

    /** Запустить цикл на стандартном вводе. */
    public void run() {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        out.println("Lisp REPL. Введите выражение (пустая строка — выход).");
        StringBuilder buffer = new StringBuilder();
        while (true) {
            out.print(buffer.length() == 0 ? "> " : "… ");
            out.flush();
            String line;
            try {
                line = in.readLine();
            } catch (IOException e) {
                out.println("Ошибка ввода: " + e.getMessage());
                return;
            }
            if (line == null) {
                return;
            }
            if (buffer.length() == 0 && line.isBlank()) {
                return;
            }
            buffer.append(line).append('\n');
            if (isBalanced(buffer.toString())) {
                String source = buffer.toString();
                buffer.setLength(0);
                try {
                    List<LispValue> forms = new Parser(new Tokenizer(source).tokenize()).parseAll();
                    for (LispValue form : forms) {
                        out.println(evalForm(form));
                    }
                } catch (LispException e) {
                    out.println("Lisp error: " + e.getMessage());
                } catch (Exception e) {
                    out.println("Error: " + unwrap(e).getMessage());
                }
            }
        }
    }

    /** Выполнить весь текст (как файл): все формы подряд. */
    public void runSource(String source) {
        List<LispValue> forms = new Parser(new Tokenizer(source).tokenize()).parseAll();
        for (LispValue form : forms) {
            try {
                evalForm(form);
            } catch (LispException e) {
                out.println("Lisp error: " + e.getMessage());
            } catch (Exception e) {
                out.println("Error: " + unwrap(e).getMessage());
            }
        }
    }

    /** Выполнить одну строку и вернуть результат. */
    public Object evalLine(String line) throws Exception {
        List<LispValue> forms = new Parser(new Tokenizer(line).tokenize()).parseAll();
        Object last = null;
        for (LispValue form : forms) {
            last = evalForm(form);
        }
        return last;
    }

    /** Выполнить одну форму. */
    public Object evalForm(LispValue form) throws Exception {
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
        return m.invoke(null, env);
    }

    /** Распаковать InvocationTargetException, чтобы получить сообщение реальной ошибки. */
    private static Throwable unwrap(Throwable t) {
        if (t instanceof InvocationTargetException ite && ite.getCause() != null) {
            return ite.getCause();
        }
        return t;
    }

    /** Сбалансированы ли скобки (и закрыты ли строки). */
    private static boolean isBalanced(String s) {
        int depth = 0;
        boolean inString = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inString) {
                if (c == '\\') { i++; continue; }
                if (c == '"') inString = false;
            } else {
                if (c == '"') inString = true;
                else if (c == '(') depth++;
                else if (c == ')') depth--;
                else if (c == ';') {
                    while (i < s.length() && s.charAt(i) != '\n') i++;
                }
            }
        }
        return depth <= 0 && !inString;
    }
}