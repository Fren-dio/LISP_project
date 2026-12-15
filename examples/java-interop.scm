;; Доступ к JVM через java-static / java-new.

(display "Math.abs(-5) = ")
(display (java-static "java.lang.Math" "abs" -5))
(newline)

(display "StringBuilder: ")
(display (java-new "java.lang.StringBuilder" "hello"))
(newline)