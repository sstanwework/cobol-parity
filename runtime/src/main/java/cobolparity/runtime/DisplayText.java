package cobolparity.runtime;

import cobolparity.ir.AlphanumericType;
import cobolparity.ir.GroupType;
import cobolparity.ir.NumericType;
import java.io.ByteArrayOutputStream;

/** The bytes {@code DISPLAY} writes for one operand. */
public final class DisplayText {
    /** What may stand after the decimal point besides digits. Everything else there is shown as zero. */
    private static final String KEPT_IN_FRACTION = ",+-/B";

    private DisplayText() {}

    /**
     * The text of one field. An alphanumeric field and a group are shown as they are stored. A numeric field is shown
     * with every digit of its picture, a decimal point if it has digits after one, and a sign in front if it is
     * signed. A binary zero in front of the point is left out, and one behind it is shown as {@code 0}.
     *
     * <p>Showing a signed field reads its sign, and that can change the field: a last byte that cannot be
     * a digit, with or without a sign, becomes zero in storage.
     */
    public static byte[] of(Field field) {
        return switch (field.type()) {
            case AlphanumericType type -> field.bytes();
            case NumericType type -> number(SignedDigits.read(field, type), type);
            case GroupType type -> field.bytes();
        };
    }

    private static byte[] number(SignedDigits number, NumericType type) {
        byte[] digits = number.bytes();
        int point = type.digits() - type.scale();
        ByteArrayOutputStream text = new ByteArrayOutputStream(digits.length + 2);
        if (type.signed()) {
            // Zero is never negative, but bytes that are not digits are not zero.
            text.write(number.negative() && !SignedDigits.areZeros(digits) ? '-' : '+');
        }
        for (int i = 0; i < digits.length; i++) {
            if (i == point) {
                text.write('.');
            }
            byte b = digits[i];
            if (i < point && b == 0) {
                continue;
            }
            if (i >= point && !SignedDigits.isDigit(b) && KEPT_IN_FRACTION.indexOf(b) < 0) {
                b = '0';
            }
            text.write(b == 'B' ? ' ' : b);
        }
        return text.toByteArray();
    }
}
