package lispm.integration;

import lispm.runtime.LispInteger;
import org.junit.jupiter.api.Test;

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
}