package cobolparity.oracle.generator;

import cobolparity.oracle.generator.ConditionReader.Compared;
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
 * Draws conditions, the subjects of EVALUATE and the objects of WHEN. What is compared is often nearly equal, so that
 * more than one branch can be the one that runs.
 */
final class ConditionGenerator {
    private static final int ATTEMPTS = 20;
    /** GnuCOBOL's limit. */
    private static final int MAX_SUBJECTS = 31;

    private static final List<String> EQUAL = List.of("=", "=", "=", "EQUAL", "EQUAL TO", "EQUALS", "EQUALS TO");
    private static final List<String> GREATER = List.of(">", ">", ">", "GREATER", "GREATER THAN");
    private static final List<String> LESS = List.of("<", "<", "<", "LESS", "LESS THAN");
    /** What makes "greater or equal" of the words for "greater". */
    private static final List<String> OR_EQUAL =
            List.of("OR EQUAL", "OR EQUAL TO", "OR EQUALS", "OR EQUALS TO", "OR =");
    private static final List<String> CLASSES =
            List.of("NUMERIC", "NUMERIC", "NUMERIC", "ALPHABETIC", "ALPHABETIC-LOWER", "ALPHABETIC-UPPER");
    private static final List<String> SIGNS = List.of("POSITIVE", "NEGATIVE", "ZERO", "ZEROS", "ZEROES");

    private final Choices choices;
    private final NumberChoices literals;
    private final Limits limits;
    private final CalculationGenerator calculations;
    private final List<SourceItem> items;
    private final List<SourceItem> numbers;
    /** The last left side that was drawn. What has none is mostly drawn to fit to it. */
    private Formula subject;

    /** @param numbers those of the items that are numeric */
    ConditionGenerator(
            Choices choices,
            NumberChoices literals,
            Limits limits,
            CalculationGenerator calculations,
            List<SourceItem> items,
            List<SourceItem> numbers) {
        this.choices = choices;
        this.literals = literals;
        this.limits = limits;
        this.calculations = calculations;
        this.items = items;
        this.numbers = numbers;
    }

