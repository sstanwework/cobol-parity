package cobolparity.oracle.coverage;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataType;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.runtime.Field;
import java.util.List;

/** Finds the rules about the values that items start with. */
final class ValueRules {
    private final Findings findings;
    private final List<Statement> statements;
    private final State start;

    private ValueRules(Program program, State start, Findings findings) {
        this.findings = findings;
        this.statements = program.statements();
        this.start = start;
    }

    /** @param start what the items hold before the first statement */
    static void find(Program program, State start, Findings findings) {
        ValueRules rules = new ValueRules(program, start, findings);
        program.workingStorage().forEach(rules::item);
    }

    private void addUnlessSame(Rule rule, DataItem item, byte[] otherwise) {
        findings.addUnlessSame(rule, start, item.name(), otherwise, statements);
    }

    private void item(DataItem item) {
        byte[] bytes = start.bytes(item.name());
        DataType type = item.type();
        if (type instanceof NumericType number && number.signed()) {
            addUnlessSame(Rule.STORED_SIGN, item, Bytes.withoutSign(bytes));
        }
        if (item.value().isEmpty()) {
            addUnlessSame(Rule.VALUE_NONE, item, Otherwise.filled(type, Otherwise.isText(type) ? '0' : ' '));
            return;
        }
        switch (item.value().get()) {
            case AlphanumericLiteral literal -> {
                byte[] text = Otherwise.bytes(literal.value());
                if (Otherwise.isText(type)) {
                    addUnlessSame(Rule.VALUE_TEXT, item, Otherwise.upToTheRight(text, type, ' '));
                } else {
                    addUnlessSame(
                            Rule.VALUE_TEXT_IN_NUMBER, item, Otherwise.movedLiteral(Field.of(literal), type));
                }
            }
            case NumericLiteral literal -> number(item, literal, bytes);
            case FigurativeConstant constant -> {
                if (Otherwise.isText(type)) {
                    addUnlessSame(Rule.VALUE_FIGURATIVE, item,
                            Otherwise.filled(type, constant == FigurativeConstant.ZERO ? ' ' : '0'));
                }
            }
        }
    }

    private void number(DataItem item, NumericLiteral literal, byte[] bytes) {
        byte[] digits = Otherwise.bytes(literal.digits());
        boolean negative = literal.sign() == NumericLiteral.Sign.MINUS;
        if (!(item.type() instanceof NumericType type)) {
            addUnlessSame(Rule.VALUE_NUMBER_IN_TEXT, item, Otherwise.upToTheRight(digits, item.type(), '0'));
            if (negative) {
                byte[] signed = Otherwise.bytes("-" + literal.digits());
                addUnlessSame(Rule.VALUE_NUMBER_IN_TEXT, item, Otherwise.fromTheLeft(signed, item.type()));
            }
            return;
        }
        if (!Bytes.losesDigits(digits, literal.scale(), type)) {
            return;
        }
        byte[] fromTheLeft = Otherwise.fromTheLeft(digits, type);
        addUnlessSame(Rule.VALUE_NUMBER, item,
                Bytes.isNegativeDigit(Bytes.last(bytes))
                        ? Otherwise.withLast(fromTheLeft, Bytes.last(fromTheLeft) | 0x40)
                        : fromTheLeft);
        if (negative && type.signed()) {
            addUnlessSame(Rule.VALUE_SIGN, item, Otherwise.withLast(bytes, Bytes.last(bytes) ^ 0x40));
        }
    }
}
