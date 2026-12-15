;; Макросы: собственный when и my-or через syntax-rules.

(define-syntax my-when
  (syntax-rules ()
    ((my-when c e) (if c e ()))))

(define-syntax my-or
  (syntax-rules ()
    ((my-or) #f)
    ((my-or e) e)
    ((my-or e1 e2 ...) (if e1 e1 (my-or e2 ...)))))

(display "my-when: ")
(display (my-when #t 42))
(newline)

(display "my-or: ")
(display (my-or #f #f 7))
(newline)

;; cond из prelude
(display "cond: ")
(display (cond (#f 1) (#t 2) (else 3)))
(newline)