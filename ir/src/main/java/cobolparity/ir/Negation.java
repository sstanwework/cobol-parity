package cobolparity.ir;

import java.util.Objects;

/** A minus sign in front of an expression. The sign of a literal such as {@code -5} belongs to the literal. */
public record Negation(Expression operand) implements Expression {
    public Negation {
        Objects.requireNonNull(operand, "operand");
    }
}
