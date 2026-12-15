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

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Загрузка библиотеки prelude.scm из classpath.
 * Каждое top-level выражение проходит тот же конвейер
 * analyze → compile → load → invoke, что и пользовательский ввод.
 */
public final class Prelude {

    private static final String RESOURCE = "/prelude.scm";

    private Prelude() {
    }

    /** Загрузить prelude.scm в данное окружение (с данной таблицей макросов). */
    public static void load(Environment env, Map<String, SyntaxRules> macroTable,
                            LispClassLoader loader) {
        String source = readResource();
        List<LispValue> forms = new Parser(new Tokenizer(source).tokenize()).parseAll();
        for (LispValue form : forms) {
            try {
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
                m.invoke(null, env);
            } catch (Exception e) {
                throw new RuntimeException("Ошибка загрузки prelude.scm: " + e.getMessage(), e);
            }
        }
    }

    private static String readResource() {
        try (InputStream in = Prelude.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Ресурс не найден: " + RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Не удалось прочитать " + RESOURCE, e);
        }
    }
}