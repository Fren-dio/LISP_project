package lispm.runtime;

/**
 * Изменяемая ячейка. Используется для мутируемых захваченных переменных (set!):
 * замыкания хранят ссылку на Cell, а не на значение, что обеспечивает
 * разделяемое изменение между замыканиями (см. CONTRACT.md, раздел «Замыкания»).
 */
public final class Cell implements LispValue {
    private LispValue value;

    public Cell(LispValue value) {
        this.value = value;
    }

    public LispValue value() {
        return value;
    }

    public void setValue(LispValue value) {
        this.value = value;
    }

    @Override
    public String toString() {
        return "#<cell:" + value + ">";
    }
}