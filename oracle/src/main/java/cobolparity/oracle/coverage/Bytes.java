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

    /** The bytes of a number, with a plain digit in the last place if a negative one stands there. */
    static byte[] withoutSign(Field field) {
        byte[] bytes = field.bytes();
        if (isSigned(field) && isNegativeDigit(last(bytes))) {
            bytes[bytes.length - 1] -= 0x40;
        }
        return bytes;
    }

    static String ascii(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }
}
