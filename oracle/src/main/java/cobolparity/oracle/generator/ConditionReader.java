package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceCondition.Distributed;
import cobolparity.oracle.generator.SourceCondition.Grouped;
import cobolparity.oracle.generator.SourceCondition.Joined;
import cobolparity.oracle.generator.SourceCondition.Name;
import cobolparity.oracle.generator.SourceCondition.Negated;
import cobolparity.oracle.generator.SourceCondition.Relation;
import cobolparity.oracle.generator.SourceCondition.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds out whether GnuCOBOL takes a condition, and what it compares with what.
 *
 * <p>From left to right it remembers the subject of the last comparison, which belongs to whatever comes without one.
 * When that happens to be inside parentheses, the result is often a surprise. {@code A = B OR (C AND D > E)} compares
 * D with C.
 */
final class ConditionReader {

    /** Two sides that are compared. */
    record Compared(Formula left, Formula right) {}

    /**
     * What a condition reads.
     *
     * @param signs the sides of sign conditions
     * @param classes the sides of class conditions
     * @param names the condition names
     * @param ignored sides that GnuCOBOL calculates and forgets about
     */
    record Found(
            List<Compared> compared,
            List<Formula> signs,
            List<Formula> classes,
            List<String> names,
            List<Formula> ignored) {

        Found() {
            this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        }
    }

    /** The condition has no meaning, or one that is not in the subset. */
    private static final class NotTaken extends RuntimeException {
        private static final long serialVersionUID = 1;
    }

    /** What has been read: either a value that still needs a subject and an operator, or a condition. */
    private sealed interface Part {
        record Value(Formula value) implements Part {}

        /**
         * @param comparison whether it is nothing but a comparison or a sign condition
         * @param joined whether there is an AND or OR in it, outside of NOT
         * @param zeroFirst whether it starts with {@code A IS ZERO}
         */
        record Truth(boolean comparison, boolean joined, boolean zeroFirst) implements Part {}
    }

    private static final Part.Truth PLAIN = new Part.Truth(false, false, false);
    private static final Part.Truth COMPARISON = new Part.Truth(true, false, false);

    private final Found found = new Found();
    /** The left side of the last comparison, if what follows can use it. */
    private Optional<Formula> subject = Optional.empty();

    private ConditionReader() {}

    /** What stands behind an IF, or where an EVALUATE expects a condition. Nothing if GnuCOBOL does not take it. */
    static Optional<Found> read(SourceCondition condition) {
        ConditionReader reader = new ConditionReader();
        try {
            return reader.read(condition, false) instanceof Part.Truth truth && !(truth.joined() && truth.zeroFirst())
                    ? Optional.of(reader.found)
                    : Optional.empty();
        } catch (NotTaken e) {
            return Optional.empty();
        }
    }

    /** @param joins whether an AND or OR stands directly in front */
    private Part read(SourceCondition written, boolean joins) {
        return switch (written.withParts(Printer.writtenParts(written))) {
            case Relation relation -> read(relation, joins);
            case Test test -> read(test);
            case Name name -> {
                found.names().add(name.name());
                yield PLAIN;
            }
            case Distributed distributed -> {
                subject = Optional.of(distributed.left());
                Part inner = read(distributed.inner(), false);
                Part result = inParentheses(inner);
                subject = Optional.of(distributed.left());
                // A condition stands for itself, whatever it should be compared with.
                found.ignored().add(distributed.left());
                yield result instanceof Part.Value value ? complete(value) : result;
            }
            case Grouped grouped -> inParentheses(read(grouped.inner(), false));
            case Negated negated -> {
                // GnuCOBOL takes one NOT for each comparison. In parentheses there can be another one.
                if (negated.inner() instanceof Negated || hasOwnNot(negated.inner())) {
                    throw new NotTaken();
                }
                // Directly behind NOT, it takes ZERO for a test.
                if (firstSide(negated.inner()).filter(ConditionReader::isZero).isPresent()) {
                    throw new NotTaken();
                }
                complete(read(negated.inner(), false));
                yield PLAIN;
            }
            case Joined joined -> read(joined, joins);
        };
    }

    private static boolean hasOwnNot(SourceCondition condition) {
        return switch (condition) {
            case Relation relation ->
                relation.operator().contains("NOT ") || relation.left().isEmpty() && !relation.operator().isEmpty();
            case Test test -> test.words().contains("NOT ");
            case Distributed distributed -> distributed.operator().contains("NOT ");
            default -> false;
        };
    }

    /** What a condition starts with, if it is something to compare. */
    private static Optional<Formula> firstSide(SourceCondition condition) {
        return condition instanceof Grouped grouped
                ? firstSide(grouped.inner())
                : condition.sides().stream().findFirst();
    }

    private static boolean isZero(Formula formula) {
        return formula instanceof Formula.Value value
                        && value.term() instanceof Term.Figurative constant && !constant.isSpace()
                || formula instanceof Formula.Grouped grouped && isZero(grouped.inner());
    }

    private Part read(Relation relation, boolean joins) {
        if (relation.operator().isEmpty()) {
            return new Part.Value(relation.right());
        }
        if (relation.left().isPresent()) {
            subject = relation.left();
        } else if (!joins) {
            throw new NotTaken();
        }
        compare(relation.right());
        return COMPARISON;
    }

    private Part read(Test test) {
        if (SourceCondition.shortest(test.words()).matches("(NOT )?(NUMERIC|ALPHABETIC.*)")) {
            found.classes().add(test.side());
            return PLAIN;
        }
        found.signs().add(test.side());
        return test.words().contains("NOT ")
                ? PLAIN
                : new Part.Truth(true, false, test.words().contains("ZERO"));
    }

    private Part read(Joined joined, boolean joins) {
        Part left = read(joined.left(), joins);
        if (left instanceof Part.Value value) {
            if (subject.isEmpty()) {
                throw new NotTaken();
            }
            if (joins) {
                left = complete(value);
            }
        }
        complete(read(joined.right(), true));
        // A value in front is completed last, so it gets the subject of what stands behind it.
        Part.Truth first = complete(left);
        return new Part.Truth(false, true, first.zeroFirst());
    }

    private Part inParentheses(Part part) {
        if (part instanceof Part.Truth truth && truth.comparison()) {
            // It is complete, and what follows cannot use its subject.
            subject = Optional.empty();
        }
        return part;
    }

    /** What a part stands for as a condition. A value is compared with the subject. */
    private Part.Truth complete(Part part) {
        return switch (part) {
            case Part.Truth truth -> truth;
            case Part.Value value -> {
                compare(value.value());
                yield COMPARISON;
            }
        };
    }

    private void compare(Formula right) {
        found.compared().add(new Compared(subject.orElseThrow(NotTaken::new), right));
    }
}
