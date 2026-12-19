package cobolparity.ir;

import java.util.Objects;

/**
 * {@code DIVIDE dividend BY divisor GIVING quotient REMAINDER remainder}, or the same with {@code INTO}. The
 * remainder depends on how the quotient is stored, so this is not a {@link Compute} for each of the two.
 *
 * @param dividend a literal or an item
 * @param divisor a literal or an item
 * @param quotient the item that is stored first
 * @param remainder the item that is stored second; it can be the same one. It is never rounded
 * @param line the 1-based source line of the verb
 */
public record DivideWithRemainder(
        Expression dividend,
        Expression divisor,
        Receiver quotient,
        DataReference remainder,
        SizeErrorPhrases phrases,
        int line)
        implements ArithmeticStatement {
    public DivideWithRemainder {
        Objects.requireNonNull(dividend, "dividend");
        Objects.requireNonNull(divisor, "divisor");
        Objects.requireNonNull(quotient, "quotient");
        Objects.requireNonNull(remainder, "remainder");
        Objects.requireNonNull(phrases, "phrases");
    }
}
