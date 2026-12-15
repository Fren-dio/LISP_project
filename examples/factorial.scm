;; Факториал и числа Фибоначчи.

(define (fact n)
  (if (= n 0)
      1
      (* n (fact (- n 1)))))

(define (fib n)
  (if (< n 2)
      n
      (+ (fib (- n 1)) (fib (- n 2)))))

(display "fact 5 = ")
(display (fact 5))
(newline)

(display "fib 10 = ")
(display (fib 10))
(newline)