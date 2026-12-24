package cobolparity.oracle.coverage;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Program;
import cobolparity.runtime.Field;

/**
 * Finds the rules about the values that elementary items start with. An item in a table, in a redefinition or below a
 * group with a VALUE gets its start value in other ways, and is left out.
 */
final class ValueRules {
    private final Findings findings;
    private final State start;

    private ValueRules(State start, Findings findings) {
        this.findings = findings;
        this.start = start;
    }

    /** Call this when the first statement is about to run. @param start what the items hold then */
    static void find(Program program, State start, Findings findings) {
        ValueRules rules = new ValueRules(start, findings);
        State.elementaryItems(
                        program.workingStorage(),
                        item -> item.redefines() || !item.items().isEmpty() && item.value().isPresent())
                .forEach(rules::item);
    }

    private void addUnlessSame(Rule rule, DataReference item, byte[] otherwise) {
        findings.addUnlessSame(rule, start, item, otherwise);
    }

    private void item(State.Named named) {
        DataItem item = named.item();
        DataReference reference = named.reference();
        byte[] bytes = start.bytes(reference);
        DataType type = item.type();
        if (type instanceof NumericType number && number.signed()) {
            addUnlessSame(Rule.STORED_SIGN, reference, Bytes.withoutSign(bytes));
        }
        if (item.value().isEmpty()) {
            addUnlessSame(Rule.VALUE_NONE, reference, Otherwise.filled(type, Otherwise.isText(type) ? '0' : ' '));
            return;
        }
        switch (item.value().get()) {
            case AlphanumericLiteral literal -> {
                byte[] text = Otherwise.bytes(literal.value());
                if (Otherwise.isText(type)) {
                    addUnlessSame(Rule.VALUE_TEXT, reference, Otherwise.upToTheRight(text, type, ' '));
                } else {
                    addUnlessSame(
                            Rule.VALUE_TEXT_IN_NUMBER, reference, Otherwise.movedLiteral(Field.of(literal), type));
                }
            }
            case NumericLiteral literal -> number(item, reference, literal, bytes);
            case FigurativeConstant constant -> {
                if (Otherwise.isText(type)) {
                    addUnlessSame(Rule.VALUE_FIGURATIVE, reference,
                            Otherwise.filled(type, constant == FigurativeConstant.ZERO ? ' ' : '0'));
                }
            }
        }
    }

    private void number(DataItem item, DataReference reference, NumericLiteral literal, byte[] bytes) {
        byte[] digits = Otherwise.bytes(literal.digits());
        boolean negative = literal.sign() == NumericLiteral.Sign.MINUS;
        if (!(item.type() instanceof NumericType type)) {
            addUnlessSame(Rule.VALUE_NUMBER_IN_TEXT, reference, Otherwise.upToTheRight(digits, item.type(), '0'));
            if (negative) {
                byte[] signed = Otherwise.bytes("-" + literal.digits());
                addUnlessSame(Rule.VALUE_NUMBER_IN_TEXT, reference, Otherwise.fromTheLeft(signed, item.type()));
            }
            return;
        }
        if (!Bytes.losesDigits(digits, literal.scale(), type)) {
            return;
        }
        byte[] fromTheLeft = Otherwise.fromTheLeft(digits, type);
        addUnlessSame(Rule.VALUE_NUMBER, reference,
                Bytes.isNegativeDigit(Bytes.last(bytes))
                        ? Otherwise.withLast(fromTheLeft, Bytes.last(fromTheLeft) | 0x40)
                        : fromTheLeft);
        if (negative && type.signed()) {
            addUnlessSame(Rule.VALUE_SIGN, reference, Otherwise.withLast(bytes, Bytes.last(bytes) ^ 0x40));
        }
    }
}
