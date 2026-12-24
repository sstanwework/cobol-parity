package cobolparity.runtime;

import cobolparity.ir.NumericType;
import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * The numbers that numeric fields hold, read as GnuCOBOL's arithmetic reads them. For digits there is only
 * one way to do that. Bytes that are not digits count as something too, and what that is depends on which of
 * the two methods reads them.
 */
public final class Numbers {
    /** The most digits GnuCOBOL collects in a 64-bit integer. Longer numbers take another way. */
    private static final int MAX_SHORT_DIGITS = 19;

    /** The most digits in front of the point for GnuCOBOL's shortcut behind {@code DEPENDING ON}. */
    private static final int MAX_CHOICE_DIGITS = 9;

    private Numbers() {}

    /**
     * The number in a field, with the scale of its picture.
     *
     * <p>A field whose first byte is a binary zero is minus ten to the power of its length, and one whose first byte
     * is {@code 0xFF} is plus that, whatever the other bytes are: GnuCOBOL takes them for the lowest and the highest
     * value. Its sign is not read then. Otherwise reading a signed field can change its last byte, as
     * {@link SignedDigits#read} says.
     */
    public static BigDecimal read(Field field) {
        NumericType type = numeric(field);
        byte first = field.bytes()[0];
        if (first == 0 || first == (byte) 0xFF) {
            BigInteger power = BigInteger.TEN.pow(type.length());
            return new BigDecimal(first == 0 ? power.negate() : power, type.scale());
        }
        SignedDigits number = SignedDigits.read(field, type);
        byte[] digits = number.bytes();
        int start = 0;
        while (start < digits.length - 1 && lowHalf(digits[start]) == 0) {
            start++;
        }
        BigInteger value = digits.length - start <= MAX_SHORT_DIGITS
                ? shortNumber(digits, start)
                : longNumber(digits, start);
        return new BigDecimal(number.negative() ? value.negate() : value, type.scale());
    }

    /**
     * The number in a field without decimal places, as the shortcut for adding small whole numbers reads it.
     * In an unsigned field, a byte that is not a digit counts as zero. In a signed one it counts as its
     * distance from the character {@code 0}, in 32 bits.
     */
    static int readWhole(Field field) {
        NumericType type = numeric(field);
        if (!type.signed()) {
            return digitsOnly(field.bytes(), type.digits());
        }
        return (int) readInteger(field);
    }

    /**
     * The number in a field without decimal places, as a loop counts with it. Each byte counts as its distance from the
     * character {@code 0}, in 64 bits. So a number of 20 or more digits can turn into another one.
     *
     * <p>Reading a signed field can change its last byte, as {@link SignedDigits#read} says.
     */
    public static long readInteger(Field field) {
        SignedDigits number = SignedDigits.read(field, numeric(field));
        long value = distances(number.bytes(), number.bytes().length);
        return number.negative() ? -value : value;
    }

    /**
     * The number in a field without decimal places, as GnuCOBOL reads a plain item that stands as a subscript or as the
     * start of a reference modification. Each byte counts as its distance from the character {@code 0}, and the number
     * keeps its lower 32 bits. So {@code " 3"} is -157 in any field.
     *
     * <p>Reading a signed field can change its last byte, as {@link SignedDigits#read} says.
     */
    public static int readSubscript(Field field) {
        return (int) readInteger(field);
    }

    /**
     * The number in a table element that stands alone as a subscript or as the start of a reference modification.
     * GnuCOBOL reads it as if it had a sign, whether it has one or not: its last byte is a digit, a negative digit or a
     * space, and any other byte there turns into the digit zero, in the element too. Each byte counts as its distance
     * from the character {@code 0}, and the number keeps its lower 32 bits. So {@code "1)"} is 10, and {@code "1q"} is
     * -11 in any element.
     */
    public static int readElementSubscript(Field field) {
        NumericType type = numeric(field);
        SignedDigits number = SignedDigits.read(field, new NumericType(type.digits(), type.scale(), true));
        long value = distances(number.bytes(), number.bytes().length);
        return (int) (number.negative() ? -value : value);
    }

    /**
     * The number in a field, as {@code GO TO ... DEPENDING ON} reads it: without its decimal places and in 32 bits. In
     * an unsigned field with one to nine digits in front of its point, a byte that is not a digit counts as zero. In
     * any other field it counts as its distance from the character {@code 0}, and reading a signed one can change its
     * last byte.
     *
     * <p>A subscript or a start that is an item plus or minus a literal reads the item in the same way, and so does a
     * length, with or without a literal.
     */
    public static int readChoice(Field field) {
        NumericType type = numeric(field);
        int whole = type.digits() - type.scale();
        if (!type.signed() && whole > 0 && whole <= MAX_CHOICE_DIGITS) {
            return digitsOnly(field.bytes(), whole);
        }
        SignedDigits number = SignedDigits.read(field, type);
        int value = (int) distances(number.bytes(), whole);
        return number.negative() ? -value : value;
    }

    /** The number in the first bytes, where a byte that is not a digit counts as zero. */
    private static int digitsOnly(byte[] bytes, int count) {
        int value = 0;
        for (int i = 0; i < count; i++) {
            value = value * 10 + (SignedDigits.isDigit(bytes[i]) ? bytes[i] - '0' : 0);
        }
        return value;
    }

    /** The number in the first bytes, where each one counts as its distance from the character {@code 0}. */
    static long distances(byte[] bytes, int count) {
        long value = 0;
        for (int i = 0; i < count; i++) {
            value = value * 10 + (bytes[i] - '0');
        }
        return value;
    }

    /** Each byte counts as its distance from the character {@code 0}, in 64 bits without a sign. */
    private static BigInteger shortNumber(byte[] digits, int start) {
        long value = 0;
        for (int i = start; i < digits.length; i++) {
            value = value * 10 + (digits[i] - '0');
        }
        return new BigInteger(Long.toUnsignedString(value));
    }

    /** Only the lower half of each byte counts. */
    private static BigInteger longNumber(byte[] digits, int start) {
        StringBuilder text = new StringBuilder();
        for (int i = start; i < digits.length; i++) {
            int digit = lowHalf(digits[i]);
            if (digit > 9) {
                // GnuCOBOL goes on with the result of an earlier calculation here. The front end rejects
                // every program in which this could happen.
                throw new IllegalStateException(
                        "byte 0x" + Integer.toHexString(digits[i]) + " in a number of " + digits.length + " digits");
            }
            text.append(digit);
        }
        return new BigInteger(text.toString());
    }

    private static int lowHalf(byte b) {
        return b & 0x0F;
    }

    static NumericType numeric(Field field) {
        if (field.type() instanceof NumericType type) {
            return type;
        }
        throw new IllegalArgumentException("not a numeric field: " + field.type());
    }
}
