package lispm.runtime;

import lispm.runtime.error.LispError;
import lispm.runtime.error.LispRaise;
import lispm.runtime.error.LispTypeException;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Реестр примитивов. Каждый примитив — Primitive с именем, арностью и обработчиком.
 */
public final class Primitives {

    private Primitives() {
    }

    /** Создать таблицу всех примитивов: имя → функция. */
    public static Map<String, LispFunction> all() {
        Map<String, LispFunction> m = new HashMap<>();
        registerListPrimitives(m);
        registerArithmetic(m);
        registerComparisons(m);
        registerPredicates(m);
        registerIO(m);
        registerExceptions(m);
        return m;
    }

    // ---- списки ----

    private static void registerListPrimitives(Map<String, LispFunction> m) {
        m.put("cons", new Primitive("cons", 2, args ->
                new Cons((LispValue) args[0], (LispValue) args[1])));

        m.put("car", new Primitive("car", 1, args -> {
            LispValue v = (LispValue) args[0];
            if (!(v instanceof Cons c)) {
                throw new LispTypeException("car: ожидалась пара, получено " + v);
            }
            return c.car();
        }));

        m.put("cdr", new Primitive("cdr", 1, args -> {
            LispValue v = (LispValue) args[0];
            if (!(v instanceof Cons c)) {
                throw new LispTypeException("cdr: ожидалась пара, получено " + v);
            }
            return c.cdr();
        }));
    }

    // ---- арифметика ----

    private static void registerArithmetic(Map<String, LispFunction> m) {
        m.put("+", new Primitive("+", -1, args -> {
            long sum = 0;
            for (Object a : args) sum += asInt(a, "+");
            return new LispInteger(sum);
        }));

        m.put("-", new Primitive("-", -1, args -> {
            if (args.length == 0) throw new LispTypeException("-: нужно хотя бы один аргумент");
            long result = asInt(args[0], "-");
            if (args.length == 1) return new LispInteger(-result);
            for (int i = 1; i < args.length; i++) result -= asInt(args[i], "-");
            return new LispInteger(result);
        }));

        m.put("*", new Primitive("*", -1, args -> {
            long product = 1;
            for (Object a : args) product *= asInt(a, "*");
            return new LispInteger(product);
        }));

        m.put("/", new Primitive("/", -1, args -> {
            if (args.length == 0) throw new LispTypeException("/: нужно хотя бы один аргумент");
            long result = asInt(args[0], "/");
            if (args.length == 1) return new LispInteger(result);
            for (int i = 1; i < args.length; i++) {
                long d = asInt(args[i], "/");
                if (d == 0) throw new LispTypeException("/: деление на ноль");
                result /= d;
            }
            return new LispInteger(result);
        }));
    }

    // ---- сравнения ----

    private static void registerComparisons(Map<String, LispFunction> m) {
        m.put("=", new Primitive("=", 2, args ->
                LispBoolean.of(asInt(args[0], "=") == asInt(args[1], "="))));
        m.put("<", new Primitive("<", 2, args ->
                LispBoolean.of(asInt(args[0], "<") < asInt(args[1], "<"))));
        m.put(">", new Primitive(">", 2, args ->
                LispBoolean.of(asInt(args[0], ">") > asInt(args[1], ">"))));
    }

    // ---- предикаты ----

    private static void registerPredicates(Map<String, LispFunction> m) {
        m.put("eq?", new Primitive("eq?", 2, args -> {
            Object a = args[0], b = args[1];
            if (a instanceof LispInteger ia && b instanceof LispInteger ib)
                return LispBoolean.of(ia.value() == ib.value());
            if (a instanceof LispSymbol sa && b instanceof LispSymbol sb)
                return LispBoolean.of(sa.name().equals(sb.name()));
            if (a instanceof LispBoolean ba && b instanceof LispBoolean bb)
                return LispBoolean.of(ba.value() == bb.value());
            return LispBoolean.of(a == b);
        }));

        m.put("null?", new Primitive("null?", 1, args ->
                LispBoolean.of(args[0] == LispNil.INSTANCE)));

        m.put("pair?", new Primitive("pair?", 1, args ->
                LispBoolean.of(args[0] instanceof Cons)));

        m.put("not", new Primitive("not", 1, args ->
                LispBoolean.of(args[0] == LispBoolean.FALSE)));
    }

    // ---- вывод ----

    private static void registerIO(Map<String, LispFunction> m) {
        m.put("display", new Primitive("display", 1, args -> {
            Object v = args[0];
            if (v instanceof LispString s) {
                System.out.print(s.value());
            } else {
                System.out.print(v);
            }
            return LispBoolean.TRUE;
        }));

        m.put("newline", new Primitive("newline", 0, args -> {
            System.out.println();
            return LispBoolean.TRUE;
        }));
    }

    // ---- исключения ----

    private static void registerExceptions(Map<String, LispFunction> m) {
        // (error "сообщение") — ошибка с сообщением
        m.put("error", new Primitive("error", 1, args -> {
            Object msg = args[0];
            String text = (msg instanceof LispString s) ? s.value() : String.valueOf(msg);
            throw new LispError(text, msg);
        }));

        // (raise obj) — бросить произвольный объект
        m.put("raise", new Primitive("raise", 1, args -> {
            throw new LispRaise(args[0]);
        }));
    }

    // ---- вспомогательное ----

    private static long asInt(Object o, String who) {
        if (o instanceof LispInteger i) return i.value();
        throw new LispTypeException(who + ": ожидалось целое, получено " + o);
    }
}