package cobolparity.oracle.coverage;

import cobolparity.oracle.generator.Selection;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import cobolparity.oracle.generator.SourceStatement.When;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Where the branches of IF and EVALUATE would begin and end without the rules about that. */
final class OtherBranches {
    private OtherBranches() {}

    private static List<SourceStatement> together(List<SourceStatement> first, List<SourceStatement> second) {
        return Stream.concat(first.stream(), second.stream()).toList();
    }

    private static List<SourceStatement> withLast(List<SourceStatement> statements, SourceStatement last) {
        return together(statements.subList(0, statements.size() - 1), List.of(last));
    }

    /** The statements behind ELSE run when the condition is true, and the others when it is not. */
    static SourceStatement swapped(SourceStatement statement) {
        return statement instanceof If choice
                ? choice.withBodies(List.of(choice.otherwise(), choice.statements()))
                : statement;
    }

    /** An ELSE belongs to the first IF that can have it. */
    static SourceStatement elseFurtherOut(SourceStatement statement) {
        return statement instanceof If outer
                        && outer.otherwise().isEmpty()
                        && outer.statements().getLast() instanceof If inner
                        && !inner.otherwise().isEmpty()
                        && !(outer.endWord() && inner.endWord())
                ? outer.withBodies(List.of(
                        withLast(outer.statements(), inner.withBodies(List.of(inner.statements(), List.of()))),
                        inner.otherwise()))
                : statement;
    }

    /** A WHEN belongs to the first EVALUATE, as soon as the last one has one. */
    static SourceStatement whensFurtherOut(SourceStatement statement) {
        if (!(statement instanceof Evaluate outer)
                || !outer.other().isEmpty()
                || !(outer.whens().getLast().statements().getLast() instanceof Evaluate inner)
                || outer.endWord() && inner.endWord()) {
            return statement;
        }
        When last = outer.whens().getLast();
        Evaluate shorter = new Evaluate(
                inner.subjects(), List.of(inner.whens().getFirst()), List.of(), inner.endWord(), false, List.of());
        List<When> whens = new ArrayList<>(outer.whens().subList(0, outer.whens().size() - 1));
        whens.add(new When(last.alternatives(), withLast(last.statements(), shorter)));
        whens.addAll(inner.whens().subList(1, inner.whens().size()));
        return new Evaluate(outer.subjects(), whens, inner.other(), outer.endWord(), outer.period(), List.of());
    }

    /** A period does not end an IF, so everything behind it belongs to the last branch. */
    static List<SourceStatement> withoutPeriods(List<SourceStatement> statements) {
        List<SourceStatement> behind = List.of();
        for (SourceStatement statement : statements.reversed()) {
            behind = statement instanceof If choice && choice.period() && !choice.endWord() && !behind.isEmpty()
                    ? List.of(longer(choice, behind))
                    : together(List.of(statement), behind);
        }
        return behind;
    }

    /** An IF with more statements in its last branch. */
    private static If longer(If choice, List<SourceStatement> more) {
        List<SourceStatement> last = choice.otherwise().isEmpty() ? choice.statements() : choice.otherwise();
        List<SourceStatement> longer = last.getLast() instanceof If inner && !inner.endWord()
                ? withLast(last, longer(inner, more))
                : together(last, more);
        return choice.withBodies(choice.otherwise().isEmpty()
                ? List.of(longer, List.of())
                : List.of(choice.statements(), longer));
    }

    /** A SIZE ERROR phrase goes on behind ELSE and END-IF, and an IF in a phrase goes on in the next phrase. */
    static List<SourceStatement> longPhrases(List<SourceStatement> statements) {
        List<SourceStatement> behind = List.of();
        for (SourceStatement statement : statements.reversed()) {
            SourceStatement changed = longPhrases(
                    statement.withBodies(statement.bodies().stream().map(OtherBranches::longPhrases).toList()));
            Optional<If> longer =
                    changed instanceof If choice && !behind.isEmpty() ? taking(choice, behind) : Optional.empty();
            behind = longer.<List<SourceStatement>>map(List::of).orElse(together(List.of(changed), behind));
        }
        return behind;
    }

    private static SourceStatement longPhrases(SourceStatement statement) {
        return switch (statement) {
            case If choice when !choice.otherwise().isEmpty()
                    && choice.statements().getLast() instanceof Arithmetic last && isOpen(last) ->
                choice.withBodies(
                        List.of(withLast(choice.statements(), longer(last, choice.otherwise())), List.of()));
            case Arithmetic arithmetic when arithmetic.phrases().size() == 2
                    && arithmetic.phrases().getFirst().statements().getLast() instanceof If last && !last.endWord() -> {
                Phrase first = arithmetic.phrases().getFirst();
                If longer = longer(last, arithmetic.phrases().getLast().statements());
                yield arithmetic.withPhrases(
                        List.of(new Phrase(first.negated(), first.on(), withLast(first.statements(), longer))));
            }
            default -> statement;
        };
    }

