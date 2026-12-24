package cobolparity.oracle.fuzz;

import static cobolparity.oracle.fuzz.SimplerFormulas.mentions;
import static cobolparity.oracle.fuzz.SimplerFormulas.with;

import cobolparity.oracle.generator.Calculation;
import cobolparity.oracle.generator.Calculation.Computed;
import cobolparity.oracle.generator.Calculation.Listing;
import cobolparity.oracle.generator.Selection;
import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceProcedure;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Continue;
import cobolparity.oracle.generator.SourceStatement.Display;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.Exit;
import cobolparity.oracle.generator.SourceStatement.GoTo;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.Initialize;
import cobolparity.oracle.generator.SourceStatement.InlinePerform;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Perform;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.Receiver;
import cobolparity.oracle.generator.SourceStatement.Set;
import cobolparity.oracle.generator.SourceStatement.Setting;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.SourceStatement.When;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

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
            List<List<SourceStatement>> bodies = statements.get(i).bodies();
            for (int j = 0; j < bodies.size(); j++) {
                for (List<SourceStatement> inner : variants(bodies.get(j), others)) {
                    replacements.add(List.of(statements.get(i).withBodies(with(bodies, j, inner))));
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

    /** What can be left of a statement when its phrases or branches are taken apart. */
    static List<List<SourceStatement>> takenApart(SourceStatement statement) {
        List<List<SourceStatement>> others = new ArrayList<>();
        if (statement instanceof Arithmetic arithmetic && !arithmetic.phrases().isEmpty()) {
            Arithmetic alone = arithmetic.withPhrases(List.of());
            others.add(List.of(alone));
            for (Phrase phrase : arithmetic.phrases()) {
                others.add(phrase.statements());
                List<SourceStatement> inARow = new ArrayList<>(phrase.statements());
                inARow.addFirst(alone);
                others.add(inARow);
            }
        } else {
            statement.bodies().stream().filter(body -> !body.isEmpty()).forEach(others::add);
        }
        if (statement instanceof Evaluate evaluate) {
            for (Part part : Part.allOf(evaluate.whens().size())) {
                List<When> rest = part.removedFrom(evaluate.whens());
                if (!rest.isEmpty()) {
                    others.add(List.of(evaluate.withSelections(evaluate.subjects(), rest)));
                }
            }
            if (!evaluate.other().isEmpty()) {
                // What stands behind WHEN OTHER moves to the last WHEN in front of it.
                int last = evaluate.whens().size() - 1;
                List<List<SourceStatement>> bodies = with(evaluate.bodies(), last, evaluate.other());
                others.add(List.of(evaluate.withBodies(with(bodies, last + 1, List.of()))));
            }
        }
        for (int i = 0; i < statement.bodies().size(); i++) {
            List<SourceStatement> body = statement.bodies().get(i);
            for (Part part : Part.allOf(body.size())) {
                others.add(List.of(statement.withBodies(with(statement.bodies(), i, part.removedFrom(body)))));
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
                    if (Reference.mentions(move.receivers().get(i), names)) {
                        Part receiver = new Part(i, i + 1);
                        rest = rest.flatMap(left -> withoutReceivers((Move) left, receiver));
                    }
                }
                yield rest;
            }
            case Initialize initialize -> {
                Optional<SourceStatement> rest = Optional.of(initialize);
                for (int i = initialize.operands().size() - 1; i >= 0; i--) {
                    if (Reference.mentions(initialize.operands().get(i), names)) {
                        Part operand = new Part(i, i + 1);
                        rest = rest.flatMap(left -> withoutOperands((Initialize) left, operand));
                    }
                }
                yield rest;
            }
            case Arithmetic arithmetic -> {
                List<Receiver> receivers = arithmetic.receivers().stream()
                        .filter(receiver -> !Reference.mentions(receiver.item(), names))
                        .toList();
                Optional<Calculation> calculation = withoutItems(arithmetic.calculation(), names);
                yield receivers.isEmpty()
                        ? Optional.empty()
                        : calculation.map(left -> arithmetic.withReceivers(receivers).withCalculation(left));
            }
            case If choice -> SimplerConditions.withoutItems(choice.condition(), names)
                    .<SourceStatement>map(choice::withCondition);
            case Evaluate evaluate -> withoutItems(evaluate, names);
            case Set set -> {
                List<Setting> settings = set.settings().stream()
                        .map(setting -> new Setting(
                                setting.names().stream().filter(name -> !Reference.mentions(name, names)).toList(),
                                setting.value()))
                        .filter(setting -> !setting.names().isEmpty())
                        .toList();
                yield settings.isEmpty()
                        ? Optional.empty()
                        : Optional.of(new Set(settings, set.period(), set.looks()));
            }
            case Perform perform ->
                Optional.of(perform.withLoop(SimplerLoops.withoutItems(perform.loop(), names)));
            case InlinePerform perform ->
                Optional.of(perform.withLoop(SimplerLoops.withoutItems(perform.loop(), names)));
            case GoTo jump -> Reference.mentions(jump.number(), names) ? Optional.empty() : Optional.of(jump);
            case Exit exit -> Optional.of(exit);
            case Continue nothing -> Optional.of(nothing);
            case Stop stop -> Optional.of(stop);
        };
    }

    /** A subject takes its objects with it, and an object the WHEN it stands in. */
    private static Optional<SourceStatement> withoutItems(Evaluate evaluate, List<String> names) {
        List<Integer> left = IntStream.range(0, evaluate.subjects().size())
                .filter(i -> SimplerConditions.withoutItems(evaluate.subjects().get(i), names).isPresent())
                .boxed()
                .toList();
        List<When> whens = new ArrayList<>();
        for (When when : evaluate.whens()) {
            List<List<Selection>> alternatives = when.alternatives().stream()
                    .map(objects -> withoutItems(left.stream().map(objects::get).toList(), names))
                    .filter(objects -> objects.size() == left.size())
                    .toList();
            if (!alternatives.isEmpty()) {
                whens.add(new When(alternatives, when.statements()));
            }
        }
        List<Selection> subjects = withoutItems(evaluate.subjects(), names);
        return subjects.isEmpty() || whens.isEmpty()
                ? Optional.empty()
                : Optional.of(evaluate.withSelections(subjects, whens));
    }

    private static List<Selection> withoutItems(List<Selection> selections, List<String> names) {
        return selections.stream()
                .flatMap(selection -> SimplerConditions.withoutItems(selection, names).stream())
                .toList();
    }

    private static Optional<Calculation> withoutItems(Calculation calculation, List<String> names) {
        return switch (calculation) {
            case Computed computed -> SimplerFormulas.withoutItems(computed.formula(), names).map(Computed::new);
            case Listing listing -> {
                List<Term> operands = listing.operands().stream()
                        .filter(operand -> !mentions(operand, names))
                        .toList();
                boolean otherGoes = listing.other().filter(other -> mentions(other, names)).isPresent();
                yield operands.isEmpty() || otherGoes
                        ? Optional.empty()
                        : Optional.of(new Listing(listing.verb(), operands, listing.link(), listing.other(),
                                listing.remainder().filter(remainder -> !Reference.mentions(remainder.item(), names))));
            }
        };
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

    /** Removes operands of INITIALIZE together with their layout. */
    private static Optional<SourceStatement> withoutOperands(Initialize initialize, Part part) {
        List<String> operands = part.removedFrom(initialize.operands());
        // INITIALIZE is in front of the first operand.
        return operands.isEmpty()
                ? Optional.empty()
                : Optional.of(new Initialize(operands, initialize.period(),
                        part.movedBy(1).removedFrom(initialize.looks())));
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
            case Initialize initialize -> {
                for (Part part : Part.allOf(initialize.operands().size())) {
                    withoutOperands(initialize, part).ifPresent(others::add);
                }
            }
            case Arithmetic arithmetic -> {
                withFewerTerms(arithmetic.calculation()).forEach(less -> others.add(arithmetic.withCalculation(less)));
                withFewerTerms(arithmetic.receivers()).forEach(less -> others.add(arithmetic.withReceivers(less)));
            }
            case If choice -> SimplerConditions.withFewerTerms(choice.condition())
                    .forEach(less -> others.add(choice.withCondition(less)));
            case Evaluate evaluate -> others.addAll(withFewerTerms(evaluate));
            case Set set -> {
                for (Part part : Part.allOf(set.settings().size())) {
                    others.add(new Set(part.removedFrom(set.settings()), set.period(), set.looks()));
                }
                for (int i = 0; i < set.settings().size(); i++) {
                    Setting setting = set.settings().get(i);
                    for (Part part : Part.allOf(setting.names().size())) {
                        Setting less = new Setting(part.removedFrom(setting.names()), setting.value());
                        others.add(new Set(with(set.settings(), i, less), set.period(), set.looks()));
                    }
                }
                others.removeIf(SimplerStatements::setsNothing);
            }
            case Perform perform -> {
                SimplerLoops.withFewerTerms(perform.loop()).forEach(loop -> others.add(perform.withLoop(loop)));
                perform.last().ifPresent(last -> {
                    others.add(perform.withRange(perform.first(), Optional.empty()));
                    others.add(perform.withRange(last, Optional.empty()));
                });
                others.add(perform.withRange(unqualified(perform.first()), perform.last()));
                others.add(perform.withRange(
                        perform.first(), perform.last().map(SimplerStatements::unqualified)));
            }
            case InlinePerform perform -> SimplerLoops.withFewerTerms(perform.loop())
                    .forEach(loop -> others.add(perform.withLoop(loop)));
            case GoTo jump -> others.addAll(withFewerTerms(jump));
            case Exit exit -> {}
            case Continue nothing -> {}
            case Stop stop -> {}
        }
        return others;
    }

    private static SourceProcedure.Name unqualified(SourceProcedure.Name name) {
        return new SourceProcedure.Name(name.name(), "");
    }

    /** One target alone, fewer of them, or without a section behind one. */
    private static List<SourceStatement> withFewerTerms(GoTo jump) {
        List<SourceStatement> others = new ArrayList<>();
        if (!jump.number().isEmpty()) {
            jump.targets().forEach(
                    target -> others.add(GoTo.always(target).with(jump.period(), jump.looks())));
        }
        for (Part part : Part.allOf(jump.targets().size())) {
            List<SourceProcedure.Name> rest = part.removedFrom(jump.targets());
            if (!rest.isEmpty()) {
                others.add(jump.withTargets(rest));
            }
        }
        for (int i = 0; i < jump.targets().size(); i++) {
            others.add(jump.withTargets(with(jump.targets(), i, unqualified(jump.targets().get(i)))));
        }
        return others;
    }

    private static boolean setsNothing(SourceStatement statement) {
        return statement instanceof Set set
                && (set.settings().isEmpty()
                        || set.settings().stream().anyMatch(setting -> setting.names().isEmpty()));
    }

    /** With fewer subjects, fewer WHENs in a group, or shorter subjects and objects. */
    private static List<SourceStatement> withFewerTerms(Evaluate evaluate) {
        List<SourceStatement> others = new ArrayList<>();
        for (Part part : Part.allOf(evaluate.subjects().size())) {
            List<Selection> rest = part.removedFrom(evaluate.subjects());
            if (!rest.isEmpty()) {
                others.add(evaluate.withSelections(rest, evaluate.whens().stream()
                        .map(when -> new When(
                                when.alternatives().stream().map(part::removedFrom).toList(), when.statements()))
                        .toList()));
            }
        }
        for (int i = 0; i < evaluate.whens().size(); i++) {
            When when = evaluate.whens().get(i);
            for (Part part : Part.allOf(when.alternatives().size())) {
                List<List<Selection>> rest = part.removedFrom(when.alternatives());
                if (!rest.isEmpty()) {
                    others.add(evaluate.withSelections(
                            evaluate.subjects(),
                            with(evaluate.whens(), i, new When(rest, when.statements()))));
                }
            }
        }
        others.addAll(withOtherObjects(evaluate, object -> List.of(new Selection.Any())));
        others.addAll(withOtherSubjects(evaluate, SimplerConditions::withFewerTerms));
        others.addAll(withOtherObjects(evaluate, SimplerConditions::withFewerTerms));
        return others;
    }

    /** One statement for each other selection that can stand in the place of a subject. */
    private static List<SourceStatement> withOtherSubjects(
            Evaluate evaluate, Function<Selection, List<Selection>> others) {
        return withOther(evaluate.subjects(), others).stream()
                .<SourceStatement>map(subjects -> evaluate.withSelections(subjects, evaluate.whens()))
                .toList();
    }

    /** One statement for each other selection that can stand in the place of an object. */
    private static List<SourceStatement> withOtherObjects(
            Evaluate evaluate, Function<Selection, List<Selection>> others) {
        List<SourceStatement> variants = new ArrayList<>();
        for (int i = 0; i < evaluate.whens().size(); i++) {
            When when = evaluate.whens().get(i);
            for (int j = 0; j < when.alternatives().size(); j++) {
                for (List<Selection> objects : withOther(when.alternatives().get(j), others)) {
                    When variant = new When(with(when.alternatives(), j, objects), when.statements());
                    variants.add(evaluate.withSelections(
                            evaluate.subjects(), with(evaluate.whens(), i, variant)));
                }
            }
        }
        return variants;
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
                SimplerFormulas.withFewerTerms(computed.formula())
                        .forEach(formula -> others.add(new Computed(formula)));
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

    // Other terms

    /** One statement for each other way to write one of its terms. */
    static List<SourceStatement> withOtherTerms(SourceStatement statement, Function<Term, List<Term>> others) {
        return switch (statement) {
            case Display display -> withOther(display.operands(), others).stream()
                    .<SourceStatement>map(operands ->
                            new Display(operands, display.advancing(), display.period(), display.looks()))
                    .toList();
            case Move move -> others.apply(move.sender()).stream()
                    .<SourceStatement>map(sender -> new Move(sender, move.receivers(), move.period(), move.looks()))
                    .toList();
            case Arithmetic arithmetic -> withOtherTerms(arithmetic.calculation(), others).stream()
                    .<SourceStatement>map(arithmetic::withCalculation)
                    .toList();
            case If choice -> SimplerConditions.withOtherTerms(choice.condition(), others).stream()
                    .<SourceStatement>map(choice::withCondition)
                    .toList();
            case Evaluate evaluate -> {
                Function<Selection, List<Selection>> selections =
                        selection -> SimplerConditions.withOtherTerms(selection, others);
                List<SourceStatement> variants = new ArrayList<>(withOtherSubjects(evaluate, selections));
                variants.addAll(withOtherObjects(evaluate, selections));
                yield variants;
            }
            case Perform perform -> SimplerLoops.withOtherTerms(perform.loop(), others).stream()
                    .<SourceStatement>map(perform::withLoop)
                    .toList();
            case InlinePerform perform -> SimplerLoops.withOtherTerms(perform.loop(), others).stream()
                    .<SourceStatement>map(perform::withLoop)
                    .toList();
            case GoTo jump -> List.of();
            case Exit exit -> List.of();
            case Initialize initialize -> List.of();
            case Set set -> List.of();
            case Continue nothing -> List.of();
            case Stop stop -> List.of();
        };
    }

    /** One list for each other element that can stand in the place of one. */
    private static <T> List<List<T>> withOther(List<T> elements, Function<T, List<T>> others) {
        List<List<T>> variants = new ArrayList<>();
        for (int i = 0; i < elements.size(); i++) {
            for (T other : others.apply(elements.get(i))) {
                variants.add(with(elements, i, other));
            }
        }
        return variants;
    }

    private static List<Calculation> withOtherTerms(Calculation calculation, Function<Term, List<Term>> others) {
        List<Calculation> variants = new ArrayList<>();
        switch (calculation) {
            case Computed computed -> SimplerFormulas.withOtherTerms(computed.formula(), others)
                    .forEach(formula -> variants.add(new Computed(formula)));
            case Listing listing -> {
                for (List<Term> operands : withOther(listing.operands(), others)) {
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
     * @param names gives the name of the item that receives in the place of another one, or of a condition name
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
            case Initialize initialize -> new Initialize(
                    initialize.operands().stream().map(names).toList(), initialize.period(), initialize.looks());
            case Arithmetic arithmetic -> {
                UnaryOperator<Receiver> receivers =
                        receiver -> new Receiver(names.apply(receiver.item()), receiver.rounded());
                Calculation calculation = switch (arithmetic.calculation()) {
                    case Computed computed -> new Computed(SimplerFormulas.replaced(computed.formula(), terms));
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
            case If choice -> choice.withCondition(SimplerConditions.replaced(choice.condition(), terms, names));
            case Evaluate evaluate ->
                withSelections(evaluate, selection -> SimplerConditions.replaced(selection, terms, names));
            case Set set -> new Set(
                    set.settings().stream()
                            .map(setting -> new Setting(
                                    setting.names().stream().map(names).toList(), setting.value()))
                            .toList(),
                    set.period(),
                    set.looks());
            case Perform perform -> perform.withLoop(SimplerLoops.replaced(perform.loop(), terms, names));
            case InlinePerform perform -> perform.withLoop(SimplerLoops.replaced(perform.loop(), terms, names));
            case GoTo jump -> jump.withNumber(names.apply(jump.number()));
            case Exit exit -> exit;
            case Continue nothing -> nothing;
            case Stop stop -> stop;
        };
    }

    /** The statement with another condition wherever a condition name stands. */
    static SourceStatement withCondition(SourceStatement statement, String name, SourceCondition other) {
        return switch (statement) {
            case If choice -> choice.withCondition(SimplerConditions.withCondition(choice.condition(), name, other));
            case Evaluate evaluate -> withSelections(evaluate, selection -> selection instanceof Selection.Whole whole
                    ? new Selection.Whole(SimplerConditions.withCondition(whole.condition(), name, other))
                    : selection);
            case Perform perform -> perform.withLoop(SimplerLoops.withCondition(perform.loop(), name, other));
            case InlinePerform perform -> perform.withLoop(SimplerLoops.withCondition(perform.loop(), name, other));
            default -> statement;
        };
    }

    /** With every subject and object replaced. */
    private static Evaluate withSelections(Evaluate evaluate, UnaryOperator<Selection> others) {
        return evaluate.withSelections(
                evaluate.subjects().stream().map(others).toList(),
                evaluate.whens().stream()
                        .map(when -> new When(
                                when.alternatives().stream()
                                        .map(objects -> objects.stream().map(others).toList())
                                        .toList(),
                                when.statements()))
                        .toList());
    }

    /** The statement with a period, the shortest wording, and without an END- word that is not needed. */
    static SourceStatement plain(SourceStatement statement) {
        return switch (statement) {
            case Arithmetic arithmetic -> new Arithmetic(
                    arithmetic.calculation(),
                    arithmetic.receivers(),
                    arithmetic.phrases().stream()
                            .map(phrase -> new Phrase(phrase.negated(), true, phrase.statements()))
                            .toList(),
                    false,
                    true,
                    arithmetic.looks());
            case If choice -> new If(
                    SimplerConditions.plain(choice.condition()),
                    false,
                    choice.statements(),
                    choice.otherwise(),
                    false,
                    true,
                    choice.looks());
            case Evaluate evaluate -> {
                Evaluate plain = withSelections(evaluate, SimplerConditions::plain);
                yield new Evaluate(plain.subjects(), plain.whens(), plain.other(), false, true, plain.looks());
            }
            case Display display -> display.with(true, display.looks());
            case Move move -> move.with(true, move.looks());
            case Initialize initialize -> initialize.with(true, initialize.looks());
            case Set set -> set.with(true, set.looks());
            case Perform perform -> new Perform(
                    perform.first().inPlainWords(),
                    perform.last().map(SourceProcedure.Name::inPlainWords),
                    "THRU",
                    SimplerLoops.plain(perform.loop()),
                    true,
                    perform.looks());
            case InlinePerform perform ->
                perform.withLoop(SimplerLoops.plain(perform.loop())).with(true, perform.looks());
            case GoTo jump -> new GoTo(
                    "GO TO",
                    jump.targets().stream().map(SourceProcedure.Name::inPlainWords).toList(),
                    jump.depending().isEmpty() ? "" : "DEPENDING ON",
                    jump.number(),
                    true,
                    jump.looks());
            case Exit exit -> exit.with(true, exit.looks());
            case Continue nothing -> nothing.with(true, nothing.looks());
            case Stop stop -> stop.with(true, stop.looks());
        };
    }
}
