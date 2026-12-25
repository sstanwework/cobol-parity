package cobolparity.oracle.coverage;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.engine.RunStoppedException;
import cobolparity.engine.WorkingStorage;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.GroupType;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operator;
import cobolparity.ir.Receiver;
import cobolparity.ir.Sender;
import cobolparity.ir.Statement;
import cobolparity.runtime.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Finds the rules about MOVE while a program runs. The rules are those of elementary items: a MOVE with a group on
 * either side copies bytes, and none of them applies.
 */
final class MoveRules extends RuleFinder {
    /** Text that MOVE reads as a number from its first to its last character. */
    private static final Pattern NUMBER = Pattern.compile(" *[+-]?[0-9 ,]*(\\.[0-9 ,]*)?");

    /**
     * For an item whose last value did not fit, the one that it comes from, with the bytes that it had. Anything stored
     * into its bytes since, through any name, ends that.
     */
    private final Map<DataReference, Field> uncut = new HashMap<>();
    private final Places places;
    private Move move;
    private boolean isMoveLookedAt;
    private int receiversDone;
    /** What the sender held before the first receiver was stored. */
    private Field atFirst;
    /** The sender where the MOVE found it, if it is an item. Its subscripts are literals, as are those below. */
    private DataReference sender;
    /** The receivers that are stored, each where the MOVE found it. */
    private final List<DataReference> receivers = new ArrayList<>();
    /** The receiver of the calculation that stores now, where it was found. */
    private DataReference calculated;

    // About the receiver that is being stored
    /** What the sender held before, if it is an item. */
    private Field from;
    private byte[] receiverBefore;
    private State beforeMove;
    private State now;
    private DataReference receiver;
    private DataType type;
    private byte[] stored;

    MoveRules(Findings findings) {
        super(findings);
        this.places = whatIf.places();
    }

    @Override
    void next(Statement statement, boolean isLookedAt) {
        if (statement instanceof Move next) {
            move = next;
            isMoveLookedAt = isLookedAt;
            receiversDone = 0;
            receivers.clear();
        }
    }

    @Override
    public void beforeMove(Sender written, DataReference to) {
        State before = now();
        if (receiversDone == 0) {
            sender = written instanceof DataReference item ? pinned(before, item) : null;
        }
        from = sender != null ? before.field(sender) : null;
        // The engine finds the receiver now.
        receiver = pinned(before, to);
        receivers.add(receiver);
        if (receiversDone == 0) {
            atFirst = from;
        } else if (copiesSender()) {
            from = atFirst;
        }
        receiverBefore = before.bytes(receiver);
        beforeMove = before;
    }

    /** A reference where it points now: the subscripts are read on a copy, so the items stay as they are. */
    private DataReference pinned(State state, DataReference reference) {
        return places.pinned(state.copy(), reference, Places.Reading.AS_THE_ENGINE).reference();
    }

    @Override
    public void afterMove(Sender written, DataReference to) {
        receiversDone++;
        now = now();
        type = now.field(receiver).type();
        stored = now.bytes(receiver);
        if (receiversDone > 1) {
            addUnlessSame(Rule.MOVE_SEVERAL, receiverBefore);
        }
        if (type instanceof NumericType number && number.signed()) {
            addUnlessSame(Rule.STORED_SIGN, Bytes.withoutSign(stored));
        }
        boolean group = type instanceof GroupType || from != null && from.type() instanceof GroupType;
        if (sender != null && !copiesSender() && isTextOverText(sender)) {
            overlapMoved(sender);
        }
        if (group && from != null) {
            groupMoved();
        } else if (group && written instanceof NumericLiteral number) {
            numberMovedToGroup(number);
        }
        if (!group) {
            switch (written) {
                case DataReference item -> itemMoved(sender);
                case AlphanumericLiteral text -> textMoved(text);
                case NumericLiteral number -> numberMoved(number);
                case FigurativeConstant constant -> addUnlessSame(
                        Rule.MOVE_FIGURATIVE,
                        Otherwise.filled(type, constant == FigurativeConstant.ZERO ? ' ' : '0'));
            }
        }
        if (group || sender == null) {
            uncut.remove(receiver);
        } else if (isMoveLookedAt
                && receiversDone == move.receivers().size()
                && Bytes.isSigned(atFirst)
                && Bytes.canBeNoDigit(Bytes.last(atFirst.bytes()))) {
            badSignMoved(sender);
        }
        forget(now, receiver, false);
    }

