package cobolparity.runtime;

import cobolparity.ir.AlphanumericType;
import cobolparity.ir.GroupType;
import cobolparity.ir.NumericType;
import java.util.Arrays;

/**
 * Storing one field into another, as GnuCOBOL's {@code MOVE} does.
 *
 * <p>Pairings that GnuCOBOL refuses to compile never get here: the front end rejects them.
 */
public final class Move {
    private Move() {}

    /**
     * {@code MOVE sender TO receiver} where the sender is a data item. If either is a group, the bytes are copied as
     * they are, without regard to the other side: a number goes into a group as it is stored, and a group into a number
     * as text that is not converted.
     *
     * <p>When the two share bytes and one is a number, GnuCOBOL's result is not certain, and this method must not be
     * called: see {@link #overlapsWithANumber}. Any other overlap gives the result of copying the sender first.
     */
    public static void move(Field sender, Field receiver) {
        switch (sender.type()) {
            case GroupType from -> placeLeft(sender.bytes(), receiver);
            case AlphanumericType from -> {
                switch (receiver.type()) {
                    case AlphanumericType to -> placeLeft(sender.bytes(), receiver);
                    case GroupType to -> placeLeft(sender.bytes(), receiver);
                    case NumericType to -> storeNumberWrittenAs(sender.bytes(), receiver, to);
                }
            }
            case NumericType from -> {
                switch (receiver.type()) {
                    case AlphanumericType to -> placeLeft(SignedDigits.read(sender, from).bytes(), receiver);
                    case GroupType to -> placeLeft(sender.bytes(), receiver);
                    case NumericType to -> {
                        if (from.equals(to)) {
                            // Equal pictures: the bytes are copied without being looked at.
                            receiver.store(sender.bytes());
                        } else {
                            alignAtPoint(SignedDigits.read(sender, from), from, receiver, to);
                        }
                    }
                }
            }
        }
    }

    /**
     * {@code MOVE sender TO receiver}, where the sender is a copy that the MOVE took before its first receiver. GnuCOBOL
     * then moves a number into a number as it does when their pictures differ, also when they are equal: a binary zero
     * arrives as 0, for example, where {@link #move} copies it.
     */
    public static void moveCopy(Field copy, Field receiver) {
        if (copy.type() instanceof NumericType from && receiver.type() instanceof NumericType to) {
            alignAtPoint(SignedDigits.read(copy, from), from, receiver, to);
        } else {
            move(copy, receiver);
        }
    }

    /**
     * Whether GnuCOBOL's result of {@code MOVE sender TO receiver} is not certain. That is so when the two share bytes
     * and one of them is a number, unless they are the same item: GnuCOBOL then clears the receiver before it has read
     * all of the sender. docs/adr/0008-records-and-tables.md shows examples.
     */
    public static boolean overlapsWithANumber(Field sender, Field receiver) {
        boolean number = sender.type() instanceof NumericType || receiver.type() instanceof NumericType;
        return number && sender.overlaps(receiver) && !sender.isSameAs(receiver);
    }

    /**
     * {@code MOVE literal TO receiver}. GnuCOBOL's compiler works out most moves of a literal itself, and
     * in four cases the result differs from moving an item with the same content: a literal of spaces
     * only, text moved to a whole number, a negative literal that ends up as zero, and a number moved to a
     * group, which gets its digits, and its sign only in a long group: see {@link #writtenForAGroup}.
     */
    public static void moveLiteral(Field literal, Field receiver) {
        if (literal.type() instanceof NumericType from && receiver.type() instanceof GroupType) {
            placeLeft(writtenForAGroup(literal, from, receiver.type().length()), receiver);
            return;
        }
        switch (literal.type()) {
            case AlphanumericType from -> {
                if (isBlank(literal.bytes())) {
                    moveSpaces(receiver);
                } else if (receiver.type() instanceof NumericType to && to.scale() == 0) {
                    placeRight(literal.bytes(), receiver);
                } else {
                    move(literal, receiver);
                }
            }
            case NumericType from -> {
                move(literal, receiver);
                if (receiver.type() instanceof NumericType to
                        && to.scale() == from.scale()
                        && SignedDigits.areZeros(SignedDigits.read(receiver, to).bytes())) {
                    // With equal scales, no negative zero is left behind.
                    moveZeros(receiver);
                }
            }
            case GroupType from -> throw new IllegalArgumentException("a literal is never a group");
        }
    }

    /**
     * What a numeric literal puts into a group. GnuCOBOL's compiler stores the digits itself, without the sign, unless
     * the group is at least 16 bytes longer than the digits. Then the literal is moved when the program runs, as it is
     * written, with its sign in front if it has one: {@code -4} gives {@code 4} in a group of 16 bytes and {@code -4}
     * in one of 17.
     */
    private static byte[] writtenForAGroup(Field literal, NumericType from, int length) {
        SignedDigits number = SignedDigits.read(literal, from);
        byte[] digits = number.bytes();
        if (!from.signed() || length < digits.length + 16) {
            return digits;
        }
        byte[] result = new byte[digits.length + 1];
        result[0] = (byte) (number.negative() ? '-' : '+');
        System.arraycopy(digits, 0, result, 1, digits.length);
        return result;
    }

