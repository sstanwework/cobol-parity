package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.Calculation;
import cobolparity.oracle.generator.Calculation.Computed;
import cobolparity.oracle.generator.Calculation.Listing;
import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Display;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.Receiver;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** The ways to make one statement simpler. {@link Simplifications} uses them on every statement of a program. */
final class SimplerStatements {
    private SimplerStatements() {}

    /**
     * All lists of statements in which one statement is replaced, wherever it stands.
     *
     * @param others what can stand in the place of a statement: any number of statements each time
     */
    static List<List<SourceStatement>> variants(
            List<SourceStatement> statements, Function<SourceStatement, List<List<SourceStatement>>> others) {
        List<List<SourceStatement>> variants = new ArrayList<>();
        for (int i = 0; i < statements.size(); i++) {
            List<List<SourceStatement>> replacements = new ArrayList<>(others.apply(statements.get(i)));
            if (statements.get(i) instanceof Arithmetic arithmetic) {
                for (int j = 0; j < arithmetic.phrases().size(); j++) {
                    for (List<SourceStatement> inner : variants(arithmetic.phrases().get(j).statements(), others)) {
                        replacements.add(List.of(withPhrase(arithmetic, j, inner)));
                    }
                }
            }
            for (List<SourceStatement> replacement : replacements) {
                List<SourceStatement> variant = new ArrayList<>(statements);
                variant.remove(i);
                variant.addAll(i, replacement);
                variants.add(variant);
            }
        }
        return variants;
    }

    /** With other statements in one of its phrases. A phrase without statements goes. */
    private static Arithmetic withPhrase(Arithmetic statement, int index, List<SourceStatement> statements) {
        List<Phrase> phrases = new ArrayList<>(statement.phrases());
        Phrase old = phrases.remove(index);
        if (!statements.isEmpty()) {
            phrases.add(index, new Phrase(old.negated(), old.on(), statements));
        }
        return statement.withPhrases(phrases);
    }

    /** What can be left of a statement when its phrases are taken apart. */
    static List<List<SourceStatement>> withoutPhrases(SourceStatement statement) {
        List<List<SourceStatement>> others = new ArrayList<>();
        if (!(statement instanceof Arithmetic arithmetic) || arithmetic.phrases().isEmpty()) {
            return others;
        }
        Arithmetic alone = arithmetic.withPhrases(List.of());
        others.add(List.of(alone));
        for (Phrase phrase : arithmetic.phrases()) {
            others.add(phrase.statements());
            List<SourceStatement> inARow = new ArrayList<>(phrase.statements());
            inARow.addFirst(alone);
            others.add(inARow);
        }
        for (int i = 0; i < arithmetic.phrases().size(); i++) {
            List<SourceStatement> statements = arithmetic.phrases().get(i).statements();
            for (Part part : Part.allOf(statements.size())) {
                others.add(List.of(withPhrase(arithmetic, i, part.removedFrom(statements))));
            }
        }
        return others;
    }

    // Without some items

    /** The statement without everything that mentions an item, if something is left that makes sense. */
    static Optional<SourceStatement> withoutItems(SourceStatement statement, List<String> names) {
        return switch (statement) {
            case Display display -> {
                Optional<SourceStatement> rest = Optional.of(display);
                for (int i = display.operands().size() - 1; i >= 0; i--) {
                    if (mentions(display.operands().get(i), names)) {
                        Part operand = new Part(i, i + 1);
                        rest = rest.flatMap(left -> withoutOperands((Display) left, operand));
                    }
                }
                yield rest;
            }
            case Move move -> {
                if (mentions(move.sender(), names)) {
                    yield Optional.empty();
                }
                Optional<SourceStatement> rest = Optional.of(move);
                for (int i = move.receivers().size() - 1; i >= 0; i--) {
                    if (names.contains(move.receivers().get(i))) {
                        Part receiver = new Part(i, i + 1);
                        rest = rest.flatMap(left -> withoutReceivers((Move) left, receiver));
                    }
                }
                yield rest;
            }
            case Arithmetic arithmetic -> {
                List<Receiver> receivers = arithmetic.receivers().stream()
                        .filter(receiver -> !names.contains(receiver.item()))
                        .toList();
                Optional<Calculation> calculation = withoutItems(arithmetic.calculation(), names);
                yield receivers.isEmpty()
                        ? Optional.empty()
                        : calculation.map(left -> arithmetic.withReceivers(receivers).withCalculation(left));
            }
            case Stop stop -> Optional.of(stop);
        };
    }

    private static boolean mentions(Term term, List<String> names) {
        return term instanceof Term.Item item && names.contains(item.name());
    }

