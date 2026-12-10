# Lisp → JVM bytecode

Среда исполнения для диалекта Lisp (подмножество Scheme R5RS, целочисленная арифметика),
компилирующая программы в Java байт-код через ASM.

Стек: Java 17 · Gradle · ASM · JUnit 5 · Javadoc.

## Сборка и запуск

    ./gradlew build     # сборка + тесты
    ./gradlew run       # запуск REPL

Сборка работает из командной строки без IDE.

## Структура проекта

Пакеты под будущий код создаются по мере работы задач; назначение каждого зафиксировано заранее:

    src/main/java/lispm/
        Main.java          — точка входа
        reader/            — токенизация и парсинг S-выражений (ошибки с позицией, ' → quote)
        analyzer/          — спецформы, анализ переменных (захват, boxing в Cell), TCO; подпакет ir/ — промежуточное представление
        compiler/          — генерация Java байт-кода через ASM
        runtime/           — классы значений (LispInteger, Symbol, Cons, Cell, ...), примитивы; подпакет error/ — иерархия LispException
        env/               — Environment: lookup/define
        loader/            — ClassLoader (defineClass из byte[]), режим дампа .class
        macros/            — syntax-rules: сопоставление с образцом, подстановка
        repl/              — цикл read → compile → load → invoke → print
    src/main/resources/
        prelude.scm        — библиотека на Scheme (cond, when, unless, let*, list, append, length, map, cadr)
    src/test/java/lispm/   — юнит-тесты по компонентам
    src/test/java/lispm/integration/ — сквозные интеграционные тесты
    examples/              — демонстрационные .scm-программы
    docs/                  — описание архитектуры
    CONTRACT.md            — контракт интерфейсов между блоками

## Правила работы в репозитории

- Ветки: `master` — всегда зелёная, защищена (только через MR); ветки задач — `feature/LISP_<номер>-<имя>`, живут не дольше 2–3 дней.
- Ревью: MR в `master`, ревьюит второй участник, срок ответа — 1 день. Небольшие правки в своей зоне можно мержить без ревью.
- Зоны ответственности: reader/analyzer/compiler — Настя З.; runtime/env/loader/macros — Настя К.; repl и интеграционные тесты — совместно. Правки в чужой зоне — только через MR и по договорённости.
- Commit messages начинаются с номера задачи: `LISP_A1: ...`.
- Дампы сгенерированных .class не коммитятся (папка `dumps/` в .gitignore).