    /** A condition for IF, WHEN or EVALUATE. There has to be an item. */
    SourceCondition condition() {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            SourceCondition drawn = drawn(parts(), true);
            if (limits.allowCondition(drawn)) {
                return drawn;
            }
        }
        // This can be asked of every item.
        return new Test(item(choices.pick(items)), "NUMERIC");
    }

    private int parts() {
        return switch (choices.below(20)) {
            case 0 -> choices.between(5, 12);
            case 1, 2, 3 -> choices.between(3, 4);
            case 4, 5, 6, 7, 8 -> 2;
            default -> 1;
        };
    }

    /**
     * A condition that may be out of the subset.
     *
     * @param parts how many comparisons or tests are in it
     * @param first whether nothing stands in front of it that has a subject
     */
    private SourceCondition drawn(int parts, boolean first) {
        SourceCondition condition;
        if (parts == 1) {
            condition = first || choices.oneIn(2) ? single() : shortened();
        } else if (choices.oneIn(6)) {
            condition = distributed(parts);
        } else {
            int left = choices.between(1, parts - 1);
            condition = new Joined(
                    choices.oneIn(2) ? "AND" : "OR", drawn(left, first), drawn(parts - left, false));
        }
        if (choices.oneIn(12)) {
            condition = new Grouped(condition);
        }
        if (choices.oneIn(9)) {
            condition = new Negated(condition);
            return choices.oneIn(6) ? new Negated(condition) : condition;
        }
        return condition;
    }

    /** A comparison without its subject, or without its operator as well. */
    private SourceCondition shortened() {
        return new Relation(Optional.empty(), choices.oneIn(3) ? operator() : "", otherSide(subject));
    }

    /** A subject and an operator for everything in a pair of parentheses. */
    private SourceCondition distributed(int parts) {
        Formula left = side();
        subject = left;
        return new Distributed(left, operator(), new Joined(
                choices.oneIn(2) ? "AND" : "OR",
                new Relation(Optional.empty(), "", otherSide(left)),
                drawn(parts - 1, false)));
    }

    /** One comparison, test or condition name. */
    SourceCondition single() {
        return switch (choices.below(16)) {
            case 0, 1 -> new Test(item(choices.pick(items)), words(CLASSES));
            case 2, 3 -> new Test(
                    !numbers.isEmpty() && choices.oneIn(3)
                            ? calculations.shortFormula(choices.pick(numbers).picture())
                            : side(),
                    words(SIGNS));
            case 4, 5 -> name().<SourceCondition>map(Name::new).orElseGet(this::relation);
            default -> relation();
        };
    }

    private String words(List<String> tests) {
        return (choices.oneIn(2) ? "IS " : "") + (choices.oneIn(3) ? "NOT " : "") + choices.pick(tests);
    }

    private Relation relation() {
        Formula left = side();
        Formula right = otherSide(left);
        if (choices.oneIn(6)) {
            subject = right;
            return new Relation(Optional.of(right), operator(), left);
        }
        subject = left;
        return new Relation(Optional.of(left), operator(), right);
    }

    String operator() {
        String is = choices.oneIn(4) ? "IS " : "";
        String not = choices.oneIn(4) ? "NOT " : "";
        return is + switch (choices.below(11)) {
            case 0, 1, 2 -> not + choices.pick(EQUAL);
            case 3 -> "<>";
            case 4 -> not + choices.pick(GREATER);
            case 5 -> not + choices.pick(LESS);
            case 6 -> not + choices.pick(List.of(">=", "<="));
            // GnuCOBOL does not take this behind NOT if the first part is a symbol.
            case 7 -> choices.pick(List.of(">", "<")) + " " + choices.pick(OR_EQUAL);
            default -> not + orEqual(choices.oneIn(2) ? GREATER : LESS, !not.isEmpty());
        };
    }

    /** "Greater or equal" in words. */
    private String orEqual(List<String> words, boolean behindNot) {
        // GnuCOBOL does not take the symbol in the second part, if there is a NOT.
        return choices.pick(words.subList(3, 5)) + " "
                + choices.pick(behindNot ? OR_EQUAL.subList(0, 4) : OR_EQUAL);
    }

    /** The same statement, with some of its operators written in another way. */
    SourceStatement inOtherWords(SourceStatement statement) {
        return switch (statement) {
            case SourceStatement.If choice -> choice.withCondition(inOtherWords(choice.condition()));
            case SourceStatement.Evaluate evaluate -> evaluate.withSelections(
                    inOtherWords(evaluate.subjects()),
                    evaluate.whens().stream()
                            .map(when -> new SourceStatement.When(
                                    when.alternatives().stream().map(this::inOtherWords).toList(), when.statements()))
                            .toList());
            default -> statement;
        };
    }

    private List<Selection> inOtherWords(List<Selection> selections) {
        return selections.stream()
                .map(one -> one instanceof Selection.Whole(SourceCondition condition)
                        ? new Selection.Whole(inOtherWords(condition))
                        : one)
                .toList();
    }

    private SourceCondition inOtherWords(SourceCondition condition) {
        return switch (condition) {
            case Relation relation ->
                new Relation(relation.left(), inOtherWords(relation.operator()), relation.right());
            case Distributed distributed -> new Distributed(
                    distributed.left(), inOtherWords(distributed.operator()), inOtherWords(distributed.inner()));
            default -> condition.withParts(condition.parts().stream().map(this::inOtherWords).toList());
        };
    }

    private String inOtherWords(String operator) {
        if (operator.isEmpty() || !choices.oneIn(3)) {
            return operator;
        }
        String not = operator.startsWith("NOT ") ? "NOT " : "";
        String symbol = operator.substring(not.length());
        return (choices.oneIn(3) ? "IS " : "") + not + switch (symbol) {
            case "=" -> choices.pick(EQUAL);
            case ">" -> choices.pick(GREATER);
            case "<" -> choices.pick(LESS);
            case ">=" -> orEqual(GREATER, !not.isEmpty());
            case "<=" -> orEqual(LESS, !not.isEmpty());
            default -> symbol;
        };
    }

    /** A condition name of the program, if it has one. */
    private Optional<String> name() {
        List<String> names = items.stream()
                .flatMap(item -> item.conditionNames().stream())
                .map(SourceConditionName::name)
                .toList();
        return names.isEmpty() ? Optional.empty() : Optional.of(choices.pick(names));
    }

    // Sides

    private static Formula item(SourceItem item) {
        return new Formula.Value(new Term.Item(item.name()));
    }

    /** The side of a comparison that decides what the other one should be. */
    private Formula side() {
        if (!numbers.isEmpty() && choices.oneIn(6)) {
            return calculations.shortFormula(choices.pick(numbers).picture());
        }
        return item(choices.pick(items));
    }

    /** Something to compare with {@code side}, if it is not too exotic to be in the subset. */
    private Formula otherSide(Formula side) {
        Optional<SourceItem> found = side instanceof Formula.Value(Term.Item(String name))
                ? items.stream().filter(item -> item.name().equals(name)).findFirst()
                : Optional.empty();
        if (found.isEmpty()) {
            return otherThanFormula();
        }
        SourceItem item = found.get();
        return item.picture().text() ? otherThanText(item) : otherThanNumber(item);
    }

    /** For a formula, or for a literal that came to the left side. */
    private Formula otherThanFormula() {
        if (numbers.isEmpty()) {
            return item(choices.pick(items));
        }
        SourceItem near = choices.pick(numbers);
        return switch (choices.below(6)) {
            case 0, 1, 2 -> item(near);
            case 3 -> calculations.shortFormula(near.picture());
            case 4 -> new Formula.Value(new Term.Figurative("ZERO"));
            default -> new Formula.Value(literals.operand(near.picture()));
        };
    }

    private Formula otherThanNumber(SourceItem number) {
        return switch (choices.below(20)) {
            case 0, 1 -> new Formula.Value(figurative("ZERO", "ZEROS", "ZEROES"));
            case 2 -> new Formula.Value(figurative("SPACE", "SPACES"));
            case 3, 4 -> new Formula.Value(digitsOf(number));
            case 5, 6, 7, 8, 9 -> item(choices.pick(numbers));
            case 10, 11 -> item(choices.pick(items));
            case 12 -> calculations.shortFormula(number.picture());
            default -> new Formula.Value(literals.closeTo(number));
        };
    }

    private Formula otherThanText(SourceItem text) {
        return switch (choices.below(12)) {
            case 0 -> new Formula.Value(figurative("ZERO", "ZEROS", "ZEROES"));
            case 1 -> new Formula.Value(figurative("SPACE", "SPACES"));
            case 2, 3 -> new Formula.Value(literals.near(numberAsLongAs(text), true, true));
            case 4, 5, 6 -> item(choices.pick(items));
            default -> new Formula.Value(textCloseTo(text));
        };
    }

    private static Picture numberAsLongAs(SourceItem text) {
        return Picture.plainNumber(Math.min(text.picture().length(), 6), 0, true);
    }

    private Term.Figurative figurative(String... spellings) {
        return new Term.Figurative(choices.pick(List.of(spellings)));
    }

    /** The digits of a number close to what the item has at the start, sometimes one too few or too many. */
    private Term.Text digitsOf(SourceItem number) {
        String digits = literals.closeTo(number).written().replaceAll("[-+.]", "");
        int length = Math.max(1, number.picture().length() + (choices.oneIn(4) ? choices.between(-1, 1) : 0));
        String filled = "0".repeat(Math.max(0, length - digits.length())) + digits;
        return new Term.Text(filled.substring(filled.length() - length), '"');
    }

    /** What the item has at the start, or something that differs in one place or in its length. */
    private Term.Text textCloseTo(SourceItem item) {
        String text = item.value().map(value -> value instanceof Term.Text literal ? literal.value() : value.written())
                .orElse(" ");
        // A long literal adds nothing here.
        text = text.substring(0, Math.min(Math.min(text.length(), item.picture().length()), 40));
        StringBuilder close = new StringBuilder(text);
        switch (choices.below(6)) {
            case 0 -> close.setCharAt(choices.below(close.length()), (char) choices.between(32, 126));
            case 1 -> close.append(' ');
            case 2 -> close.append(choices.pick(" 0A"));
            case 3 -> close.setLength(choices.between(1, close.length()));
            default -> {}
        }
        return new Term.Text(close.toString(), choices.oneIn(4) ? '\'' : '"');
    }

    // Condition names

    /** The values of a condition name for an item. */
    List<SourceConditionName.Range> values(SourceItem item) {
        List<SourceConditionName.Range> values = new ArrayList<>();
        for (int i = choices.oneIn(2) ? 1 : choices.between(2, 4); i > 0; i--) {
            Term low = value(item);
            boolean range = choices.oneIn(3);
            if (!range && low instanceof Term.Figurative constant && constant.isSpace() && !item.picture().text()) {
                // GnuCOBOL compiles this for a number only as one end of a range.
                range = true;
            }
            values.add(new SourceConditionName.Range(low, range ? Optional.of(value(item)) : Optional.empty()));
        }
        return values;
    }

    /** A literal that a condition name can have as a value. */
    Term value(SourceItem item) {
        if (item.picture().text()) {
            return switch (choices.below(12)) {
                case 0, 1 -> figurative("SPACE", "SPACES", "ZERO");
                case 2 -> literals.near(numberAsLongAs(item), true, true);
                default -> textCloseTo(item);
            };
        }
        return switch (choices.below(12)) {
            case 0 -> figurative("ZERO", "ZEROS", "ZEROES");
            case 1 -> choices.oneIn(3) ? figurative("SPACE") : digitsOf(item);
            default -> literals.closeTo(item);
        };
    }

    // EVALUATE

    /** What stands behind EVALUATE. There has to be an item. */
    List<Selection> subjects() {
        int count = switch (choices.below(60)) {
            case 0 -> MAX_SUBJECTS;
            case 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14 -> 2;
            case 15, 16, 17 -> 3;
            default -> 1;
        };
        List<Selection> subjects = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            subjects.add(switch (choices.below(12)) {
                case 0, 1, 2 -> new Selection.Truth(true);
                case 3 -> new Selection.Truth(false);
                case 4 -> new Selection.Whole(condition());
                case 5 -> new Selection.Values(false, literals(), Optional.empty(), "THRU");
                default -> new Selection.Values(false, subject(), Optional.empty(), "THRU");
            });
        }
        return subjects;
    }

    /** An item, or a formula that can be compared with something. */
    private Formula subject() {
        Formula side = side();
        Formula zero = new Formula.Value(new Term.Figurative("ZERO"));
        return side instanceof Formula.Value || limits.allowCompared(List.of(new Compared(side, zero)))
                ? side
                : item(choices.pick(items));
    }

    private Formula literals() {
        return new Formula.Value(
                choices.oneIn(3) ? new Term.Text("A", '"') : literals.closeTo(choices.pick(items)));
    }

    /** One object for each subject. */
    List<Selection> objects(List<Selection> subjects) {
        return subjects.stream().map(this::object).toList();
    }

    private Selection object(Selection subject) {
        if (choices.oneIn(8)) {
            return new Selection.Any();
        }
        return switch (subject) {
            case Selection.Values values -> firstAllowed(values.low());
            case Selection.Truth truth -> choices.oneIn(8)
                    ? new Selection.Truth(choices.oneIn(2))
                    : new Selection.Whole(condition());
            case Selection.Whole whole -> new Selection.Truth(choices.oneIn(2));
            case Selection.Any any -> any;
        };
    }

    private Selection.Values values(Formula side) {
        Formula low = otherSide(side);
        Optional<Formula> high = choices.oneIn(3) ? Optional.of(otherSide(side)) : Optional.empty();
        return new Selection.Values(choices.oneIn(6), low, high, choices.oneIn(3) ? "THROUGH" : "THRU");
    }

    private Selection firstAllowed(Formula subject) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            Selection.Values drawn = values(subject);
            List<Compared> compared = new ArrayList<>(List.of(new Compared(subject, drawn.low())));
            drawn.high().ifPresent(high -> compared.add(new Compared(subject, high)));
            if (limits.allowCompared(compared)) {
                return drawn;
            }
        }
        return new Selection.Any();
    }
}
