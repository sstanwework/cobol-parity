package cobolparity.runtime;

import cobolparity.ir.NumericType;

/**
 * The bytes of a numeric field with the sign taken out of them.
 *
 * @param bytes one byte per digit position; a byte that is not a digit is still as it was stored
 * @param negative whether the field carries a negative sign, which a zero can do too
 */
record SignedDigits(byte[] bytes, boolean negative) {
    /** Added to the last digit of a negative number: {@code 0} to {@code 9} become {@code p} to {@code y}. */
    private static final int NEGATIVE = 0x40;

    /**
     * Reads a numeric field.
     *
     * <p>This can change the field. A last byte of a signed field that is neither a digit, a negative
     * digit nor a space becomes {@code 0} in storage, as it does in GnuCOBOL.
     */
    static SignedDigits read(Field field, NumericType type) {
        byte[] bytes = field.bytes();
        if (!type.signed()) {
            return new SignedDigits(bytes, false);
        }
        int last = bytes.length - 1;
        byte sign = bytes[last];
        if (isNegativeDigit(sign)) {
            bytes[last] = withoutSign(sign);
            return new SignedDigits(bytes, true);
        }
        if (!isDigit(sign) && sign != ' ') {
            bytes[last] = '0';
            field.storeLast((byte) '0');
        }
        return new SignedDigits(bytes, false);
    }

    /**
     * Puts a negative sign into the last of {@code digits}. GnuCOBOL sets a bit, so a byte that is not a
     * digit turns into another byte, or stays as it is.
     */
    static void markNegative(byte[] digits) {
        digits[digits.length - 1] |= NEGATIVE;
    }

    static boolean isDigit(byte b) {
        return b >= '0' && b <= '9';
    }

    /** Whether {@code b} is a digit that carries a negative sign. */
    static boolean isNegativeDigit(byte b) {
        return isDigit(withoutSign(b));
    }

    /** The digit that a negative digit stands for. */
    static byte withoutSign(byte negativeDigit) {
        return (byte) (negativeDigit - NEGATIVE);
    }

    /** Whether every byte is the digit zero. */
    static boolean areZeros(byte[] bytes) {
        for (byte b : bytes) {
            if (b != '0') {
                return false;
            }
        }
        return true;
    }
}