    /**
     * Forgets where the values of the items come from that share bytes with {@code stored}, which has just been stored.
     *
     * @param itself whether to forget it for {@code stored} too
     */
    private void forget(State state, DataReference stored, boolean itself) {
        Field target = state.field(stored);
        uncut.keySet().removeIf(item -> item.equals(stored) ? itself : sharesBytes(state, item, target));
    }

    private static boolean sharesBytes(State state, DataReference item, Field target) {
        try {
            return state.field(item).overlaps(target);
        } catch (RunStoppedException e) {
            // Its subscripts point outside its record by now. Nothing is known about it.
            return true;
        }
    }

    /**
     * The first receiver that needs the sign of the sender repairs it, and the next ones get the repaired one. So this
     * looks at all receivers together.
     */
    private void badSignMoved(DataReference sender) {
        State otherwise = now.copy();
        NumericType type = (NumericType) atFirst.type();
        Field unsigned = new Field(atFirst.bytes(), 0, new NumericType(type.digits(), type.scale(), false));
        for (DataReference to : receivers) {
            DataType toType = now.field(to).type();
            if (!to.equals(sender) && !toType.equals(type)) {
                otherwise.set(to, Otherwise.moved(unsigned, toType));
            }
        }
        findings.addIf(Rule.MOVE_BAD_SIGN, () -> matters(now, otherwise));
    }

    /** Whether each receiver gets a copy of the sender that the MOVE took before its first receiver. */
    private boolean copiesSender() {
        return WorkingStorage.copiesSender(move.sender(), move.receivers().size());
    }

    /** Whether the run ends in another way if the items hold something else behind the whole MOVE. */
    private boolean matters(State actual, State other) {
        return whatIf.matters(actual, whatIf.behind(move), other, whatIf.behind(move));
    }

    /** Adds the rule if the run ends in another way when the receiver gets something else. */
    private void addUnlessSame(Rule rule, byte[] otherwise) {
        if (!isMoveLookedAt) {
            return;
        }
        List<DataReference> left = move.receivers().subList(receiversDone, move.receivers().size());
        findings.addIf(rule, () -> matters(
                withOthersStored(now, left), withOthersStored(now.with(receiver, otherwise), left)));
    }

    /** The items when the MOVE has gone through its other receivers as well. */
    private State withOthersStored(State items, List<DataReference> receivers) {
        State done = items.copy();
        Optional<Field> copy = copiesSender() ? Optional.of(State.copy(atFirst)) : Optional.empty();
        receivers.forEach(to -> done.move(sender != null ? sender : move.sender(), copy, to));
        return done;
    }

    private void itemMoved(DataReference sender) {
        if (sender.equals(receiver)) {
            addUnlessSame(Rule.MOVE_TO_ITSELF, Otherwise.filled(type, Otherwise.isText(type) ? ' ' : '0'));
        }
        Field origin = uncut.get(sender);
        if (origin != null) {
            addUnlessSame(Rule.MOVE_CHAIN, Otherwise.moved(origin, type));
        }
        boolean cut = switch (from.type()) {
            case NumericType fromType -> type instanceof NumericType toType
                    ? numberToNumber(fromType, toType)
                    : numberToText();
            case DataType text -> type instanceof NumericType ? textToNumber() : textToText();
        };
        if (cut || origin != null) {
            uncut.put(receiver, origin != null ? origin : from);
        } else {
            uncut.remove(receiver);
        }
    }

    // Each of these returns whether something of the sender was lost.

    private boolean textToText() {
        byte[] text = from.bytes();
        addUnlessSame(Rule.MOVE_TEXT_TO_TEXT, Otherwise.upToTheRight(text, type, ' '));
        return !Bytes.ascii(text).stripTrailing().equals(Bytes.ascii(stored).stripTrailing());
    }

    private boolean numberToText() {
        byte[] bytes = from.bytes();
        byte[] digits = Bytes.isSigned(from) ? Bytes.withoutSign(bytes) : bytes;
        addUnlessSame(Rule.MOVE_NUMBER_TO_TEXT, Otherwise.upToTheRight(digits, type, ' '));
        byte[] withoutZeros = Otherwise.bytes(Bytes.ascii(digits).replaceFirst("^0+(?=.)", ""));
        addUnlessSame(Rule.MOVE_NUMBER_TO_TEXT, Otherwise.fromTheLeft(withoutZeros, type));
        if (Bytes.isSigned(from) && Bytes.isNegativeDigit(Bytes.last(bytes))) {
            addUnlessSame(Rule.MOVE_SIGNED_TO_TEXT, Otherwise.fromTheLeft(bytes, type));
        }
        return type.length() < bytes.length;
    }

