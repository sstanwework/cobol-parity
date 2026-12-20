package cobolparity.oracle.coverage;

import cobolparity.ir.NumericType;
import cobolparity.runtime.Field;
import java.nio.charset.StandardCharsets;

/** Questions about the bytes that items hold. */
final class Bytes {
    private Bytes() {}

    static boolean isDigit(byte b) {
        return b >= '0' && b <= '9';
    }

    static boolean isNegativeDigit(byte b) {
        return b >= 'p' && b <= 'y';
    }

    /** Whether the last byte of a signed item counts as 0 because it can be no digit. */
    static boolean canBeNoDigit(byte b) {
        return !isDigit(b) && !isNegativeDigit(b) && b != ' ';
    }

    /** Whether a signed item ends with a byte that is neither a digit nor a negative one. */
    static boolean hasBadSign(Field field) {
        byte last = last(field.bytes());
        return isSigned(field) && !isDigit(last) && !isNegativeDigit(last);
    }

    static byte last(byte[] bytes) {
        return bytes[bytes.length - 1];
    }

    static boolean isSigned(Field field) {
        return field.type() instanceof NumericType type && type.signed();
    }

    /** Whether there is nothing but the digit zero from {@code from} up to {@code to}. */
    static boolean isZero(byte[] bytes, int from, int to) {
        for (int i = Math.max(0, from); i < Math.min(to, bytes.length); i++) {
            if (bytes[i] != '0') {
                return false;
            }
        }
        return true;
    }

    /** The bytes of a signed number, with a plain digit in the last place if a negative one stands there. */
    static byte[] withoutSign(byte[] number) {
        byte[] bytes = number.clone();
        if (isNegativeDigit(last(bytes))) {
            bytes[bytes.length - 1] -= 0x40;
        }
        return bytes;
    }

    /** Whether a number has a byte that is no digit, and no negative one in the last place of a signed item. */
    static boolean hasBadByte(Field field) {
        for (byte b : isSigned(field) ? withoutSign(field.bytes()) : field.bytes()) {
            if (!isDigit(b)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The whole number in an item, without its decimal places.
     *
     * @param byDistance whether a byte that is no digit counts as its distance from the character 0, and not as 0
     */
    static long whole(Field field, boolean byDistance) {
        NumericType type = (NumericType) field.type();
        byte[] bytes = field.bytes();
        boolean negative = type.signed() && isNegativeDigit(last(bytes));
        byte[] digits = negative ? withoutSign(bytes) : bytes;
        long number = 0;
        for (int i = 0; i < type.digits() - type.scale(); i++) {
            number = number * 10 + (byDistance || isDigit(digits[i]) ? digits[i] - '0' : 0);
        }
        return negative ? -number : number;
    }

    /** Whether a receiver has no place for a digit in front that is not zero. */
    static boolean losesHighDigits(byte[] digits, int scale, NumericType to) {
        return !isZero(digits, 0, digits.length - scale - (to.digits() - to.scale()));
    }

    /** Whether a receiver has no place for a decimal place that is not zero. */
    static boolean losesDecimals(byte[] digits, int scale, NumericType to) {
        return !isZero(digits, digits.length - scale + to.scale(), digits.length);
    }

    static boolean losesDigits(byte[] digits, int scale, NumericType to) {
        return losesHighDigits(digits, scale, to) || losesDecimals(digits, scale, to);
    }

    static String ascii(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }
}
