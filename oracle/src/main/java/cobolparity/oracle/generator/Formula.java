package cobolparity.oracle.generator;

import java.util.List;

/**
 * The right side of a COMPUTE, or one side of a comparison. The printer adds the parentheses that the grouping needs.
 */
public sealed interface Formula {

    /** The formulas this one is made of, from left to right. */
    List<Formula> parts();

    /** This formula with other parts, as many as it has. */
    Formula withParts(List<Formula> parts);

    /** @param term a number or an item, or any term if it is all there is on its side of a comparison */
    record Value(Term term) implements Formula {
        @Override
        public List<Formula> parts() {
            return List.of();
        }

        @Override
        public Value withParts(List<Formula> parts) {
            return this;
        }
    }

    /**
     * A sign that is an operator and not part of a number.
     *
     * @param sign {@code +} or {@code -}
     */
    record Signed(char sign, Formula operand) implements Formula {
        @Override
        public List<Formula> parts() {
            return List.of(operand);
        }

        @Override
        public Signed withParts(List<Formula> parts) {
            return new Signed(sign, parts.getFirst());
        }
    }

    /** @param operator {@code +}, {@code -}, {@code *} or {@code /} */
    record Operation(char operator, Formula left, Formula right) implements Formula {
        @Override
        public List<Formula> parts() {
            return List.of(left, right);
        }

        @Override
        public Operation withParts(List<Formula> parts) {
            return new Operation(operator, parts.getFirst(), parts.getLast());
        }
    }

    /** Parentheses that are written whether they are needed or not. */
    record Grouped(Formula inner) implements Formula {
        @Override
        public List<Formula> parts() {
            return List.of(inner);
        }

        @Override
        public Grouped withParts(List<Formula> parts) {
            return new Grouped(parts.getFirst());
        }
    }
}
