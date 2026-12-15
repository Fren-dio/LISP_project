package lispm.repl;

import lispm.reader.Parser;
import lispm.reader.Tokenizer;
import lispm.runtime.InputSource;
import lispm.runtime.LispFunction;
import lispm.runtime.LispNil;
import lispm.runtime.LispValue;
import lispm.runtime.Primitive;
import lispm.runtime.error.LispError;

/**
 * Примитив read: читает одно S-выражение из stdin (datum, не вычисляя).
 * Регистрируется в Repl/LispTestHelper, а не в Primitives, чтобы не было
 * циклической зависимости runtime → reader.
 */
public final class ReadPrimitive {

    private ReadPrimitive() {
    }

    public static LispFunction create() {
        return new Primitive("read", 0, args -> {
            String line = InputSource.readLine();
            if (line == null) {
                throw new LispError("read: конец ввода", LispNil.INSTANCE);
            }
            var forms = new Parser(new Tokenizer(line).tokenize()).parseAll();
            if (forms.isEmpty()) {
                throw new LispError("read: пустой ввод", LispNil.INSTANCE);
            }
            return forms.get(0);
        });
    }
}