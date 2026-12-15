# Lisp → JVM bytecode

Среда исполнения для диалекта Lisp (подмножество Scheme R5RS, целочисленная арифметика),
компилирующая программы в Java байт-код через ASM.

Стек: Java 17 · Gradle · ASM · JUnit 5 · Javadoc.

## Сборка и запуск

    ./gradlew build        # сборка + тесты
    ./gradlew test         # только тесты
    ./gradlew javadoc      # Javadoc
    ./gradlew installDist  # собрать дистрибутив

Запуск REPL (Gradle `run` не пробрасывает stdin, поэтому — через installDist):

    ./gradlew installDist
    ./build/install/lisp-jvm/bin/lisp-jvm

Запуск файла:

    ./gradlew run --args="examples/factorial.scm"

Сборка работает из командной строки без IDE.

## Что реализовано

- **Reader**: токенизация и парсинг S-выражений (числа, символы, строки, `#t`/`#f`,
  списки, dotted pairs, `'` → `quote`, комментарии; ошибки с позицией).
- **Analyzer**: спецформы `quote`, `if`, `lambda` (с rest), `define`, `set!`,
  `begin`, `let` (обычный и именованный), `and`, `or`, `define-syntax`;
  анализ переменных (LOCAL / CAPTURED / CAPTURED_BOXED / GLOBAL);
  boxing мутируемых в `Cell`; TCO (хвостовые самовызовы `define`); раскрытие макросов.
- **Compiler (ASM)**: генерация Java байт-кода для всех IR-узлов;
  классы замыканий; `GOTO` для хвостовых вызовов.
- **Runtime**: классы значений (`LispInteger`, `LispString`, `LispBoolean`,
  `LispSymbol`, `Cons`, `LispNil`, `Cell`, `LispFunction`), примитивы
  (`cons`, `car`, `cdr`, `+`, `-`, `*`, `/`, `=`, `<`, `>`, `eq?`, `null?`,
  `pair?`, `not`, `display`, `newline`, `read`), исключения (`LispException`
  и подклассы, `error`/`raise`, `JavaException`), доступ к JVM
  (`java-static`, `java-new`).
- **Environment**: глобальное окружение (lookup/define/set).
- **ClassLoader**: `defineClass` из `byte[]`, опциональный дамп `.class`.
- **Macros**: `syntax-rules` (эллипсис одного уровня), `define-syntax`.
- **Prelude** (`prelude.scm`): макросы `cond`, `when`, `unless`, `let*`;
  функции `list`, `append`, `length`, `map`, `cadr`.
- **REPL**: цикл read → analyze → compile → load → invoke → print,
  многострочный ввод, обработка ошибок.
- **Проверка байт-кода (A4)**: ASM `CheckClassAdapter` в тестах, `javap -c`
  на дампе.

## Архитектура

Конвейер исполнения одного выражения:

    текст → Tokenizer → Parser → LispValue
          → Analyzer → IrNode
          → Compiler → byte[] (классы)
          → LispClassLoader.defineClass
          → JVM invoke → результат

Каждое верхнеуровневое выражение компилируется в отдельный класс
`lispm/gen/ProgramN` с методом `public static Object eval(Environment env)`.
Вложенные `lambda` компилируются в отдельные классы `lispm/gen/LambdaN`,
реализующие `LispFunction`.

## Структура проекта

    src/main/java/lispm/
        Main.java          — точка входа (REPL или файл)
        reader/            — токенизация и парсинг S-выражений
        analyzer/          — спецформы, анализ переменных, TCO; ir/ — IR-узлы
        compiler/          — генерация байт-кода через ASM
        runtime/           — классы значений, примитивы; error/ — исключения
        env/               — Environment
        loader/            — LispClassLoader
        macros/            — syntax-rules
        repl/              — REPL, загрузчик prelude, read
    src/main/resources/
        prelude.scm        — библиотека на Scheme
    src/test/java/lispm/   — юнит-тесты
    src/test/java/lispm/integration/ — интеграционные тесты
    examples/              — демонстрационные .scm
    CONTRACT.md            — контракт интерфейсов между блоками

## Отклонения от R5RS и ограничения

- Числа — только целые (R5RS §6.2 требует полную числовую башню).
- Макросы негигиеничны; `define-syntax` только на верхнем уровне
  (R5RS §4.3 требует гигиеничность и допускает внутренние определения).
- Эллипсис `...` — только одного уровня; вложенный `... ...` не поддерживается.
- TCO — только для хвостовых самовызовов `define`. TCO для именованного `let`
  не реализуется: именованный `let` выражается через `set!`-трансформацию
  `(let loop ((n v)) body) ≡ (let ((loop #f)) (set! loop (lambda (n) body)) (loop v))`
  (без `GOTO`).
- Локальные мутируемые переменные (не захваченные) хранятся в `Cell`
  (CAPTURED_BOXED), а не в JVM local slot — отклонение от п. 1.5 ТЗ;
  функционально корректно, но менее эффективно.
- `or` раскрывается через `if` с возможным двойным вычислением первого
  аргумента (упрощение).
- Общая proper tail recursion (R5RS §3.5) не реализуется.

## Примеры

    > (+ 1 2)
    3
    > (define (fact n) (if (= n 0) 1 (* n (fact (- n 1)))))
    > (fact 5)
    120
    > (define (make-adder x) (lambda (y) (+ x y)))
    > ((make-adder 10) 5)
    15
    > (cond (#f 1) (#t 2) (else 3))
    2
    > (map (lambda (x) (* x x)) (list 1 2 3))
    (1 4 9)

См. также `examples/`: `factorial.scm`, `lists.scm`, `closures.scm`,
`macros.scm`, `java-interop.scm`.

## Правила работы в репозитории

- Ветки: `master` — всегда зелёная, защищена (только через MR);
  ветки задач — `feature/LISP_<номер>-<имя>`.
- Ревью: MR в `master`, ревьюит второй участник.
- Зоны ответственности: reader/analyzer/compiler — Настя З.;
  runtime/env/loader/macros — Настя К.; repl и интеграционные тесты — совместно.
- Commit messages начинаются с номера задачи: `LISP_A1: ...`.
- Дампы сгенерированных `.class` не коммитятся (`dumps/` в `.gitignore`).