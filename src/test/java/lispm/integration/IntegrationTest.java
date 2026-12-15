package lispm.integration;

import lispm.runtime.LispInteger;
import lispm.runtime.LispNil;
import org.junit.jupiter.api.Test;
import lispm.runtime.LispBoolean;

import static org.junit.jupiter.api.Assertions.*;

class IntegrationTest {

    private final LispTestHelper lisp = new LispTestHelper();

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
        // (define-syntax my-or (syntax-rules ()
        //    ((my-or) #f)
        //    ((my-or e) e)
        //    ((my-or e1 e2 ...) (if e1 e1 (my-or e2 ...)))))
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
}