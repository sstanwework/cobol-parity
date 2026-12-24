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

    /** {@code MOVE sender TO receiver} where the sender is a data item. */
    public static void move(Field sender, Field receiver) {
        switch (sender.type()) {
            case AlphanumericType from -> {
                switch (receiver.type()) {
                    case AlphanumericType to -> placeLeft(sender.bytes(), receiver);
                    case GroupType to -> throw new IllegalArgumentException("not yet a group: " + to);
                    case NumericType to -> storeNumberWrittenAs(sender.bytes(), receiver, to);
                }
            }
            case NumericType from -> {
                switch (receiver.type()) {
                    case AlphanumericType to -> placeLeft(SignedDigits.read(sender, from).bytes(), receiver);
                    case GroupType to -> throw new IllegalArgumentException("not yet a group: " + to);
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
            case GroupType from -> throw new IllegalArgumentException("not yet a group: " + from);
        }
    }

    /**
     * {@code MOVE literal TO receiver}. GnuCOBOL's compiler works out most moves of a literal itself, and
     * in three cases the result differs from moving an item with the same content: a literal of spaces
     * only, text moved to a whole number, and a negative literal that ends up as zero.
     */
    public static void moveLiteral(Field literal, Field receiver) {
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
     * zero, and digits the receiver has no room for are lost at either end. A space counts as zero. Any
     * other byte is copied as it is.
     */
    private static void alignAtPoint(SignedDigits sender, NumericType from, Field receiver, NumericType to) {
        byte[] digits = sender.bytes();
        byte[] result = filled(to.digits(), '0');
        int shift = (from.digits() - from.scale()) - (to.digits() - to.scale());
        for (int i = 0; i < result.length; i++) {
            int source = i + shift;
            if (source >= 0 && source < digits.length && digits[source] != ' ') {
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
