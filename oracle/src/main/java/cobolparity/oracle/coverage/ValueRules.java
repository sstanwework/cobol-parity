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
import cobolparity.runtime.Move;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;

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
        tables(program, start, findings);
    }

    /**
     * Without the rule, a VALUE in a table would go into its first element only, and the other elements would start as
     * if there were none.
     */
    private static void tables(Program program, State start, Findings findings) {
        byte[] bytes = start.bytes();
        byte[] otherwise = bytes.clone();
        int recordStart = 0;
        int size = 0;
        // A record is as large as the largest of its items. Those that redefine it start with nothing of their own.
        for (DataItem item : program.workingStorage()) {
            if (!item.redefines()) {
                recordStart += size;
                size = 0;
                firstElementsOnly(item, otherwise, recordStart);
            }
            size = Math.max(size, item.type().length() * item.occurs().orElse(1));
        }
        addUnlessSame(Rule.GROUP_START_VALUES, start, otherwise, findings);
        redefinitions(program, start, findings);
    }

    private static void addUnlessSame(Rule rule, State start, byte[] otherwise, Findings findings) {
        if (!Arrays.equals(start.bytes(), otherwise)) {
            findings.addIf(rule, () -> findings.whatIf().matters(start, start.holding(otherwise)));
        }
    }

    /**
     * Without one rule, the VALUEs in redefinitions would be stored over the start of the item they redefine, one
     * redefinition after the other. Without the other, the bytes of a record behind its first item would be spaces
     * instead of binary zeros.
     */
    private static void redefinitions(Program program, State start, Findings findings) {
        byte[] withValues = start.bytes();
        byte[] withSpaces = start.bytes();
        int recordStart = 0;
        int firstSize = 0;
        int size = 0;
        for (DataItem item : program.workingStorage()) {
            int itemSize = item.type().length() * item.occurs().orElse(1);
            if (!item.redefines()) {
                Arrays.fill(withSpaces, recordStart + firstSize, recordStart + size, (byte) ' ');
                recordStart += size;
                firstSize = itemSize;
                size = 0;
            }
            size = Math.max(size, itemSize);
            storeValues(item, false, withValues, recordStart);
        }
        Arrays.fill(withSpaces, recordStart + firstSize, recordStart + size, (byte) ' ');
        addUnlessSame(Rule.REDEFINES, start, withValues, findings);
        addUnlessSame(Rule.REDEFINES_LARGER, start, withSpaces, findings);
    }

    /**
     * Stores the VALUE of each item in a redefinition, in every element of a table.
     *
     * @param at where this element of the item lies in {@code bytes}
     */
    private static void storeValues(DataItem item, boolean redefinition, byte[] bytes, int at) {
        boolean inside = redefinition || item.redefines();
        if (inside && item.value().isPresent()) {
            Field field = new Field(bytes, at, item.type());
            switch (item.value().get()) {
                case AlphanumericLiteral literal -> Move.placeText(Field.of(literal), field);
                case NumericLiteral literal -> Move.moveLiteral(Field.of(literal), field);
                case FigurativeConstant constant -> field.store(
                        Otherwise.filled(item.type(), constant == FigurativeConstant.ZERO ? '0' : ' '));
            }
            return;
        }
        for (DataItem inner : item.items()) {
            for (int i = 0; i < inner.occurs().orElse(1); i++) {
                int innerAt = at + inner.offset() - item.offset() + i * inner.type().length();
                storeValues(inner, inside, bytes, innerAt);
            }
        }
    }

    /** Each table with a VALUE in it gets the start without VALUE in its elements behind the first one. */
    private static void firstElementsOnly(DataItem item, byte[] bytes, int recordStart) {
        if (item.redefines()) {
            return;
        }
        if (item.occurs().orElse(1) > 1 && hasValue(item)) {
            byte[] element = withoutValue(item);
            for (int i = 1; i < item.occurs().getAsInt(); i++) {
                System.arraycopy(element, 0, bytes, recordStart + item.offset() + i * element.length, element.length);
            }
        }
        item.items().forEach(inner -> firstElementsOnly(inner, bytes, recordStart));
    }

    private static boolean hasValue(DataItem item) {
        return !item.redefines()
                && (item.value().isPresent() || item.items().stream().anyMatch(ValueRules::hasValue));
    }

    /** What one element of an item starts with without VALUE: spaces for text, zeros for numbers. */
    private static byte[] withoutValue(DataItem item) {
        if (item.items().isEmpty()) {
            return Otherwise.filled(item.type(), item.type() instanceof NumericType ? '0' : ' ');
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (DataItem inner : item.items()) {
            if (!inner.redefines()) {
                byte[] element = withoutValue(inner);
                for (int i = 0; i < inner.occurs().orElse(1); i++) {
                    bytes.writeBytes(element);
                }
            }
        }
        return bytes.toByteArray();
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
