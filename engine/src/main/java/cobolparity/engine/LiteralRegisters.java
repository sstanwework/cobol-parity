package cobolparity.engine;

import cobolparity.ir.NumericLiteral;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * The numeric literals that stand on the right side of an operation.
 *
 * <p>GnuCOBOL keeps each of them in a register for the whole run. To add two numbers, or to subtract one from the
 * other, it gives them the same number of decimal places. This changes the register for good. The literal has the
 * same value afterwards, but more decimal places, and those decide how many a later division keeps.
 *
 * <p>Two literals share a register if they have the same sign, the same digits and the same scale.
 */
final class LiteralRegisters {
    private final Map<NumericLiteral, Integer> places = new HashMap<>();

    /** {@code number}, the value of the literal, with the decimal places that it has by now. */
    BigDecimal withPlaces(NumericLiteral literal, BigDecimal number) {
        return number.setScale(Math.max(number.scale(), places.getOrDefault(literal, 0)));
    }

    /** Registers of their own with the same places. */
    LiteralRegisters copy() {
        LiteralRegisters copy = new LiteralRegisters();
        copy.places.putAll(places);
        return copy;
    }

    /** The literal is added to a number with this many decimal places, or subtracted from it. */
    void linedUpWith(NumericLiteral literal, int scale) {
        places.merge(literal, scale, Math::max);
    }
}
