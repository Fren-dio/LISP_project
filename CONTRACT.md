# Контракт блоков A и B

Фиксируется к 28.11 (задача LISP_0_001). После фиксации изменения — только через общее ревью.

## Иерархия значений
LispValue (маркер-интерфейс); LispInteger, LispString, LispBoolean, LispSymbol,
Cons, LispNil (синглтон), Cell (изменяемая ячейка value), LispFunction, Environment.

## Сигнатуры
- LispFunction.invoke(Object[] args) → Object; проверка arity внутри invoke.
- Примитивы: cons, car, cdr, +, -, *, /, =, <, >, eq?, null?, pair?, not, display, newline, read; java-static, java-new.
- Environment: lookup(String) → Object (ошибка: LispUndefinedVariable); define(String, Object); set(String, Object) — для set!.

## Замыкания
Поля класса замыкания и их порядок задаёт Analyzer: {capturedVars[], capturedVarsBoxed[]}.
Мутируемые захваченные — в Cell; немутируемые — полем-значением; локальные мутируемые вне захвата — JVM local slot.

Порядок полей в конструкторе замыкания (фиксирован):
1. Сначала все поля из capturedVars[] — в порядке, заданном Analyzer (немутируемые, хранятся значением).
2. Затем все поля из capturedVarsBoxed[] — в том же порядке (мутируемые, хранятся ссылкой на Cell).
Конструктор принимает аргументы ровно в этом порядке. Compiler при генерации NEW/DUP/.../INVOKESPECIAL
загружает значения в том же порядке, что зафиксировал Analyzer.

## IR (Analyzer → Compiler)
Узлы промежуточного представления:
- Const(value) — константа;
- VarRef(scope, name), где scope ∈ {LOCAL, CAPTURED, CAPTURED_BOXED, GLOBAL};
- If(cond, then, else);
- Let(bindings[], body);
- Lambda(params[], restParam?, capturedVars[], capturedVarsBoxed[], body);
- Call(fn, args[]);
- SetBang(scope, name, value);
- Begin(forms[]);
- Quote(datum);
- TailCall(fn, args[]) — хвостовой самовызов, компилируется в GOTO.

## Макросы (Analyzer ↔ macros)
MacroExpander.expand(Object form, Map<String, SyntaxRules> macroTable) → Object.
Возвращает раскрытую форму; если форма не макрос — возвращает её как есть.
define-syntax регистрирует макрос в таблице Analyzer'а (только верхний уровень).

## Ошибки
LispException — база. Подклассы: LispSyntaxError (с позицией), LispTypeException,
LispArityError, LispUndefinedVariable; этап 3: LispError/LispRaise, JavaException.