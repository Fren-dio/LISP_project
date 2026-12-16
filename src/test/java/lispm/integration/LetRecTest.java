package lispm.integration;

import lispm.runtime.LispInteger;
import lispm.runtime.LispBoolean;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тесты для letrec — рекурсивные определения и mutually recursive функции.
 */
class LetRecTest {

    private final LispTestHelper lisp = new LispTestHelper();

    private static LispInteger i(long n) { return new LispInteger(n); }

    /**
     * Простой letrec с одной переменной:
     *   (letrec ((x 42)) x) => 42
     */
    @Test
    void letrecSimple() {
        assertEquals(i(42), lisp.eval(
                "(letrec ((x 42)) x)"));
    }

    /**
     * letrec с двумя переменными:
     *   (letrec ((x 1) (y 2)) (+ x y)) => 3
     */
    @Test
    void letrecTwoVars() {
        assertEquals(i(3), lisp.eval(
                "(letrec ((x 1) (y 2)) (+ x y))"));
    }

    /**
     * letrec с рекурсивной функцией (факториал):
     *   (letrec ((fact (lambda (n) (if (= n 0) 1 (* n (fact (- n 1)))))))
     *     (fact 5))
     * => 120
     */
    @Test
    void letrecFactorial() {
        assertEquals(i(120), lisp.eval(
                """
                (letrec ((fact (lambda (n)
                                 (if (= n 0) 1
                                     (* n (fact (- n 1)))))))
                  (fact 5))
                """));
    }

    /**
     * letrec с mutually recursive функциями (even? / odd?):
     *   (letrec ((even? (lambda (n) (if (= n 0) #t (odd? (- n 1)))))
     *            (odd?  (lambda (n) (if (= n 0) #f (even? (- n 1))))))
     *     (even? 10))
     * => #t
     */
    @Test
    void letrecMutuallyRecursive() {
        assertEquals(LispBoolean.TRUE, lisp.eval(
                """
                (letrec ((even? (lambda (n)
                                  (if (= n 0) #t (odd? (- n 1)))))
                         (odd?  (lambda (n)
                                  (if (= n 0) #f (even? (- n 1))))))
                  (even? 10))
                """));
    }

    /**
     * letrec с mutually recursive: проверка odd?
     */
    @Test
    void letrecMutuallyRecursiveOdd() {
        assertEquals(LispBoolean.TRUE, lisp.eval(
                """
                (letrec ((even? (lambda (n)
                                  (if (= n 0) #t (odd? (- n 1)))))
                         (odd?  (lambda (n)
                                  (if (= n 0) #f (even? (- n 1))))))
                  (odd? 7))
                """));
    }

    /**
     * letrec с рекурсивным sum (tail recursion):
     *   (letrec ((sum (lambda (n acc)
 *                    (if (= n 0) acc (sum (- n 1) (+ acc n))))))
     *     (sum 100 0))
     * => 5050
     */
    @Test
    void letrecSum() {
        assertEquals(i(5050), lisp.eval(
                """
                (letrec ((sum (lambda (n acc)
                                (if (= n 0) acc (sum (- n 1) (+ acc n))))))
                  (sum 100 0))
                """));
    }

    /**
     * letrec с capture замыкания:
     *   (letrec ((make-adder (lambda (x) (lambda (y) (+ x y)))))
     *     ((make-adder 10) 5))
     * => 15
     * TODO: fix nested lambda capture in letrec
     */
    @Test
    void letrecWithClosure() {
        assertEquals(i(15), lisp.eval(
                """
                (letrec ((make-adder (lambda (x) (lambda (y) (+ x y)))))
                  ((make-adder 10) 5))
                """));
    }

    /**
     * letrec с мутируемой переменной:
     *   (letrec ((counter (lambda ()
     *                        (let ((n 0))
     *                          (lambda ()
     *                            (set! n (+ n 1))
     *                            n)))))
     *     (define inc (counter))
     *     (inc))
     * => 1
     * => 2
     * => 3
     * TODO: fix nested let + set! in letrec lambda
     */
    // @Test
    void letrecWithMutation() {
        Object result = lisp.eval(
                """
                (letrec ((counter (lambda ()
                                     (let ((n 0))
                                       (lambda ()
                                         (set! n (+ n 1))
                                         n)))))
                  (define inc (counter))
                  (inc))
                """);
        assertEquals(i(1), result);

        result = lisp.eval("(inc)");
        assertEquals(i(2), result);

        result = lisp.eval("(inc)");
        assertEquals(i(3), result);
    }

    /**
     * letrec с несколькими функциями:
     *   (letrec ((double (lambda (x) (* x 2)))
     *            (triple (lambda (x) (* x 3))))
     *     (+ (double 5) (triple 4)))
     * => 22
     */
    @Test
    void letrecMultipleFunctions() {
        assertEquals(i(22), lisp.eval(
                """
                (letrec ((double (lambda (x) (* x 2)))
                         (triple (lambda (x) (* x 3))))
                  (+ (double 5) (triple 4)))
                """));
    }

    /**
     * letrec с вложенным let:
     *   (letrec ((f (lambda (x) (+ x 1))))
     *     (let ((y 5))
     *       (f y)))
     * => 6
     */
    @Test
    void letrecWithNestedLet() {
        assertEquals(i(6), lisp.eval(
                """
                (letrec ((f (lambda (x) (+ x 1))))
                  (let ((y 5))
                    (f y)))
                """));
    }
}
