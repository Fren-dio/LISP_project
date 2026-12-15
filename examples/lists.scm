;; Работа со списками (list, append, length, map, cadr из prelude).

(define xs (list 1 2 3 4 5))
(display "xs = ")
(display xs)
(newline)

(display "length = ")
(display (length xs))
(newline)

(display "cadr = ")
(display (cadr xs))
(newline)

(display "squares = ")
(display (map (lambda (x) (* x x)) xs))
(newline)

(display "append = ")
(display (append (list 1 2) (list 3 4)))
(newline)