    private static Optional<Calculation> withoutItems(Calculation calculation, List<String> names) {
        return switch (calculation) {
            case Computed computed -> withoutItems(computed.formula(), names).map(Computed::new);
            case Listing listing -> {
                List<Term> operands = listing.operands().stream()
                        .filter(operand -> !mentions(operand, names))
                        .toList();
                boolean otherGoes = listing.other().filter(other -> mentions(other, names)).isPresent();
                yield operands.isEmpty() || otherGoes
                        ? Optional.empty()
                        : Optional.of(new Listing(listing.verb(), operands, listing.link(), listing.other(),
                                listing.remainder().filter(remainder -> !names.contains(remainder.item()))));
            }
        };
    }

    private static Optional<Formula> withoutItems(Formula formula, List<String> names) {
        if (formula instanceof Formula.Value value) {
            return mentions(value.term(), names) ? Optional.empty() : Optional.of(value);
        }
        List<Formula> parts = formula.parts().stream()
                .flatMap(part -> withoutItems(part, names).stream())
                .toList();
        if (parts.isEmpty()) {
            return Optional.empty();
        }
        // An operation that lost one side is the other side.
        return Optional.of(parts.size() < formula.parts().size() ? parts.getFirst() : formula.withParts(parts));
    }

    /** Removes operands together with their layout, so that the others keep theirs. */
    private static Optional<SourceStatement> withoutOperands(Display display, Part part) {
        List<Term> operands = part.removedFrom(display.operands());
        // DISPLAY is in front of the first operand.
        return operands.isEmpty()
                ? Optional.empty()
                : Optional.of(new Display(operands, display.advancing(), display.period(),
                        part.movedBy(1).removedFrom(display.looks())));
    }

    /** Removes receivers together with their layout. */
    private static Optional<SourceStatement> withoutReceivers(Move move, Part part) {
        List<String> receivers = part.removedFrom(move.receivers());
        // MOVE, the sender and TO are in front of the first receiver.
        return receivers.isEmpty()
                ? Optional.empty()
                : Optional.of(new Move(move.sender(), receivers, move.period(),
                        part.movedBy(3).removedFrom(move.looks())));
    }

    // Fewer terms

    /** The statement with fewer operands, receivers or other words. */
    static List<SourceStatement> withFewerTerms(SourceStatement statement) {
        List<SourceStatement> others = new ArrayList<>();
        switch (statement) {
            case Display display -> {
                for (Part part : Part.allOf(display.operands().size())) {
                    withoutOperands(display, part).ifPresent(others::add);
                }
                others.add(new Display(display.operands(), "", display.period(), display.looks()));
            }
            case Move move -> {
                for (Part part : Part.allOf(move.receivers().size())) {
                    withoutReceivers(move, part).ifPresent(others::add);
                }
            }
            case Arithmetic arithmetic -> {
                withFewerTerms(arithmetic.calculation()).forEach(less -> others.add(arithmetic.withCalculation(less)));
                withFewerTerms(arithmetic.receivers()).forEach(less -> others.add(arithmetic.withReceivers(less)));
            }
            case Stop stop -> {}
        }
        return others;
    }

    private static List<List<Receiver>> withFewerTerms(List<Receiver> receivers) {
        List<List<Receiver>> others = new ArrayList<>();
        for (Part part : Part.allOf(receivers.size())) {
            List<Receiver> rest = part.removedFrom(receivers);
            if (!rest.isEmpty()) {
                others.add(rest);
            }
        }
        for (int i = 0; i < receivers.size(); i++) {
            List<Receiver> notRounded = new ArrayList<>(receivers);
            notRounded.set(i, new Receiver(receivers.get(i).item(), false));
            others.add(notRounded);
        }
        return others;
    }

    private static List<Calculation> withFewerTerms(Calculation calculation) {
        List<Calculation> others = new ArrayList<>();
        switch (calculation) {
            case Computed computed -> {
                for (Formula formula : variants(computed.formula(), Formula::parts)) {
                    others.add(new Computed(formula));
                }
            }
            case Listing listing -> {
                for (Part part : Part.allOf(listing.operands().size())) {
                    List<Term> rest = part.removedFrom(listing.operands());
                    if (!rest.isEmpty()) {
                        others.add(new Listing(
                                listing.verb(), rest, listing.link(), listing.other(), listing.remainder()));
                    }
                }
                listing.remainder().ifPresent(remainder -> {
                    others.add(withRemainder(listing, Optional.empty()));
                    others.add(withRemainder(listing, Optional.of(new Receiver(remainder.item(), false))));
                });
                if (listing.giving() && listing.remainder().isEmpty()) {
                    others.add(withoutGiving(listing));
                }
            }
        }
        return others;
    }

    private static Listing withRemainder(Listing listing, Optional<Receiver> remainder) {
        return new Listing(listing.verb(), listing.operands(), listing.link(), listing.other(), remainder);
    }

    /** The form in which the receivers are operands as well. */
    private static Listing withoutGiving(Listing listing) {
        String link = switch (listing.verb()) {
            case "ADD" -> "TO";
            case "DIVIDE" -> "INTO";
            default -> listing.link();
        };
        return new Listing(listing.verb(), listing.operands(), link, Optional.empty(), Optional.empty());
    }

