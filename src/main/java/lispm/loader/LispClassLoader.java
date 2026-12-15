package lispm.loader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Кастомный ClassLoader: определяет сгенерированные классы из byte[]
 * и (опционально) дампит их в директорию для отладки (javap -c и т.п.).
 */
public final class LispClassLoader extends ClassLoader {

    private final Path dumpDir; // null — дамп отключён

    public LispClassLoader() {
        this(null);
    }

    public LispClassLoader(Path dumpDir) {
        super(LispClassLoader.class.getClassLoader());
        this.dumpDir = dumpDir;
    }

    /**
     * Определить класс из байт-кода.
     *
     * @param name  полное имя класса (например, "lispm.gen.Lambda1")
     * @param bytes байт-код класса
     * @return загруженный класс
     */
    public Class<?> define(String name, byte[] bytes) {
        if (dumpDir != null) {
            dump(name, bytes);
        }
        return defineClass(name, bytes, 0, bytes.length);
    }

    private void dump(String name, byte[] bytes) {
        try {
            Files.createDirectories(dumpDir);
            Path file = dumpDir.resolve(name.replace('.', '/') + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, bytes);
        } catch (IOException e) {
            // дамп — вспомогательная функция, не должен ломать исполнение
            System.err.println("Не удалось сохранить .class для " + name + ": " + e.getMessage());
        }
    }
}