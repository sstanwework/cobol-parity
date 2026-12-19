package cobolparity.ir;

import java.util.Objects;

/**
 * An operation on two expressions. It is never one on two literals that GnuCOBOL's compiler would work out: the
 * front end has put the result in its place.
 *
 * @param left the augend, minuend, multiplicand or dividend
 * @param right the addend, subtrahend, multiplier or divisor
 */
public record Operation(Operator operator, Expression left, Expression right) implements Expression {
    public Operation {
        Objects.requireNonNull(operator, "operator");
        Objects.requireNonNull(left, "left");
        Objects.requireNonNull(right, "right");
    }
}
