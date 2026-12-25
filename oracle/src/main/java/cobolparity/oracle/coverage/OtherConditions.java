package cobolparity.oracle.coverage;

import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.Picture;
import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceCondition.Distributed;
import cobolparity.oracle.generator.SourceCondition.Grouped;
import cobolparity.oracle.generator.SourceCondition.Joined;
import cobolparity.oracle.generator.SourceCondition.Negated;
import cobolparity.oracle.generator.SourceCondition.Relation;
import cobolparity.oracle.generator.SourceConditionName;
import cobolparity.oracle.generator.Term;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** How conditions would have to be written if they were read without one of the rules. */
final class OtherConditions {
    private OtherConditions() {}

    // The rules about comparing.

    /** An operator without its NOT, or without its OR EQUAL. */
    static SourceCondition plainOperator(SourceCondition condition) {
        Function<String, String> plain = operator ->
                operator.contains("NOT ") ? operator.replace("NOT ", "") : operator.replaceFirst(" OR .*", "");
        return switch (condition) {
            case Relation relation ->
                new Relation(relation.left(), plain.apply(relation.operator()), relation.right());
            case Distributed distributed ->
                new Distributed(distributed.left(), plain.apply(distributed.operator()), distributed.inner());
            default -> condition;
        };
    }

    static Term numberAsWritten(Picture item, Term other) {
        return item.text() && other instanceof Term.Number number ? new Term.Text(number.written(), '"') : other;
    }

    /**
     * A whole number that fits in a group as text of its digits as long as the group, which the group equals if it
     * holds the same number in digits: so the group is compared as a number would be.
     */
    static Term groupAsNumber(int length, Term other) {
        if (other instanceof Term.Number number && number.written().matches("[+]?[0-9]+")) {
            String digits = number.written().replace("+", "");
            if (digits.length() <= length) {
                return new Term.Text("0".repeat(length - digits.length()) + digits, '"');
            }
        }
        return other;
    }

    static Term shortFigurative(Picture item, Term other) {
        if (!(other instanceof Term.Figurative constant) || constant.isSpace() == item.text()) {
            return other;
        }
        return item.text() ? new Term.Text("0", '"') : new Term.Figurative("ZERO");
    }

    /** A literal that says the same and leaves the comparison to the program. */
    static Term shortEnough(Picture item, Term other) {
        if (item.text()) {
            return other;
        }
        return switch (other) {
            case Term.Text text when text.content().matches("0*[1-9][0-9]{" + item.whole() + ",}") ->
                new Term.Text(text.content() + " ", text.quote());
            // The lowest number that the item can hold.
            case Term.Number number when number.written().matches("-0*[1-9][0-9]{" + item.whole() + ",}([.].*)?") ->
                new Term.Number("-" + "9".repeat(item.whole())
                        + (item.scale() > 0 ? "." + "9".repeat(item.scale()) : item.whole() == 0 ? "0" : ""));
            default -> other;
        };
    }

    static SourceCondition otherSign(SourceCondition condition) {
        return switch (condition) {
            case SourceCondition.Test test when !test.words().matches(".*(NUMERIC|ALPHABETIC).*") ->
                new Negated(new Grouped(test));
            case Negated negated when negated.inner() instanceof Negated other -> other.inner();
            default -> condition;
        };
    }

    // The rules about conditions with several parts.

    static SourceCondition leftToRight(SourceCondition condition) {
        if (!(condition instanceof Joined joined)) {
            return condition;
        }
        if (joined.left() instanceof Negated first) {
            return new Negated(new Joined(joined.operator(), first.inner(), joined.right()));
        }
        if (joined.operator().equals("OR")
                && joined.right() instanceof Joined right
                && right.operator().equals("AND")) {
            return new Joined("AND", new Joined("OR", joined.left(), right.left()), right.right());
        }
        if (joined.operator().equals("AND") && joined.left() instanceof Grouped left
                && left.inner() instanceof Joined inner && inner.operator().equals("OR")) {
            return new Joined("OR", inner.left(), new Joined("AND", inner.right(), joined.right()));
        }
        if (joined.operator().equals("AND") && joined.right() instanceof Grouped right
                && right.inner() instanceof Joined inner && inner.operator().equals("OR")) {
            return new Joined("OR", new Joined("AND", joined.left(), inner.left()), inner.right());
        }
        return condition;
    }

    static SourceCondition withoutShortParts(SourceCondition condition) {
        return !(condition instanceof Joined joined) ? condition
                : isShort(joined.right()) ? joined.left()
                : isShort(joined.left()) ? joined.right()
                : condition;
    }

    private static boolean isShort(SourceCondition condition) {
        return condition instanceof Relation relation && relation.left().isEmpty()
                || condition instanceof Negated negated && isShort(negated.inner());
    }

    /** Carries on a NOT that is not carried on, and the other way round. */
    static final class OtherNot {
        private String operator = "";
        /** Whether the last comparison has a NOT in front. */
        private boolean negated;

        SourceCondition read(SourceCondition condition, boolean behindNot) {
            return switch (condition) {
                case Relation relation when !relation.operator().isEmpty() -> {
                    remember(relation.operator(), behindNot);
                    yield relation;
                }
                case Relation relation -> new Relation(relation.left(), otherOperator(), relation.right());
                case Distributed distributed -> {
                    remember(distributed.operator(), behindNot);
                    yield distributed;
                }
                case Negated not -> new Negated(read(not.inner(), true));
                default -> condition.withParts(
                        condition.parts().stream().map(part -> read(part, false)).toList());
            };
        }

        private void remember(String words, boolean behindNot) {
            operator = SourceCondition.shortest(words);
            negated = behindNot;
        }

        private String otherOperator() {
            return operator.startsWith("NOT ") ? operator.substring("NOT ".length())
                    : negated ? "NOT " + operator
                    : "";
        }
    }

    /** Gives every part the left side and the operator of the comparison that stands in front of it. */
    static final class InOrder {
        private Optional<Formula> subject = Optional.empty();
        private String operator = "";

        SourceCondition read(SourceCondition condition) {
            return switch (condition) {
                case Relation relation -> {
                    subject = relation.left().or(() -> subject);
                    operator = relation.operator().isEmpty() ? operator : relation.operator();
                    yield new Relation(subject, operator, relation.right());
                }
                case Distributed distributed -> {
                    subject = Optional.of(distributed.left());
                    operator = distributed.operator();
                    yield new Grouped(read(distributed.inner()));
                }
                default -> condition.withParts(condition.parts().stream().map(this::read).toList());
            };
        }
    }

    static SourceConditionName firstValue(SourceConditionName name, Picture picture) {
        SourceConditionName.Range first = name.values().getFirst();
        // A number can have a space only at the end of a range.
        boolean needsRange = !picture.text() && first.low() instanceof Term.Figurative constant && constant.isSpace();
        return name.withValues(
                List.of(needsRange ? first : new SourceConditionName.Range(first.low(), Optional.empty())));
    }
}
