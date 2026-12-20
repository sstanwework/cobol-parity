package cobolparity.oracle.generator;

import cobolparity.oracle.generator.Calculation.Computed;
import cobolparity.oracle.generator.Calculation.Listing;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Receiver;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Draws arithmetic statements: what they calculate and where the result goes. */
final class CalculationGenerator {
    /** More often than not the first attempt is in the subset. */
    private static final int ATTEMPTS = 10;
    /** The most numbers that GnuCOBOL can keep for a formula. */
    private static final int DEEPEST_FORMULA = 31;
    /** The decimal places that every division keeps. */
    private static final int DIVISION_PLACES = 38;

    private final Choices choices;
    private final NumberChoices literals;
    private final Limits limits;
    /** The numeric items of the program. */
    private final List<SourceItem> numbers;
    /** Literals that some formula adds, to divide by them later. There is always one. */
    private final List<Term> added = new ArrayList<>(List.of(new Term.Number("3")));

    CalculationGenerator(Choices choices, NumberChoices literals, Limits limits, List<SourceItem> numbers) {
        this.choices = choices;
        this.literals = literals;
        this.limits = limits;
        this.numbers = numbers;
    }

    /**
     * A statement without phrases and layout, or nothing if none came up that is in the subset.
     *
     * @param receiver the item that gets the first result
     */
    Optional<Arithmetic> arithmetic(SourceItem receiver) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            Arithmetic drawn = drawn(receiver);
            if (Limits.allows(drawn.calculation()) && limits.allowCalculation(itemsRead(drawn))) {
                return Optional.of(drawn);
            }
        }
        return Optional.empty();
    }

    private Arithmetic drawn(SourceItem receiver) {
        Picture near = receiver.picture();
        if (choices.oneIn(10)) {
            return smallWholeNumber(receiver);
        }
        int kind = choices.below(20);
        if (kind < 5) {
            return statement(new Computed(formula(near)), receivers(receiver));
        }
        if (kind < 9) {
            boolean giving = choices.below(5) < 2;
            boolean linked = !giving || choices.oneIn(2);
            return statement(
                    listing("ADD", operands(near), linked ? "TO" : "", giving && linked, near), receivers(receiver));
        }
        if (kind < 12) {
            return statement(
                    listing("SUBTRACT", operands(near), "FROM", choices.below(5) < 2, near), receivers(receiver));
        }
        List<Term> operand = List.of(operand(near));
        if (kind < 15) {
            return statement(listing("MULTIPLY", operand, "BY", choices.oneIn(2), near), receivers(receiver));
        }
        if (kind < 17) {
            return statement(listing("DIVIDE", operand, "INTO", false, near), receivers(receiver));
        }
        Listing division = listing("DIVIDE", operand, choices.pick(List.of("INTO", "BY")), true, near);
        if (choices.oneIn(2)) {
            return statement(division, receivers(receiver));
        }
        return statement(
                new Listing("DIVIDE", division.operands(), division.link(), division.other(),
                        Optional.of(new Receiver(choices.pick(numbers).name(), choices.oneIn(4)))),
                List.of(new Receiver(receiver.name(), choices.oneIn(2))));
    }

    /**
     * GnuCOBOL adds and subtracts small whole numbers in a way of its own, if nothing is ROUNDED. An item of ten
     * digits is the shortest one that is too long for that.
     */
    private Arithmetic smallWholeNumber(SourceItem receiver) {
        List<SourceItem> small = numbers.stream()
                .filter(item -> item.picture().scale() == 0 && item.picture().whole() <= 10)
                .toList();
        List<SourceItem> longest =
                small.stream().filter(item -> item.picture().whole() >= 9).toList();
        Term operand = small.isEmpty() || choices.oneIn(2)
                ? literals.small()
                : new Term.Item(choices.pick(longest.isEmpty() || choices.oneIn(2) ? small : longest).name());
        Listing listing = choices.oneIn(2)
                ? new Listing("ADD", List.of(operand), "TO", Optional.empty(), Optional.empty())
                : new Listing("SUBTRACT", List.of(operand), "FROM", Optional.empty(), Optional.empty());
        return statement(listing, receivers(receiver).stream()
                .map(anyWay -> new Receiver(anyWay.item(), false))
                .toList());
    }

    private static Arithmetic statement(Calculation calculation, List<Receiver> receivers) {
        return new Arithmetic(calculation, receivers, List.of(), false, true, List.of());
    }

    private Listing listing(String verb, List<Term> operands, String link, boolean giving, Picture near) {
        return new Listing(
                verb, operands, link, giving ? Optional.of(operand(near)) : Optional.empty(), Optional.empty());
    }

    private List<Receiver> receivers(SourceItem first) {
        List<Receiver> receivers = new ArrayList<>();
        receivers.add(new Receiver(first.name(), choices.oneIn(3)));
        for (int i = choices.oneIn(4) ? choices.between(1, 3) : 0; i > 0; i--) {
            receivers.add(new Receiver(choices.pick(numbers).name(), choices.oneIn(3)));
        }
        return receivers;
    }

    private Term operand(Picture near) {
        return choices.below(5) < 3 ? new Term.Item(choices.pick(numbers).name()) : literals.operand(near);
    }

    private List<Term> operands(Picture near) {
        List<Term> operands = new ArrayList<>();
        for (int i = choices.oneIn(3) ? choices.between(2, 6) : 1; i > 0; i--) {
            operands.add(operand(near));
        }
        return operands;
    }

    // Formulas

    /** A formula of few operations, for one side of a comparison. */
    Formula shortFormula(Picture near) {
        return switch (choices.below(6)) {
            case 0 -> choices.oneIn(6) ? new Formula.Grouped(new Formula.Value(operand(near))) : formula(near);
            case 1 -> new Formula.Signed(choices.pick("+--"), new Formula.Value(operand(near)));
            case 2 -> new Formula.Operation(
                    '/', new Formula.Value(operand(near)), new Formula.Value(operand(near)));
            default -> tree(choices.between(2, 3), near);
        };
    }

    private Formula formula(Picture near) {
        return switch (choices.below(40)) {
            case 0 -> nestedOnTheRight(choices.between(5, DEEPEST_FORMULA), near);
            case 1 -> {
                Formula formula = tree(choices.between(1, 3), near);
                for (int i = choices.between(2, 50); i > 0; i--) {
                    formula = new Formula.Grouped(formula);
                }
                yield formula;
            }
            case 2 -> tree(choices.between(13, 40), near);
            case 3, 4, 5, 6, 7, 8 -> tree(choices.between(5, 12), near);
            case 9, 10 -> tree(1, near);
            case 11, 12, 13, 14, 15, 16, 17, 18, 19 -> magnifiedQuotient(near);
            default -> tree(choices.between(2, 4), near);
        };
    }

    /** A formula with this many numbers and items in it. */
    private Formula tree(int leaves, Picture near) {
        Formula formula;
        if (leaves == 1) {
            formula = new Formula.Value(operand(near));
        } else {
            int left = choices.between(1, leaves - 1);
            formula = new Formula.Operation(
                    choices.pick("++--**//"), tree(left, near), tree(leaves - left, near));
        }
        if (choices.oneIn(12)) {
            formula = new Formula.Grouped(formula);
        }
        return choices.oneIn(10) ? new Formula.Signed(choices.pick("+--"), formula) : formula;
    }

    /** {@code A - (B - (C - ...}. Each number has to be kept until those behind it are worked out. */
    private Formula nestedOnTheRight(int leaves, Picture near) {
        Formula formula = new Formula.Value(operand(near));
        for (int i = 1; i < leaves; i++) {
            formula = new Formula.Operation(choices.pick("+-*/"), new Formula.Value(operand(near)), formula);
        }
        return formula;
    }

    /**
     * A quotient times a power of ten, which brings the last decimal places of the quotient into the receiver.
     * How many places there are depends on those of the dividend and the divisor.
     */
    private Formula magnifiedQuotient(Picture receiver) {
        Formula formula = choices.oneIn(3)
                ? quotientWithLiteralTwice(receiver)
                : new Formula.Operation('/', dividend(receiver), divisor(receiver));
        int zeros = Math.max(0, DIVISION_PLACES + choices.below(3) - receiver.scale());
        while (zeros > 0) {
            int some = Math.min(zeros, NumberChoices.MAX_DIGITS - 1);
            formula = new Formula.Operation('*', formula, number("1" + "0".repeat(some)));
            zeros -= some;
        }
        return formula;
    }

    private Formula dividend(Picture near) {
        Formula operand = new Formula.Value(operand(near));
        return switch (choices.below(4)) {
            case 0 -> new Formula.Operation('+', roundConstant(), operand);
            // This zero has no decimal places any more.
            case 1 -> new Formula.Operation(
                    '+', new Formula.Operation('/', number("0.0"), new Formula.Value(operand(near))), operand);
            default -> operand;
        };
    }

    private Formula divisor(Picture near) {
        return switch (choices.below(6)) {
            case 0, 1 -> roundConstant();
            case 2 -> new Formula.Value(choices.pick(added));
            default -> new Formula.Value(operand(near));
        };
    }

    /** {@code (A + 3) / 3}. Adding a literal can give it more decimal places, and the division sees them. */
    private Formula quotientWithLiteralTwice(Picture near) {
        Term literal = choices.oneIn(2) ? choices.pick(added) : literals.endless();
        added.add(literal);
        Formula sum = new Formula.Operation(
                choices.pick("+-"), new Formula.Value(operand(near)), new Formula.Value(literal));
        return new Formula.Operation('/', sum, new Formula.Value(literal));
    }

    /** Two literals that give a number with a zero behind the decimal point. The compiler drops that zero. */
    private Formula roundConstant() {
        int tenths = choices.between(1, 9);
        boolean sum = choices.oneIn(2);
        return new Formula.Operation(
                sum ? '+' : '-',
                number(choices.below(4) + "." + tenths),
                number(choices.below(4) + "." + (sum ? 10 - tenths : tenths)));
    }

    private static Formula number(String written) {
        return new Formula.Value(new Term.Number(written));
    }

    // What a statement reads

    static List<String> itemsRead(Arithmetic statement) {
        List<String> items = new ArrayList<>();
        switch (statement.calculation()) {
            case Computed computed -> addItems(computed.formula(), items);
            case Listing listing -> {
                listing.operands().forEach(term -> addItem(term, items));
                listing.other().ifPresent(term -> addItem(term, items));
                if (!listing.giving()) {
                    statement.receivers().forEach(receiver -> items.add(receiver.item()));
                }
            }
        }
        return items;
    }

    private static void addItems(Formula formula, List<String> items) {
        if (formula instanceof Formula.Value value) {
            addItem(value.term(), items);
        }
        formula.parts().forEach(part -> addItems(part, items));
    }

    private static void addItem(Term term, List<String> items) {
        if (term instanceof Term.Item item) {
            items.add(item.name());
        }
    }
}
