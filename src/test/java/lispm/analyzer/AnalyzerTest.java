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
}