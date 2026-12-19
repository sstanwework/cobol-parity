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

    private Numbers() {}

    /**
     * The number in a field, with the scale of its picture.
     *
     * <p>Reading a signed field can change its last byte, as {@link SignedDigits#read} says.
     */
    public static BigDecimal read(Field field) {
        NumericType type = numeric(field);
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
        SignedDigits number = SignedDigits.read(field, type);
        int value = 0;
        for (byte b : number.bytes()) {
            value = value * 10 + (type.signed() || SignedDigits.isDigit(b) ? b - '0' : 0);
        }
        return number.negative() ? -value : value;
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
