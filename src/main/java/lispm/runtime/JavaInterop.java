package lispm.runtime;

import lispm.runtime.error.JavaException;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Доступ к JVM через рефлексию:
 * java-static — вызов статического метода класса,
 * java-new — создание экземпляра класса.
 *
 * Подбор метода/конструктора — по числу аргументов и совместимости типов.
 */
public final class JavaInterop {

    private JavaInterop() {
    }

    public static Object invokeStatic(String className, String methodName, Object... args) {
        try {
            Class<?> cls = Class.forName(className);
            Method m = findMethod(cls, methodName, args);
            return m.invoke(null, args);
        } catch (Exception e) {
            throw new JavaException(e);
        }
    }

    public static Object newInstance(String className, Object... args) {
        try {
            Class<?> cls = Class.forName(className);
            Constructor<?> c = findConstructor(cls, args);
            return c.newInstance(args);
        } catch (Exception e) {
            throw new JavaException(e);
        }
    }

    public static Object invokeInstance(Object instance, String methodName, Object... args) {
        try {
            Class<?> cls = instance.getClass();
            Method m = findMethod(cls, methodName, args);
            return m.invoke(instance, args);
        } catch (Exception e) {
            throw new JavaException(e);
        }
    }

    private static Method findMethod(Class<?> cls, String name, Object[] args) throws NoSuchMethodException {
        for (Method m : cls.getMethods()) {
            if (m.getName().equals(name) && matches(m.getParameterTypes(), args)) {
                return m;
            }
        }
        throw new NoSuchMethodException(cls.getName() + "." + name + "/" + args.length);
    }

    private static Constructor<?> findConstructor(Class<?> cls, Object[] args) throws NoSuchMethodException {
        for (Constructor<?> c : cls.getConstructors()) {
            if (matches(c.getParameterTypes(), args)) {
                return c;
            }
        }
        throw new NoSuchMethodException(cls.getName() + ".<init>/" + args.length);
    }

    /** Совместимы ли аргументы с типами параметров (с учётом unboxing). */
    private static boolean matches(Class<?>[] paramTypes, Object[] args) {
        if (paramTypes.length != args.length) return false;
        for (int i = 0; i < args.length; i++) {
            if (!isCompatible(paramTypes[i], args[i])) return false;
        }
        return true;
    }

    private static boolean isCompatible(Class<?> param, Object arg) {
        if (arg == null) return !param.isPrimitive();
        if (param.isInstance(arg)) return true;
        // примитивы: int/long/float/double/boolean
        if (param == int.class && arg instanceof Integer) return true;
        if (param == long.class && (arg instanceof Long || arg instanceof Integer)) return true;
        if (param == float.class && (arg instanceof Float || arg instanceof Integer
                || arg instanceof Long || arg instanceof Double)) return true;
        if (param == double.class && arg instanceof Number) return true;
        if (param == boolean.class && arg instanceof Boolean) return true;
        if (param == char.class && arg instanceof Character) return true;
        if (param == byte.class && (arg instanceof Byte || arg instanceof Integer)) return true;
        if (param == short.class && (arg instanceof Short || arg instanceof Integer)) return true;
        return false;
    }
}