    /** All formulas in which one part, or the whole, is replaced. */
    private static List<Formula> variants(Formula formula, Function<Formula, List<Formula>> others) {
        List<Formula> variants = new ArrayList<>(others.apply(formula));
        for (int i = 0; i < formula.parts().size(); i++) {
            for (Formula other : variants(formula.parts().get(i), others)) {
                List<Formula> parts = new ArrayList<>(formula.parts());
                parts.set(i, other);
                variants.add(formula.withParts(parts));
            }
        }
        return variants;
    }

    // Other terms

    /** One statement for each other way to write one of its terms. */
    static List<SourceStatement> withOtherTerms(SourceStatement statement, Function<Term, List<Term>> others) {
        return switch (statement) {
            case Display display -> withOtherTerms(display.operands(), others).stream()
                    .<SourceStatement>map(operands ->
                            new Display(operands, display.advancing(), display.period(), display.looks()))
                    .toList();
            case Move move -> others.apply(move.sender()).stream()
                    .<SourceStatement>map(sender -> new Move(sender, move.receivers(), move.period(), move.looks()))
                    .toList();
            case Arithmetic arithmetic -> withOtherTerms(arithmetic.calculation(), others).stream()
                    .<SourceStatement>map(arithmetic::withCalculation)
                    .toList();
            case Stop stop -> List.of();
        };
    }

    private static List<List<Term>> withOtherTerms(List<Term> terms, Function<Term, List<Term>> others) {
        List<List<Term>> variants = new ArrayList<>();
        for (int i = 0; i < terms.size(); i++) {
            for (Term other : others.apply(terms.get(i))) {
                List<Term> variant = new ArrayList<>(terms);
                variant.set(i, other);
                variants.add(variant);
            }
        }
        return variants;
    }

    private static List<Calculation> withOtherTerms(Calculation calculation, Function<Term, List<Term>> others) {
        List<Calculation> variants = new ArrayList<>();
        switch (calculation) {
            case Computed computed -> {
                Function<Formula, List<Formula>> otherValues = formula -> formula instanceof Formula.Value value
                        ? others.apply(value.term()).stream().<Formula>map(Formula.Value::new).toList()
                        : List.of();
                variants(computed.formula(), otherValues).forEach(formula -> variants.add(new Computed(formula)));
            }
            case Listing listing -> {
                for (List<Term> operands : withOtherTerms(listing.operands(), others)) {
                    variants.add(new Listing(
                            listing.verb(), operands, listing.link(), listing.other(), listing.remainder()));
                }
                for (Term other : listing.other().map(others).orElse(List.of())) {
                    variants.add(new Listing(
                            listing.verb(), listing.operands(), listing.link(), Optional.of(other),
                            listing.remainder()));
                }
            }
        }
        return variants;
    }

    /**
     * The statement with each term and each receiver replaced.
     *
     * @param terms gives the term that stands in the place of another one
     * @param names gives the name of the item that receives in the place of another one
     */
    static SourceStatement replaced(SourceStatement statement, UnaryOperator<Term> terms, UnaryOperator<String> names) {
        return switch (statement) {
            case Display display -> new Display(
                    display.operands().stream().map(terms).toList(),
                    display.advancing(),
                    display.period(),
                    display.looks());
            case Move move -> new Move(
                    terms.apply(move.sender()),
                    move.receivers().stream().map(names).toList(),
                    move.period(),
                    move.looks());
            case Arithmetic arithmetic -> {
                UnaryOperator<Receiver> receivers =
                        receiver -> new Receiver(names.apply(receiver.item()), receiver.rounded());
                Calculation calculation = switch (arithmetic.calculation()) {
                    case Computed computed -> new Computed(replaced(computed.formula(), terms));
                    case Listing listing -> new Listing(
                            listing.verb(),
                            listing.operands().stream().map(terms).toList(),
                            listing.link(),
                            listing.other().map(terms),
                            listing.remainder().map(receivers));
                };
                yield arithmetic
                        .withCalculation(calculation)
                        .withReceivers(arithmetic.receivers().stream().map(receivers).toList());
            }
            case Stop stop -> stop;
        };
    }

    private static Formula replaced(Formula formula, UnaryOperator<Term> terms) {
        return formula instanceof Formula.Value value
                ? new Formula.Value(terms.apply(value.term()))
                : formula.withParts(formula.parts().stream().map(part -> replaced(part, terms)).toList());
    }

    /** The statement with a period and ON, and without an END- word that is not needed. */
    static SourceStatement plain(SourceStatement statement) {
        if (!(statement instanceof Arithmetic arithmetic)) {
            return statement.with(true, statement.looks());
        }
        return new Arithmetic(
                arithmetic.calculation(),
                arithmetic.receivers(),
                arithmetic.phrases().stream()
                        .map(phrase -> new Phrase(phrase.negated(), true, phrase.statements()))
                        .toList(),
                false,
                true,
                arithmetic.looks());
    }
}
