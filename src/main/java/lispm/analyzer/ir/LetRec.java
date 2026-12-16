package lispm.analyzer.ir;

import java.util.List;

/**
 * IR-узел для letrec.
 * Синтаксис: (letrec ((name1 val1) (name2 val2) ...) body)
 *
 * Трансформируется в:
 *   (let ((name1 #f) (name2 #f) ...)
 *     (begin
 *       (set! name1 val1)
 *       (set! name2 val2)
 *       body))
 *
 * Это позволяет рекурсивные определения и mutually recursive функции.
 * Пример:
 *   (letrec ((even? (lambda (n) (if (= n 0) #t (odd? (- n 1)))))
 *            (odd?  (lambda (n) (if (= n 0) #f (even? (- n 1))))))
 *     (even? 10))
 */
public record LetRec(List<Binding> bindings, IrNode body) implements IrNode {

    public record Binding(String name, IrNode value, boolean boxed) implements IrNode {}
}