    /** {@code MOVE SPACE TO receiver}. Also the start value of an alphanumeric item without VALUE. */
    public static void moveSpaces(Field receiver) {
        fill(receiver, ' ');
    }

    /** {@code MOVE ZERO TO receiver}. Also the start value of a numeric item without VALUE. */
    public static void moveZeros(Field receiver) {
        fill(receiver, '0');
    }

    /** {@code VALUE literal} with an alphanumeric literal, whatever the category of the item. */
    public static void placeText(Field literal, Field receiver) {
        placeLeft(literal.bytes(), receiver);
    }

    private static void fill(Field receiver, char c) {
        receiver.store(filled(receiver.type().length(), c));
    }

    private static byte[] filled(int length, char c) {
        byte[] result = new byte[length];
        Arrays.fill(result, (byte) c);
        return result;
    }

    /**
     * Whether GnuCOBOL's compiler stores a literal into an item of one byte itself, without looking at the length of a
     * reference modification: unless it is blank. A blank literal fills the part with spaces, as SPACE does.
     */
    public static boolean isStoredWithoutLength(Field literal) {
        return !isBlank(literal.bytes());
    }

    private static boolean isBlank(byte[] text) {
        for (byte b : text) {
            if (b != ' ') {
                return false;
            }
        }
        return true;
    }

    /** Starts at the left, cuts what does not fit on the right, and fills up with spaces. */
    private static void placeLeft(byte[] text, Field receiver) {
        byte[] result = filled(receiver.type().length(), ' ');
        System.arraycopy(text, 0, result, 0, Math.min(text.length, result.length));
        receiver.store(result);
    }

    /** Ends at the right, cuts what does not fit on the left, and fills up with zeros. */
    private static void placeRight(byte[] text, Field receiver) {
        byte[] result = filled(receiver.type().length(), '0');
        int count = Math.min(text.length, result.length);
        System.arraycopy(text, text.length - count, result, result.length - count, count);
        receiver.store(result);
    }

    /**
     * Copies digit by digit with the decimal points lined up. Positions the sender does not have become
     * zero, and digits the receiver has no room for are lost at either end. A space counts as zero, and so
     * does a binary zero, which a redefinition larger than its item has behind it. Any other byte is copied
     * as it is.
     */
    private static void alignAtPoint(SignedDigits sender, NumericType from, Field receiver, NumericType to) {
        byte[] digits = sender.bytes();
        byte[] result = filled(to.digits(), '0');
        int shift = (from.digits() - from.scale()) - (to.digits() - to.scale());
        for (int i = 0; i < result.length; i++) {
            int source = i + shift;
            if (source >= 0 && source < digits.length && digits[source] != ' ' && digits[source] != 0) {
                result[i] = digits[source];
            }
        }
        if (sender.negative() && to.signed()) {
            SignedDigits.markNegative(result);
        }
        receiver.store(result);
    }

    /**
     * Stores the number that {@code text} spells out, such as {@code "-12.5"}. Leading spaces, one sign in
     * front, one decimal point, and spaces and commas anywhere after that are understood. Any other
     * character makes the result zero, but only if it is reached. Reading stops when the receiver is full,
     * and digits that do not fit on the left are skipped together with whatever stands between them.
     */
    private static void storeNumberWrittenAs(byte[] text, Field receiver, NumericType to) {
        int pos = 0;
        while (pos < text.length && text[pos] == ' ') {
            pos++;
        }
        boolean negative = false;
        if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) {
            negative = text[pos] == '-';
            pos++;
        }

        int integerDigits = 0;
        for (int i = pos; i < text.length && text[i] != '.'; i++) {
            if (SignedDigits.isDigit(text[i])) {
                integerDigits++;
            }
        }
        int integerPlaces = to.digits() - to.scale();
        for (int excess = integerDigits - integerPlaces; excess > 0; pos++) {
            if (SignedDigits.isDigit(text[pos])) {
                excess--;
            }
        }

        byte[] result = filled(to.digits(), '0');
        int place = Math.max(0, integerPlaces - integerDigits);
        boolean pointSeen = false;
        for (; pos < text.length && place < result.length; pos++) {
            byte b = text[pos];
            if (SignedDigits.isDigit(b)) {
                result[place] = b;
                place++;
            } else if (b == '.' && !pointSeen) {
                pointSeen = true;
            } else if (b != ' ' && b != ',') {
                moveZeros(receiver);
                return;
            }
        }
        if (negative && to.signed()) {
            SignedDigits.markNegative(result);
        }
        receiver.store(result);
    }
}
