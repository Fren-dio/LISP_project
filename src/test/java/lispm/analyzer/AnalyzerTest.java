package lispm.analyzer;

import lispm.analyzer.ir.Begin;
import lispm.analyzer.ir.Call;
import lispm.analyzer.ir.Const;
import lispm.analyzer.ir.If;
import lispm.analyzer.ir.IrNode;
import lispm.analyzer.ir.Quote;
import lispm.analyzer.ir.VarRef;
import lispm.reader.Parser;
import lispm.reader.Tokenizer;
import lispm.runtime.Cons;
import lispm.runtime.LispInteger;
import lispm.runtime.LispSymbol;
import lispm.runtime.LispValue;
import org.junit.jupiter.api.Test;
import lispm.analyzer.ir.Lambda;
import lispm.analyzer.ir.Let;
import lispm.analyzer.ir.Define;
import lispm.analyzer.ir.SetBang;
import lispm.analyzer.ir.TailCall;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnalyzerTest {

    private IrNode analyze(String src) {
        LispValue form = new Parser(new Tokenizer(src).tokenize()).parseAll().get(0);
        return new Analyzer().analyze(form);
    }

    @Test
    void integerIsConst() {
        IrNode node = analyze("42");
        assertInstanceOf(Const.class, node);
        assertEquals(new LispInteger(42), ((Const) node).value());
    }

    @Test
    void symbolIsGlobalVarRef() {
        IrNode node = analyze("foo");
        assertInstanceOf(VarRef.class, node);
        VarRef v = (VarRef) node;
        assertEquals(VarRef.Scope.GLOBAL, v.scope());
        assertEquals("foo", v.name());
    }

    @Test
    void quote() {
        IrNode node = analyze("(quote (1 2))");
        assertInstanceOf(Quote.class, node);
        assertInstanceOf(Cons.class, ((Quote) node).datum());
    }

    @Test
    void ifWithElse() {
        IrNode node = analyze("(if 1 2 3)");
        assertInstanceOf(If.class, node);
        assertInstanceOf(Const.class, ((If) node).cond());
        assertInstanceOf(Const.class, ((If) node).then());
        assertNotNull(((If) node).elseNode());
    }

    @Test
    void ifWithoutElse() {
        IrNode node = analyze("(if 1 2)");
        assertInstanceOf(If.class, node);
        assertNull(((If) node).elseNode());
    }

    @Test
    void begin() {
        IrNode node = analyze("(begin 1 2 3)");
        assertInstanceOf(Begin.class, node);
        assertEquals(3, ((Begin) node).forms().size());
    }

    @Test
    void callWithArgs() {
        // (+ 1 2)
        IrNode node = analyze("(+ 1 2)");
        assertInstanceOf(Call.class, node);
        Call c = (Call) node;
        assertInstanceOf(VarRef.class, c.fn());
        assertEquals(2, c.args().size());
        assertEquals("+", ((VarRef) c.fn()).name());
    }

    @Test
    void nestedCall() {
        // (display (+ 1 2))
        IrNode node = analyze("(display (+ 1 2))");
        Call outer = (Call) node;
        assertEquals(1, outer.args().size());
        assertInstanceOf(Call.class, outer.args().get(0));
    }

    @Test
    void lambdaSimple() {
        // (lambda (x y) (+ x y))
        IrNode node = analyze("(lambda (x y) (+ x y))");
        assertInstanceOf(Lambda.class, node);
        Lambda l = (Lambda) node;
        assertEquals(List.of("x", "y"), l.params());
        assertNull(l.restParam());
        assertInstanceOf(Call.class, l.body());
    }

    @Test
    void lambdaWithRestParam() {
        // (lambda (x . rest) x)
        IrNode node = analyze("(lambda (x . rest) x)");
        Lambda l = (Lambda) node;
        assertEquals(List.of("x"), l.params());
        assertEquals("rest", l.restParam());
    }

    @Test
    void lambdaBodyReferencesLocal() {
        // (lambda (x) x) — x должен быть LOCAL
        IrNode node = analyze("(lambda (x) x)");
        Lambda l = (Lambda) node;
        VarRef ref = (VarRef) l.body();
        assertEquals(VarRef.Scope.LOCAL, ref.scope());
        assertEquals("x", ref.name());
    }

    @Test
    void lambdaBodyReferencesGlobal() {
        // (lambda (x) foo) — foo глобальная
        IrNode node = analyze("(lambda (x) foo)");
        Lambda l = (Lambda) node;
        VarRef ref = (VarRef) l.body();
        assertEquals(VarRef.Scope.GLOBAL, ref.scope());
        assertEquals("foo", ref.name());
    }

    @Test
    void letSimple() {
        // (let ((x 1)) x)
        IrNode node = analyze("(let ((x 1)) x)");
        assertInstanceOf(Let.class, node);
        Let l = (Let) node;
        assertEquals(1, l.bindings().size());
        assertEquals("x", l.bindings().get(0).name());
        VarRef ref = (VarRef) l.body();
        assertEquals(VarRef.Scope.LOCAL, ref.scope());
    }

    @Test
    void nestedLambdaCapturesOuter() {
        // (lambda (x) (lambda (y) (+ x y)))
        IrNode node = analyze("(lambda (x) (lambda (y) (+ x y)))");
        Lambda outer = (Lambda) node;
        Lambda inner = (Lambda) outer.body();
        // x во внутренней лямбде — захваченная
        Call call = (Call) inner.body();
        VarRef xRef = (VarRef) call.args().get(0);
        assertEquals("x", xRef.name());
        // проверяем, что x попал в capturedVars внутренней лямбды
        assertTrue(inner.capturedVars().contains("x"),
                "ожидалось, что x захвачен, capturedVars=" + inner.capturedVars());
    }

    @Test
    void defineVariable() {
        // (define x 42)
        IrNode node = analyze("(define x 42)");
        assertInstanceOf(Define.class, node);
        Define d = (Define) node;
        assertEquals("x", d.name());
        assertInstanceOf(Const.class, d.value());
    }

    @Test
    void defineFunction() {
        // (define (f x y) (+ x y))
        IrNode node = analyze("(define (f x y) (+ x y))");
        assertInstanceOf(Define.class, node);
        Define d = (Define) node;
        assertEquals("f", d.name());
        assertInstanceOf(Lambda.class, d.value());
        Lambda l = (Lambda) d.value();
        assertEquals(List.of("x", "y"), l.params());
    }

    @Test
    void defineFunctionWithRest() {
        // (define (f x . rest) x)
        IrNode node = analyze("(define (f x . rest) x)");
        Define d = (Define) node;
        Lambda l = (Lambda) d.value();
        assertEquals(List.of("x"), l.params());
        assertEquals("rest", l.restParam());
    }

    @Test
    void setGlobal() {
        // (set! x 42) — глобальная
        IrNode node = analyze("(set! x 42)");
        assertInstanceOf(SetBang.class, node);
        SetBang s = (SetBang) node;
        assertEquals(VarRef.Scope.GLOBAL, s.scope());
        assertEquals("x", s.name());
        assertInstanceOf(Const.class, s.value());
    }

    @Test
    void setLocal() {
        // (let ((x 1)) (set! x 2)) — x мутируется, но локальная (не захваченная)
        // по контракту: локальные мутируемые → JVM local slot (LOCAL)
        IrNode node = analyze("(let ((x 1)) (set! x 2))");
        Let l = (Let) node;
        SetBang s = (SetBang) l.body();
        assertEquals("x", s.name());
        assertEquals(VarRef.Scope.LOCAL, s.scope());
    }

    @Test
    void localNotMutatedIsPlainLocal() {
        // (let ((x 1)) x) — x не мутируется → LOCAL
        IrNode node = analyze("(let ((x 1)) x)");
        Let l = (Let) node;
        VarRef ref = (VarRef) l.body();
        assertEquals(VarRef.Scope.LOCAL, ref.scope());
    }

    @Test
    void capturedMutatedIsBoxed() {
        // (lambda (x) (lambda () (set! x 1))) — x мутируется и захвачен
        IrNode node = analyze("(lambda (x) (lambda () (set! x 1)))");
        Lambda outer = (Lambda) node;
        Lambda inner = (Lambda) outer.body();
        SetBang s = (SetBang) inner.body();
        assertEquals("x", s.name());
        assertEquals(VarRef.Scope.CAPTURED_BOXED, s.scope());
    }

    @Test
    void tailSelfCallInDefine() {
        // (define (f n) (if (= n 0) 0 (f (- n 1)))) — (f ...) в хвостовой позиции → TailCall
        IrNode node = analyze("(define (f n) (if (= n 0) 0 (f (- n 1))))");
        Define d = (Define) node;
        Lambda l = (Lambda) d.value();
        If ifNode = (If) l.body();
        assertInstanceOf(TailCall.class, ifNode.elseNode());
    }

    @Test
    void nonTailSelfCallIsCall() {
        // (define (f n) (+ 1 (f n))) — (f n) не хвостовой → Call
        IrNode node = analyze("(define (f n) (+ 1 (f n)))");
        Define d = (Define) node;
        Lambda l = (Lambda) d.value();
        Call outer = (Call) l.body();          // (+ 1 (f n))
        IrNode arg = outer.args().get(1);      // (f n)
        assertInstanceOf(Call.class, arg);
    }

    @Test
    void tailSelfCallInNamedLet() {
        // (let loop ((n 0)) (loop (+ n 1))) — (loop ...) хвостовой → TailCall
        IrNode node = analyze("(let loop ((n 0)) (loop (+ n 1)))");
        Let l = (Let) node;
        assertInstanceOf(TailCall.class, l.body());
    }

    @Test
    void tailSelfCallInBeginLastPosition() {
        // (define (f n) (begin 1 (f n))) — последний в begin хвостовой → TailCall
        IrNode node = analyze("(define (f n) (begin 1 (f n)))");
        Define d = (Define) node;
        Lambda l = (Lambda) d.value();
        Begin b = (Begin) l.body();
        assertInstanceOf(TailCall.class, b.forms().get(1));
    }
}