    /** The IF with {@code more} in the phrase that ends its last branch, if there is one. */
    private static Optional<If> taking(If choice, List<SourceStatement> more) {
        boolean hasElse = !choice.otherwise().isEmpty();
        List<SourceStatement> last = hasElse ? choice.otherwise() : choice.statements();
        if (!choice.endWord() || !(last.getLast() instanceof Arithmetic arithmetic) || !isOpen(arithmetic)) {
            return Optional.empty();
        }
        List<SourceStatement> longer = withLast(last, longer(arithmetic, more));
        return Optional.of(choice.withBodies(
                hasElse ? List.of(choice.statements(), longer) : List.of(longer, List.of())));
    }

    private static boolean isOpen(Arithmetic arithmetic) {
        return !arithmetic.phrases().isEmpty() && !arithmetic.endWord();
    }

    private static Arithmetic longer(Arithmetic arithmetic, List<SourceStatement> more) {
        List<Phrase> phrases = new ArrayList<>(arithmetic.phrases());
        Phrase last = phrases.removeLast();
        phrases.add(new Phrase(last.negated(), last.on(), together(last.statements(), more)));
        return arithmetic.withPhrases(phrases);
    }

    /** A SIZE ERROR phrase belongs to the first statement that can have it. So the last one of a phrase loses one. */
    static SourceStatement phrasesFurtherOut(SourceStatement statement) {
        if (!(statement instanceof Arithmetic outer) || outer.phrases().size() != 1) {
            return statement;
        }
        Phrase phrase = outer.phrases().getFirst();
        if (!(phrase.statements().getLast() instanceof Arithmetic inner) || inner.phrases().isEmpty()) {
            return statement;
        }
        List<Phrase> left = inner.phrases().stream().filter(one -> one.negated() == phrase.negated()).toList();
        List<Phrase> phrases = new ArrayList<>();
        phrases.add(new Phrase(
                phrase.negated(), phrase.on(), withLast(phrase.statements(), inner.withPhrases(left))));
        inner.phrases().stream().filter(one -> one.negated() != phrase.negated()).forEach(phrases::add);
        return outer.withPhrases(phrases);
    }

    /** A phrase with nothing but CONTINUE in it is no phrase. */
    static SourceStatement withoutContinue(SourceStatement statement) {
        return statement instanceof Arithmetic arithmetic
                ? arithmetic.withPhrases(arithmetic.phrases().stream()
                        .filter(phrase ->
                                !phrase.statements().stream().allMatch(SourceStatement.Continue.class::isInstance))
                        .toList())
                : statement;
    }

    // The rules about EVALUATE.

    static Evaluate lastAlternative(Evaluate evaluate) {
        return evaluate.withSelections(evaluate.subjects(), evaluate.whens().stream()
                .map(when -> new When(List.of(when.alternatives().getLast()), when.statements()))
                .toList());
    }

    static Selection otherwiseEqual(Selection object) {
        return object instanceof Selection.Values values && values.high().isEmpty()
                ? new Selection.Values(!values.negated(), values.low(), values.high(), values.thru())
                : object;
    }

    static Selection lowerEnd(Selection object) {
        return object instanceof Selection.Values values
                ? new Selection.Values(values.negated(), values.low(), Optional.empty(), values.thru())
                : object;
    }

    static Selection rangeWithoutNot(Selection object) {
        return object instanceof Selection.Values values && values.high().isPresent()
                ? new Selection.Values(false, values.low(), values.high(), values.thru())
                : object;
    }

    static List<Selection> firstObjectOnly(List<Selection> objects) {
        List<Selection> changed = new ArrayList<>(objects);
        changed.replaceAll(object -> object == objects.getFirst() ? object : new Selection.Any());
        return changed;
    }

    /** TRUE instead of FALSE as a subject, and the other way round. */
    static Evaluate otherTruth(Evaluate evaluate) {
        return evaluate.withSelections(
                evaluate.subjects().stream().map(OtherBranches::opposite).toList(), evaluate.whens());
    }

    static Selection otherAnswer(Selection subject, Selection object) {
        return subject instanceof Selection.Whole ? opposite(object) : object;
    }

    private static Selection opposite(Selection selection) {
        return selection instanceof Selection.Truth truth ? new Selection.Truth(!truth.value()) : selection;
    }

    // The rules about SET.

    static SourceStatement withoutSettings(SourceStatement statement, boolean value) {
        if (!(statement instanceof SourceStatement.Set set)) {
            return statement;
        }
        List<SourceStatement.Setting> left = set.settings().stream().filter(one -> one.value() != value).toList();
        return left.isEmpty()
                ? new SourceStatement.Continue(set.period(), List.of())
                : new SourceStatement.Set(left, set.period(), List.of());
    }
}
