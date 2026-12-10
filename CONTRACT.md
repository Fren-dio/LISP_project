# Контракт блоков A и B

Фиксируется к 28.11 (задача LISP_0_001). После фиксации изменения — только через общее ревью.

## Иерархия значений
LispValue (маркер-интерфейс); LispInteger, LispString, LispBoolean, LispSymbol,
Cons, LispNil (синглтон), Cell (изменяемая ячейка value), LispFunction, Environment.

## Сигнатуры
- LispFunction.invoke(Object[] args) → Object; проверка arity внутри invoke.
- Примитивы: cons, car, cdr, +, -, *, /, =, <, >, eq?, null?, pair?, not, display, newline, read; java-static, java-new.
- Environment: lookup(String) → Object (ошибка: LispUndefinedVariable); define(String, Object); set(String, Object).

## Замыкания
Поля класса замыкания и их порядок задаёт Analyzer: {capturedVars[], capturedVarsBoxed[]}.
Мутируемые захваченные — в Cell; немутируемые — полем-значением; локальные мутируемые вне захвата — JVM local slot.

## Ошибки
LispException — база. Подклассы: LispSyntaxError (с позицией), LispTypeException,
LispArityError, LispUndefinedVariable; этап 3: LispError/LispRaise, JavaException.
