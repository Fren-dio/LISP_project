package lispm.integration;

import lispm.runtime.LispBoolean;
import lispm.runtime.LispInteger;
import lispm.runtime.LispNil;
import lispm.runtime.LispString;
import lispm.runtime.LispSymbol;
import lispm.runtime.error.LispError;
import lispm.runtime.error.LispException;
import lispm.runtime.error.LispRaise;
import lispm.runtime.error.LispUndefinedVariable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IntegrationTest {

    private final LispTestHelper lisp = new LispTestHelper(new java.io.File("dump"));

    private static LispInteger i(long n) { return new LispInteger(n); }

    @Test
    void factorial() {
        lisp.eval("(define (fact n) (if (= n 0) 1 (* n (fact (- n 1)))))");
        assertEquals(i(120), lisp.eval("(fact 5)"));
    }

    @Test
    void fib() {
        lisp.eval("(define (fib n) (if (< n 2) n (+ (fib (- n 1)) (fib (- n 2)))))");
        assertEquals(i(55), lisp.eval("(fib 10)"));
    }

    @Test
    void listOperations() {
        assertEquals(i(1), lisp.eval("(car (cons 1 2))"));
        assertEquals(i(2), lisp.eval("(cdr (cons 1 2))"));
        assertEquals(i(1), lisp.eval("(car (cons 1 (cons 2 (cons 3 ()))))"));
    }

    @Test
    void closureCapture() {
        lisp.eval("(define (make-adder x) (lambda (y) (+ x y)))");
        assertEquals(i(15), lisp.eval("((make-adder 10) 5)"));
    }

    @Test
    void setGlobal() {
        lisp.eval("(define x 1)");
        lisp.eval("(set! x 42)");
        assertEquals(i(42), lisp.eval("x"));
    }

    @Test
    void simpleMacro() {
        lisp.eval("(define-syntax my-when (syntax-rules () ((my-when c e) (if c e ()))))");
        assertEquals(i(42), lisp.eval("(my-when #t 42)"));
        assertEquals(LispNil.INSTANCE, lisp.eval("(my-when #f 42)"));
    }

    @Test
    void macroWithLiterals() {
        lisp.eval("(define-syntax my-if (syntax-rules (then else) ((my-if c then t else e) (if c t e))))");
        assertEquals(i(1), lisp.eval("(my-if #t then 1 else 2)"));
        assertEquals(i(2), lisp.eval("(my-if #f then 1 else 2)"));
    }

    @Test
    void macroWithEllipsis() {
        lisp.eval("""
            (define-syntax my-or (syntax-rules ()
                ((my-or) #f)
                ((my-or e) e)
                ((my-or e1 e2 ...) (if e1 e1 (my-or e2 ...)))))
            """);
        assertEquals(LispBoolean.FALSE, lisp.eval("(my-or)"));
        assertEquals(i(1), lisp.eval("(my-or 1)"));
        assertEquals(i(1), lisp.eval("(my-or 1 2 3)"));
        assertEquals(i(2), lisp.eval("(my-or #f 2 3)"));
        assertEquals(i(3), lisp.eval("(my-or #f #f 3)"));
    }

    @Test
    void tcoDeepRecursion() {
        lisp.eval("(define (loop n) (if (= n 0) 0 (loop (- n 1))))");
        assertEquals(i(0), lisp.eval("(loop 100000)"));
    }

    @Test
    void tcoSum() {
        lisp.eval("(define (sum n acc) (if (= n 0) acc (sum (- n 1) (+ acc n))))");
        assertEquals(i(5000050000L), lisp.eval("(sum 100000 0)"));
    }

    @Test
    void tcoWithRest() {
        // Функция с rest-параметром и accumulator для TCO
        // (sum 1 2 3) → (sum-loop 1 2 3 0)
        // В хвостовой позиции: (sum-loop rest (+ acc (car rest)))
        lisp.eval("(define (sum . nums) (let loop ((rest nums) (acc 0)) (if (null? rest) acc (loop (cdr rest) (+ acc (car rest))))))");
        assertEquals(i(6), lisp.eval("(sum 1 2 3)"));
        assertEquals(i(55), lisp.eval("(sum 1 2 3 4 5 6 7 8 9 10)"));
    }

    @Test
    void namedLetLoop() {
        assertEquals(i(55), lisp.eval(
                "(let loop ((n 10) (acc 0)) (if (= n 0) acc (loop (- n 1) (+ acc n))))"));
    }

    @Test
    void namedLetSmall() {
        assertEquals(i(0), lisp.eval(
                "(let loop ((n 10)) (if (= n 0) 0 (loop (- n 1))))"));
    }

    @Test
    void errorsAreLispExceptions() {
        Throwable t1 = lisp.evalExpectingError("(car 5)");
        assertInstanceOf(LispException.class, t1);

        Throwable t2 = lisp.evalExpectingError("(+ 1 \"a\")");
        assertInstanceOf(LispException.class, t2);

        Throwable t3 = lisp.evalExpectingError("(error \"boom\")");
        assertInstanceOf(LispError.class, t3);

        Throwable t4 = lisp.evalExpectingError("(raise 42)");
        assertInstanceOf(LispRaise.class, t4);

        Throwable t5 = lisp.evalExpectingError("(1 2)");
        assertInstanceOf(LispException.class, t5);

        Throwable t6 = lisp.evalExpectingError("nope");
        assertInstanceOf(LispUndefinedVariable.class, t6);
    }

    @Test
    void preludeMacros() {
        assertEquals(i(2), lisp.eval("(cond (#f 1) (#t 2) (else 3))"));
        assertEquals(i(3), lisp.eval("(cond (#f 1) (#f 2) (else 3))"));
        assertEquals(i(5), lisp.eval("(when #t 5)"));
        assertEquals(LispNil.INSTANCE, lisp.eval("(when #f 5)"));
        assertEquals(LispNil.INSTANCE, lisp.eval("(unless #t 5)"));
        assertEquals(i(5), lisp.eval("(unless #f 5)"));
        assertEquals(i(3), lisp.eval("(let* ((x 1) (y (+ x 1)) (z (+ y 1))) z)"));
    }

    @Test
    void preludeFunctions() {
        assertEquals(i(1), lisp.eval("(car (list 1 2 3))"));
        assertEquals(i(1), lisp.eval("(car (append (list 1 2) (list 3 4)))"));
        assertEquals(i(3), lisp.eval("(length (list 1 2 3))"));
        assertEquals(i(2), lisp.eval("(cadr (list 1 2 3))"));
        assertEquals(i(1), lisp.eval("(car (map (lambda (x) (* x x)) (list 1 2 3)))"));
        assertEquals(i(9), lisp.eval("(cadr (cdr (map (lambda (x) (* x x)) (list 1 2 3))))"));
    }

    @Test
    void orDoesNotDoubleEvaluate() {
        lisp.eval("(define counter 0)");
        Object result = lisp.eval(
                "(or (begin (set! counter (+ counter 1)) #f) 42)");
        assertEquals(i(42), result);
        assertEquals(i(1), lisp.eval("counter"));
    }

    @Test
    void orReturnsFirstTruthy() {
        assertEquals(i(1), lisp.eval("(or 1 2 3)"));
        assertEquals(i(2), lisp.eval("(or #f 2 3)"));
        assertEquals(i(3), lisp.eval("(or #f #f 3)"));
        assertEquals(LispBoolean.FALSE, lisp.eval("(or)"));
    }

    @Test
    void makeParameter() {
        // make-parameter возвращает ParameterCallable, при вызове — текущее значение
        assertEquals(i(42), lisp.eval("((make-parameter 42))"));
    }

    @Test
    void parameterizeBasic() {
        lisp.eval("(define current-value (make-parameter 0))");
        assertEquals(i(0), lisp.eval("(current-value)"));
        assertEquals(i(100), lisp.eval("(parameterize ((current-value 100)) (current-value))"));
        assertEquals(i(0), lisp.eval("(current-value)"));
    }

    @Test
    void parameterizeNested() {
        lisp.eval("(define counter (make-parameter 1))");
        assertEquals(i(20), lisp.eval("(parameterize ((counter 10)) (parameterize ((counter 20)) (counter)))"));
        assertEquals(i(1), lisp.eval("(counter)"));
    }

    @Test
    void parameterizeRestoresValue() {
        lisp.eval("(define x (make-parameter 'initial))");
        assertEquals(LispNil.INSTANCE, lisp.eval("(parameterize ((x 'changed)) ())"));
        assertEquals(new LispSymbol("initial"), lisp.eval("(x)"));
    }
}
