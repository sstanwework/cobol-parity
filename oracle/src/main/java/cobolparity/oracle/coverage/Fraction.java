package cobolparity.oracle.coverage;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Optional;

/** A number that loses nothing in a division. The denominator is greater than zero. */
record Fraction(BigInteger numerator, BigInteger denominator) {
    static Fraction of(BigDecimal number) {
        return new Fraction(number.unscaledValue(), BigInteger.TEN.pow(number.scale()));
    }

    Fraction plus(Fraction other) {
        return new Fraction(
                numerator.multiply(other.denominator).add(other.numerator.multiply(denominator)),
                denominator.multiply(other.denominator));
    }

    Fraction negated() {
        return new Fraction(numerator.negate(), denominator);
    }

    Fraction times(Fraction other) {
        return new Fraction(numerator.multiply(other.numerator), denominator.multiply(other.denominator));
    }

    /** Empty for a division by zero. */
    Optional<Fraction> dividedBy(Fraction other) {
        return switch (other.numerator.signum()) {
            case 0 -> Optional.empty();
            case 1 -> Optional.of(times(new Fraction(other.denominator, other.numerator)));
            default -> Optional.of(times(new Fraction(other.denominator.negate(), other.numerator.negate())));
        };
    }

    /** The number with this many decimal places, and the rest cut off. */
    BigDecimal cutTo(int places) {
        return new BigDecimal(numerator).divide(new BigDecimal(denominator), places, RoundingMode.DOWN);
    }
}
