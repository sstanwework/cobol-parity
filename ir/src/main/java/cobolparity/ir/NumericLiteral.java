package cobolparity.ir;

import java.util.Objects;

/**
 * A numeric literal, kept digit by digit as it is written: {@code -01.50} has the sign
 * {@link Sign#MINUS}, the digits {@code 0150} and the scale 2.
 *
 * <p>A literal can also stand for the result of an operation on two others. Such a result has no zeros in front,
 * so it can have fewer digits than decimal places: 0.2 * 0.2 has the digits {@code 4} and the scale 2.
 *
 * @param sign the sign as written
 * @param digits every digit in source order, without sign and decimal point, at least one
 * @param scale how many decimal places there are
 */
public record NumericLiteral(Sign sign, String digits, int scale)
        implements Operand, InitialValue, Sender, Expression, Count {
    /** {@code 5} and {@code +5} are displayed differently, so a missing sign is not a plus. */
    public enum Sign {
        NONE,
        PLUS,
        MINUS
    }

    public NumericLiteral {
        Objects.requireNonNull(sign, "sign");
        if (!digits.matches("[0-9]+") || scale < 0) {
            throw new IllegalArgumentException("digits " + digits + ", scale " + scale);
        }
    }
}
