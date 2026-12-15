;; Замыкания и изменяемое состояние.

(define (make-adder x)
  (lambda (y) (+ x y)))

(define add10 (make-adder 10))
(display "add10(5) = ")
(display (add10 5))
(newline)

;; Счётчик с изменяемым состоянием
(define (make-counter)
  (let ((n 0))
    (lambda ()
      (set! n (+ n 1))
      n)))

(define counter (make-counter))
(display "counter: ")
(display (counter))
(display " ")
(display (counter))
(display " ")
(display (counter))
(newline)