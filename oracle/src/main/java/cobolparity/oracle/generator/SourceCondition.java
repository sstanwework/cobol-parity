package cobolparity.oracle.generator;

import java.util.List;
import java.util.Optional;

/**
 * A condition as it is written. What is left out stays left out: nothing here says which subject belongs to the 6 in
 * {@code A = 5 OR 6}.
 */
public sealed interface SourceCondition {

    /** The conditions this one is made of, from left to right. */
    List<SourceCondition> parts();

    /** This condition with other parts, as many as it has. */
    SourceCondition withParts(List<SourceCondition> parts);

    /** What this condition itself compares or tests, from left to right. */
    List<Formula> sides();

    /** This condition with other sides, as many as it has. */
    SourceCondition withSides(List<Formula> sides);

    /**
     * The shortest way to write an operator or a test. {@code IS NOT GREATER THAN} becomes {@code NOT >}. Nothing
     * that decides what it means goes: a {@code NOT} in front of the operator stays there.
     */
    static String shortest(String words) {
        String shorter = words.replaceAll("\\b(IS|TO|THAN)\\b", " ")
                .replaceAll("\\bEQUALS?\\b", "=")
                .replace("GREATER", ">")
                .replace("LESS", "<")
                .replaceAll(" +", " ")
                .strip();
        return shorter.replace(" OR =", "=");
    }

    /** A condition without other conditions in it. */
    sealed interface Simple extends SourceCondition {
        @Override
        default List<SourceCondition> parts() {
            return List.of();
        }

        @Override
        default SourceCondition withParts(List<SourceCondition> parts) {
            return this;
        }
    }

    /**
     * A comparison. Behind AND and OR it can do without its left side, and without its operator as well.
     *
     * @param operator in words or as a symbol, such as {@code IS NOT GREATER THAN}, or nothing
     */
    record Relation(Optional<Formula> left, String operator, Formula right) implements Simple {
        @Override
        public List<Formula> sides() {
            return left.map(side -> List.of(side, right)).orElse(List.of(right));
        }

        @Override
        public Relation withSides(List<Formula> sides) {
            return new Relation(left.map(side -> sides.getFirst()), operator, sides.getLast());
        }
    }

    /** A class or sign condition, such as {@code A IS NOT NUMERIC}. */
    record Test(Formula side, String words) implements Simple {
        @Override
        public List<Formula> sides() {
            return List.of(side);
        }

        @Override
        public Test withSides(List<Formula> sides) {
            return new Test(sides.getFirst(), words);
        }
    }

    /** A condition name. */
    record Name(String name) implements Simple {
        @Override
        public List<Formula> sides() {
            return List.of();
        }

        @Override
        public Name withSides(List<Formula> sides) {
            return this;
        }
    }

    /** {@code A = (B OR C)}. The parentheses are always there. */
    record Distributed(Formula left, String operator, SourceCondition inner) implements SourceCondition {
        @Override
        public List<SourceCondition> parts() {
            return List.of(inner);
        }

        @Override
        public Distributed withParts(List<SourceCondition> parts) {
            return new Distributed(left, operator, parts.getFirst());
        }

        @Override
        public List<Formula> sides() {
            return List.of(left);
        }

        @Override
        public Distributed withSides(List<Formula> sides) {
            return new Distributed(sides.getFirst(), operator, inner);
        }
    }

    /** A condition that has no sides of its own. */
    sealed interface Composed extends SourceCondition {
        @Override
        default List<Formula> sides() {
            return List.of();
        }

        @Override
        default SourceCondition withSides(List<Formula> sides) {
            return this;
        }
    }

    /** A NOT in front of a condition. */
    record Negated(SourceCondition inner) implements Composed {
        @Override
        public List<SourceCondition> parts() {
            return List.of(inner);
        }

        @Override
        public Negated withParts(List<SourceCondition> parts) {
            return new Negated(parts.getFirst());
        }
    }

    /** Parentheses that are written whether they are needed or not. */
    record Grouped(SourceCondition inner) implements Composed {
        @Override
        public List<SourceCondition> parts() {
            return List.of(inner);
        }

        @Override
        public Grouped withParts(List<SourceCondition> parts) {
            return new Grouped(parts.getFirst());
        }
    }

    /** @param operator {@code AND} or {@code OR} */
    record Joined(String operator, SourceCondition left, SourceCondition right) implements Composed {
        @Override
        public List<SourceCondition> parts() {
            return List.of(left, right);
        }

        @Override
        public Joined withParts(List<SourceCondition> parts) {
            return new Joined(operator, parts.getFirst(), parts.getLast());
        }
    }
}
