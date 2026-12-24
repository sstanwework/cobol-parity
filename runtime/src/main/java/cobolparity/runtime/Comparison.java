package cobolparity.runtime;

import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import java.math.BigDecimal;
import java.util.Arrays;

/**
 * Comparing two fields, or a numeric field with a numeric literal. Every result is negative, zero or positive, as the
 * left side is less than, equal to or greater than the right one.
 *
 * <p>Two numbers are compared by their value. As long as all bytes are digits there is only one way to do that. For
 * other bytes it matters how long the fields are and which of them is left, and reading a signed field can change its
 * last byte, as {@link SignedDigits#read} says. docs/adr/0006-conditions.md lists the ways.
 */
public final class Comparison {
    /** The most digits a whole item can have to be read as a 64-bit integer. */
    private static final int MAX_INTEGER_DIGITS = 18;

    private Comparison() {}

    /**
     * Compares the fields as numbers if both are numeric. Otherwise both are texts, and the shorter one counts as if it
     * had spaces behind it. The text of a numeric field is its digits, without a sign and a decimal point.
     *
     * <p>For texts, GnuCOBOL takes the sign out of the last byte of a signed field in storage, on both sides, compares
     * the bytes, and then puts the sign back. So a text that shares that byte, as a part of the number or a group around
     * it does, is compared with the digit there, or with the {@code 0} that a bad sign has become.
     */
    public static int compare(Field left, Field right) {
        if (left.type() instanceof NumericType leftType && right.type() instanceof NumericType rightType) {
            return numbers(left, leftType, right, rightType);
        }
        int leftSign = takeSignOut(left);
        int rightSign = takeSignOut(right);
        int result = texts(left.bytes(), right.bytes());
        putSignBack(left, leftSign);
        putSignBack(right, rightSign);
        return result;
    }

    /**
     * Takes a negative sign out of the last byte of a signed field in storage, and repairs a bad one there for good.
     *
     * @return the byte to put back, or -1 if there is none
     */
    private static int takeSignOut(Field field) {
        if (!(field.type() instanceof NumericType type) || !type.signed()) {
            return -1;
        }
        if (!SignedDigits.read(field, type).negative()) {
            return -1;
        }
        byte[] bytes = field.bytes();
        byte sign = bytes[bytes.length - 1];
        field.storeLast(SignedDigits.withoutSign(sign));
        return sign & 0xFF;
    }

    private static void putSignBack(Field field, int sign) {
        if (sign >= 0) {
            field.storeLast((byte) sign);
        }
    }

    /** Compares a numeric field with a literal behind it. */
    public static int compare(Field left, NumericLiteral right) {
        NumericType type = Numbers.numeric(left);
        BigDecimal literal = value(right);
        if (isInteger(type) && isInteger(literal)) {
            return integers(left, type, literal.longValueExact());
        }
        return Numbers.read(left).compareTo(literal);
    }

    /** Compares a numeric field with a literal in front of it. */
    public static int compare(NumericLiteral left, Field right) {
        NumericType type = Numbers.numeric(right);
        BigDecimal number = isInteger(type) ? BigDecimal.valueOf(Numbers.readInteger(right)) : Numbers.read(right);
        return value(left).compareTo(number);
    }

    private static int numbers(Field left, NumericType leftType, Field right, NumericType rightType) {
        if (!leftType.signed() && leftType.equals(rightType)) {
            return texts(left.bytes(), right.bytes());
        }
        if (!isInteger(rightType)) {
            return Numbers.read(left).compareTo(Numbers.read(right));
        }
        long integer = Numbers.readInteger(right);
        if (isInteger(leftType)) {
            return integers(left, leftType, integer);
        }
        return Numbers.read(left).compareTo(BigDecimal.valueOf(integer));
    }

    private static boolean isInteger(NumericType type) {
        return type.scale() == 0 && type.digits() <= MAX_INTEGER_DIGITS;
    }

    /** Whether a literal is an integer of 64 bits. */
    private static boolean isInteger(BigDecimal literal) {
        return literal.scale() == 0 && literal.unscaledValue().bitLength() < Long.SIZE;
    }

    /**
     * Compares a whole field with an integer behind it. The field keeps its bytes. A last byte of a signed field that
     * can be no digit, a space too, counts as zero. An unsigned field is greater than any negative number, even if its
     * bytes count as less.
     */
    private static int integers(Field left, NumericType type, long right) {
        byte[] bytes = left.bytes();
        if (!type.signed()) {
            return right < 0 ? 1 : Long.compare(Numbers.distances(bytes, bytes.length), right);
        }
        int last = bytes.length - 1;
        long value = Numbers.distances(bytes, last) * 10;
        if (SignedDigits.isDigit(bytes[last])) {
            value += bytes[last] - '0';
        } else if (SignedDigits.isNegativeDigit(bytes[last])) {
            value = -(value + SignedDigits.withoutSign(bytes[last]) - '0');
        }
        return Long.compare(value, right);
    }

    private static BigDecimal value(NumericLiteral literal) {
        return Numbers.read(Field.of(literal));
    }

    /** Compares character by character, by their codes. */
    private static int texts(byte[] left, byte[] right) {
        int length = Math.max(left.length, right.length);
        return Arrays.compareUnsigned(padded(left, length), padded(right, length));
    }

    private static byte[] padded(byte[] text, int length) {
        byte[] padded = Arrays.copyOf(text, length);
        Arrays.fill(padded, text.length, length, (byte) ' ');
        return padded;
    }
}