    private boolean textToNumber() {
        String text = Bytes.ascii(from.bytes());
        byte[] zeros = Otherwise.filled(type, '0');
        boolean hasDigit = text.matches(".*[1-9].*");
        if (text.matches("[0-9]+")) {
            addUnlessSame(Rule.MOVE_DIGITS_IN_TEXT, Otherwise.fromTheLeft(from.bytes(), type));
            addUnlessSame(Rule.MOVE_DIGITS_IN_TEXT, Otherwise.upToTheRight(from.bytes(), type, '0'));
        } else if (NUMBER.matcher(text).matches()) {
            addUnlessSame(Rule.MOVE_SPELLED_NUMBER, zeros);
        } else if (hasDigit && Bytes.isZero(stored, 0, stored.length)) {
            addUnlessSame(Rule.MOVE_NO_NUMBER, Otherwise.upToTheRight(from.bytes(), type, '0'));
        } else {
            addUnlessSame(Rule.MOVE_UNTIL_FULL, zeros);
        }
        return false;
    }

    private boolean numberToNumber(NumericType fromType, NumericType toType) {
        byte[] bytes = from.bytes();
        boolean negative = fromType.signed() && Bytes.isNegativeDigit(Bytes.last(bytes));
        byte[] digits = negative ? Bytes.withoutSign(bytes) : bytes;
        boolean bad = !Bytes.ascii(digits).matches("[0-9]+");
        if (fromType.equals(toType)) {
            addUnlessSame(Rule.MOVE_EQUAL_PICTURES, Otherwise.throughAnotherPicture(from, toType));
            return false;
        }
        boolean highLost = Bytes.losesHighDigits(digits, fromType.scale(), toType);
        boolean decimalsLost = Bytes.losesDecimals(digits, fromType.scale(), toType);
        if (highLost && !bad) {
            addUnlessSame(Rule.MOVE_HIGH_DIGITS_LOST, receiverBefore);
        }
        int firstLost = digits.length - fromType.scale() + toType.scale();
        // A cut-off 5 or more is what rounding would show.
        if (decimalsLost && !bad && digits[firstLost] >= '5') {
            addUnlessSame(Rule.MOVE_DECIMALS_CUT, Otherwise.rounded(from, toType));
        }
        if (negative) {
            minusMoved(digits, toType);
        }
        badBytesMoved(fromType, toType, digits);
        return highLost || decimalsLost;
    }

    /** @param digits the digits of the sender without the sign */
    private void minusMoved(byte[] digits, NumericType toType) {
        byte[] withoutSign = Otherwise.moved(new Field(digits, 0, from.type()), toType);
        if (!toType.signed()) {
            addUnlessSame(Rule.MOVE_SIGN_DROPPED, Otherwise.withLast(stored, Bytes.last(stored) | 0x40));
        } else if (!Bytes.isNegativeDigit(Bytes.last(stored))) {
            addUnlessSame(Rule.MOVE_SIGN_BIT, withoutSign);
        } else {
            addUnlessSame(Rule.MOVE_SIGN_ALONG, withoutSign);
            if (Bytes.isZero(withoutSign, 0, withoutSign.length) && !Bytes.isZero(digits, 0, digits.length)) {
                addUnlessSame(Rule.MOVE_NEGATIVE_TO_ZERO, withoutSign);
            }
        }
    }

    private void badBytesMoved(NumericType fromType, NumericType toType, byte[] digits) {
        // How many places a digit moves to the right.
        int shift = (toType.digits() - toType.scale()) - (fromType.digits() - fromType.scale());
        byte[] otherDigits = stored.clone();
        for (int i = Math.max(0, -shift); i < Math.min(digits.length, stored.length - shift); i++) {
            boolean badSign = i == digits.length - 1 && fromType.signed() && Bytes.canBeNoDigit(digits[i]);
            if (!Bytes.isDigit(digits[i]) && !badSign) {
                otherDigits[i + shift] = digits[i] == ' ' || digits[i] == 0 ? digits[i] : (byte) '0';
            }
        }
        addUnlessSame(Rule.MOVE_BAD_DIGIT, otherDigits);
    }

    /** Whether text or a group goes into other text or another group that shares bytes with it. */
    private boolean isTextOverText(DataReference sender) {
        Field source = beforeMove.field(sender);
        Field target = beforeMove.field(receiver);
        return !(source.type() instanceof NumericType) && !(target.type() instanceof NumericType)
                && source.overlaps(target) && !source.isSameAs(target);
    }

