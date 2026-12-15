;; prelude.scm — библиотека на Scheme.
;; Порядок: сначала макросы (define-syntax), затем функции, которые ими пользуются.

;; ============ Макросы ============

;; (cond (c1 e1) (c2 e2) ... (else e))
(define-syntax cond
  (syntax-rules (else)
    ((cond (else e)) e)
    ((cond (c e) rest ...) (if c e (cond rest ...)))
    ((cond) ())))

;; (when c e) — выполнить e, если c истинно
(define-syntax when
  (syntax-rules ()
    ((when c e) (if c e ()))))

;; (unless c e) — выполнить e, если c ложно
(define-syntax unless
  (syntax-rules ()
    ((unless c e) (if c () e))))

;; (let* ((x1 v1) (x2 v2) ...) body) — последовательные привязки
(define-syntax let*
  (syntax-rules ()
    ((let* () body) (begin body))
    ((let* ((x v) rest ...) body)
     (let ((x v)) (let* (rest ...) body)))))

;; ============ Функции ============

;; (list a b c) — построить список
(define (list . items) items)

;; (append l1 l2) — слить два списка
(define (append l1 l2)
  (if (null? l1)
      l2
      (cons (car l1) (append (cdr l1) l2))))

;; (length l) — длина списка
(define (length l)
  (if (null? l) 0 (+ 1 (length (cdr l)))))

;; (map f l) — применить f к каждому элементу
(define (map f l)
  (if (null? l)
      ()
      (cons (f (car l)) (map f (cdr l)))))

;; (cadr l) — второй элемент списка
(define (cadr l) (car (cdr l)))