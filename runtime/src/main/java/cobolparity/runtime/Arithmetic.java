package cobolparity.runtime;

import cobolparity.ir.NumericType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Calculating with exact decimals and storing the result. docs/adr/0005-exact-decimal-arithmetic.md gives the
 * reasons. Addition, subtraction and multiplication are those of {@link BigDecimal}: they lose nothing, and
 * give the result the same scale as GnuCOBOL does.
 *
 * <p>Where a method takes or returns an {@link Optional}, an empty one stands for the result of a division by
 * zero.
 */
public final class Arithmetic {
    /** The decimal places every division keeps. */
    private static final int DIVISION_PLACES = 38;

    /** The most digits a whole item can have to be added through the shortcut. */
    private static final int MAX_SHORTCUT_DIGITS = 9;

    private Arithmetic() {}

    /**
     * Divides and cuts the result towards zero. It keeps 38 decimal places, and more if the dividend has more of
     * them than the divisor.
     */
    public static Optional<BigDecimal> divide(BigDecimal dividend, BigDecimal divisor) {
        if (divisor.signum() == 0) {
            return Optional.empty();
        }
        if (dividend.signum() == 0) {
            return Optional.of(BigDecimal.ZERO);
        }
        int places = DIVISION_PLACES + Math.max(0, dividend.scale() - divisor.scale());
        return Optional.of(dividend.divide(divisor, places, RoundingMode.DOWN));
    }

    /**
     * What remains of {@code dividend} when {@code quotient} is stored in a receiver with {@code places} decimal
     * places. The quotient counts as cut to these places, also when the receiver gets a rounded one.
     */
    public static Optional<BigDecimal> remainder(
            BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient, int places) {
        return quotient.map(exact -> dividend.subtract(exact.setScale(places, RoundingMode.DOWN).multiply(divisor)));
    }

    /**
     * Stores a result in a numeric field. Decimal places that do not fit are cut off, or rounded with exact halves
     * going away from zero.
     *
     * @param protect whether the field keeps its old bytes when the result has too many digits. If not, the
     *     high-order digits are lost
     * @return whether there was a size error: the result had too many digits, or there was no result. Without a
     *     result the field keeps its old bytes
     */
    public static boolean store(Optional<BigDecimal> result, Field receiver, boolean rounded, boolean protect) {
        if (result.isEmpty()) {
            return true;
        }
        NumericType type = Numbers.numeric(receiver);
        BigDecimal value = result.get().setScale(type.scale(), rounded ? RoundingMode.HALF_UP : RoundingMode.DOWN);
        String digits = value.unscaledValue().abs().toString();
        boolean tooLarge = digits.length() > type.digits();
        if (!tooLarge || !protect) {
            Move.move(number(digits, type, value.signum() < 0), receiver);
        }
        return tooLarge;
    }

    /** A field with these digits, filled up with zeros so that it has at least as many as {@code receiver}. */
    private static Field number(String digits, NumericType receiver, boolean negative) {
        String all = "0".repeat(Math.max(0, receiver.digits() - digits.length())) + digits;
        byte[] bytes = all.getBytes(StandardCharsets.US_ASCII);
        if (negative) {
            SignedDigits.markNegative(bytes);
        }
        return new Field(bytes, 0, new NumericType(bytes.length, receiver.scale(), true));
    }

    /**
     * Whether GnuCOBOL adds an item of this type to another one, or subtracts it, through its shortcut for small
     * whole numbers. It does so only if nothing is to be rounded and no size error is to be reported.
     */
    public static boolean hasShortcut(NumericType operand) {
        return operand.scale() == 0 && operand.digits() <= MAX_SHORTCUT_DIGITS;
    }

    /** Whether GnuCOBOL takes the shortcut for a literal of this value. */
    public static boolean hasShortcut(BigDecimal literal) {
        return literal.scale() == 0
                && literal.compareTo(BigDecimal.valueOf(Integer.MIN_VALUE)) >= 0
                && literal.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0;
    }

    /** Adds a small whole number, an item or a literal. An item is read in the shortcut's own way. */
    public static void addWhole(Field receiver, Field operand) {
        addWhole(receiver, Numbers.readWhole(operand));
    }

    /** Subtracts a small whole number, an item or a literal. */
    public static void subtractWhole(Field receiver, Field operand) {
        subtractWhole(receiver, Numbers.readWhole(operand));
    }

    /** Adds a small whole number. Adding zero does nothing, so bytes that are not digits stay. */
    static void addWhole(Field receiver, int number) {
        if (number != 0) {
            store(Optional.of(Numbers.read(receiver).add(BigDecimal.valueOf(number))), receiver, false, false);
        }
    }

    /**
     * Subtracts a small whole number by adding the opposite. The lowest {@code int} has none: negating it gives
     * the same number again, here as in GnuCOBOL. So this adds -2147483648 where it should subtract it.
     */
    static void subtractWhole(Field receiver, int number) {
        addWhole(receiver, -number);
    }
}