    /** Without the rule, MOVE would copy the bytes one by one from the left, and read what it has just stored. */
    private void overlapMoved(DataReference sender) {
        State state = beforeMove.copy();
        Field source = state.field(sender);
        Field target = state.field(receiver);
        int count = Math.min(source.type().length(), target.type().length());
        for (int i = 0; i < count; i++) {
            byte[] bytes = target.bytes();
            bytes[i] = source.bytes()[i];
            target.store(bytes);
        }
        byte[] otherwise = target.bytes();
        Arrays.fill(otherwise, count, otherwise.length, (byte) ' ');
        boolean parts = sender.part().isPresent() || receiver.part().isPresent();
        addUnlessSame(parts ? Rule.MOVE_OVERLAP_PARTS : Rule.MOVE_OVERLAP_TEXT, otherwise);
    }

    /** Without the rule, a group would be moved as an alphanumeric item of its length, by the rules of those. */
    private void groupMoved() {
        Field text = new Field(from.bytes(), 0, asText(from.type()));
        addUnlessSame(Rule.GROUP_MOVE, Otherwise.moved(text, asText(type)));
    }

    private static DataType asText(DataType type) {
        return type instanceof GroupType group ? new AlphanumericType(group.length()) : type;
    }

    /** Without the rule, a signed literal would keep its sign in a short group, or lose it in a long one. */
    private void numberMovedToGroup(NumericLiteral literal) {
        if (literal.sign() == NumericLiteral.Sign.NONE) {
            return;
        }
        // A literal with decimal places never goes into a group: the front end rejects it.
        byte[] digits = Otherwise.bytes(literal.digits());
        boolean isLong = type.length() >= digits.length + 16;
        String sign = literal.sign() == NumericLiteral.Sign.MINUS ? "-" : "+";
        byte[] otherwise = isLong ? digits : Otherwise.bytes(sign + Bytes.ascii(digits));
        addUnlessSame(Rule.MOVE_LITERAL_TO_LONG_GROUP, Otherwise.fromTheLeft(otherwise, type));
    }

    private void textMoved(AlphanumericLiteral literal) {
        byte[] text = Otherwise.bytes(literal.value());
        if (!(type instanceof NumericType number)) {
            addUnlessSame(Rule.LITERAL_TEXT_TO_TEXT, receiverBefore);
            return;
        }
        if (literal.value().isBlank()) {
            addUnlessSame(Rule.LITERAL_BLANK, Otherwise.filled(type, '0'));
            return;
        }
        byte[] asItem = Otherwise.moved(Field.of(literal), type);
        if (!literal.value().matches("[0-9]+")) {
            if (number.scale() == 0) {
                addUnlessSame(Rule.LITERAL_TEXT_TO_WHOLE, asItem);
            } else {
                addUnlessSame(Rule.LITERAL_TEXT_TO_DECIMAL, Otherwise.upToTheRight(text, type, '0'));
            }
        }
        addUnlessSame(Rule.LITERAL_OR_ITEM, asItem);
    }

    private void numberMoved(NumericLiteral literal) {
        byte[] digits = Otherwise.bytes(literal.digits());
        boolean minus = literal.sign() == NumericLiteral.Sign.MINUS;
        if (!(type instanceof NumericType number)) {
            addUnlessSame(Rule.LITERAL_NUMBER_TO_TEXT, Otherwise.upToTheRight(digits, type, '0'));
            byte[] withoutZeros = Otherwise.bytes(literal.digits().replaceFirst("^0+(?=.)", ""));
            addUnlessSame(Rule.LITERAL_NUMBER_TO_TEXT, Otherwise.fromTheLeft(withoutZeros, type));
            if (minus) {
                byte[] signed = Otherwise.bytes("-" + literal.digits());
                addUnlessSame(Rule.LITERAL_NUMBER_TO_TEXT, Otherwise.fromTheLeft(signed, type));
            }
            return;
        }
        addUnlessSame(Rule.LITERAL_NUMBER, receiverBefore);
        byte[] plain = Bytes.withoutSign(stored);
        if (minus && number.signed() && Bytes.isZero(plain, 0, plain.length)) {
            addUnlessSame(Rule.STORED_NEGATIVE_ZERO, Otherwise.withLast(stored, Bytes.last(stored) ^ 0x40));
        }
    }

    // Arithmetic

    @Override
    public void beforeShortcut(Operator operator, Receiver receiver, Field field, Field operand) {
        State before = now();
        forget(before, pinned(before, receiver.item()), true);
    }

    @Override
    public void beforeStore(Receiver receiver, Field field, Optional<BigDecimal> result) {
        calculated = pinned(now(), receiver.item());
    }

    @Override
    public void afterStore(Receiver receiver, Field field, boolean sizeError) {
        forget(now(), calculated, true);
    }
}
