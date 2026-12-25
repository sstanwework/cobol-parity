package cobolparity.oracle.coverage;

import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.Picture;
import cobolparity.oracle.generator.Selection;
import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceCondition.Relation;
import cobolparity.oracle.generator.SourceConditionName;
import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceLoop;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.InlinePerform;
import cobolparity.oracle.generator.SourceStatement.Perform;
import cobolparity.oracle.generator.SourceStatement.When;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * What a program would have to say if it were read without one of the rules. Such a rule is about what is written, and
 * the compiled program does not tell any more that it was needed.
 *
 * @param rule the rule that is missing
 * @param change writes the program in the other way. It stays the same if it does not need the rule
 */
record Rewriting(Rule rule, UnaryOperator<SourceProgram> change) {
    private static final List<Rewriting> ALL = List.of(
            new Rewriting(Rule.COMPARE_OPERATORS, conditions(OtherConditions::plainOperator)),
            new Rewriting(Rule.COMPARE_TEXT_WITH_NUMBER, besideItems(OtherConditions::numberAsWritten)),
            new Rewriting(Rule.COMPARE_FIGURATIVE, besideItems(OtherConditions::shortFigurative)),
            new Rewriting(Rule.COMPARE_LITERAL_TOO_LONG, besideItems(OtherConditions::shortEnough)),
            new Rewriting(Rule.SIGN_CONDITION, conditions(OtherConditions::otherSign)),
            new Rewriting(Rule.CONDITION_ORDER, conditions(OtherConditions::leftToRight)),
            new Rewriting(Rule.CONDITION_ABBREVIATED, conditions(OtherConditions::withoutShortParts)),
            new Rewriting(
                    Rule.CONDITION_ABBREVIATED_NOT,
                    wholeConditions(whole -> new OtherConditions.OtherNot().read(whole, false))),
            new Rewriting(
                    Rule.CONDITION_ABBREVIATED_PARENTHESES,
                    wholeConditions(whole -> new OtherConditions.InOrder().read(whole))),
            new Rewriting(Rule.CONDITION_NAME, names((picture, name) -> OtherConditions.firstValue(name, picture))),
            new Rewriting(Rule.SET_TRUE, statements(statement -> OtherBranches.withoutSettings(statement, true))),
            new Rewriting(Rule.SET_FALSE, statements(statement -> OtherBranches.withoutSettings(statement, false))),
            new Rewriting(Rule.IF_ELSE, statements(OtherBranches::swapped)),
            new Rewriting(Rule.IF_NEAREST_ELSE, statements(OtherBranches::elseFurtherOut)),
            new Rewriting(Rule.IF_PERIOD, program -> program.withEachList(OtherBranches::withoutPeriods)),
            new Rewriting(Rule.IF_IN_SIZE_ERROR, program -> program.withEachList(OtherBranches::longPhrases)),
            new Rewriting(Rule.SIZE_ERROR_NESTED, statements(OtherBranches::phrasesFurtherOut)),
            new Rewriting(Rule.CONTINUE, statements(OtherBranches::withoutContinue)),
            new Rewriting(Rule.EVALUATE_STACKED_WHEN, evaluates(OtherBranches::lastAlternative)),
            new Rewriting(Rule.EVALUATE_OBJECT, objects((subject, object) -> OtherBranches.otherwiseEqual(object))),
            new Rewriting(Rule.EVALUATE_RANGE, objects((subject, object) -> OtherBranches.lowerEnd(object))),
            new Rewriting(Rule.EVALUATE_NOT, objects((subject, object) -> OtherBranches.rangeWithoutNot(object))),
            new Rewriting(Rule.EVALUATE_ALSO, whens(OtherBranches::firstObjectOnly)),
            new Rewriting(Rule.EVALUATE_TRUE, evaluates(OtherBranches::otherTruth)),
            new Rewriting(Rule.EVALUATE_CONDITION, objects(OtherBranches::otherAnswer)),
            new Rewriting(Rule.EVALUATE_NESTED, statements(OtherBranches::whensFurtherOut)),
            new Rewriting(Rule.PROCEDURE_NAME_IN_SECTION, OtherParagraphs::inAnotherSection),
            new Rewriting(Rule.PROCEDURE_NAME_QUALIFIED, OtherParagraphs::withAnotherQualifier),
            new Rewriting(Rule.AFTER_ORDER, loops(OtherParagraphs::turnedAround)),
            new Rewriting(Rule.EXIT, statements(OtherParagraphs::leaves)),
            new Rewriting(Rule.GROUP_COMPARE, besideGroups(OtherConditions::groupAsNumber)));

    /** Finds the rules without which the program would end in another way. */
    static void find(SourceProgram written, Findings findings) {
        for (Rewriting rewriting : ALL) {
            findings.addIf(rewriting.rule(), () -> {
                SourceProgram other = rewriting.change().apply(written);
                return !other.equals(written) && endsInAnotherWay(findings.whatIf(), other);
            });
        }
    }

    private static boolean endsInAnotherWay(WhatIf whatIf, SourceProgram other) {
        try {
            return whatIf.differsFrom(Frontend.compile(other.source()));
        } catch (UnsupportedFeatureException e) {
            // Without the rule, the program would have no meaning. That says nothing about how it ends.
            return false;
        }
    }

    // What follows makes a change everywhere in a program.

    private static UnaryOperator<SourceProgram> statements(UnaryOperator<SourceStatement> change) {
        return program -> program.withChangedStatements(statement -> Optional.of(change.apply(statement)));
    }

    private static UnaryOperator<SourceProgram> evaluates(UnaryOperator<Evaluate> change) {
        return statements(statement -> statement instanceof Evaluate evaluate ? change.apply(evaluate) : statement);
    }

    /** Changes the objects of every WHEN. */
    private static UnaryOperator<SourceProgram> whens(UnaryOperator<List<Selection>> change) {
        return evaluates(evaluate -> evaluate.withSelections(evaluate.subjects(), whens(evaluate, change)));
    }

    private static List<When> whens(Evaluate evaluate, UnaryOperator<List<Selection>> change) {
        return evaluate.whens().stream()
                .map(when -> new When(when.alternatives().stream().map(change).toList(), when.statements()))
                .toList();
    }

    /** Changes every object. {@code change} gets its subject first. */
    private static UnaryOperator<SourceProgram> objects(BiFunction<Selection, Selection, Selection> change) {
        return evaluates(evaluate -> evaluate.withSelections(evaluate.subjects(), whens(evaluate, objects -> {
            List<Selection> changed = new ArrayList<>();
            for (int i = 0; i < objects.size(); i++) {
                changed.add(change.apply(evaluate.subjects().get(i), objects.get(i)));
            }
            return changed;
        })));
    }

    private static UnaryOperator<SourceProgram> wholeConditions(UnaryOperator<SourceCondition> change) {
        UnaryOperator<List<Selection>> selections = old -> old.stream()
                .map(one -> one instanceof Selection.Whole(SourceCondition condition)
                        ? new Selection.Whole(change.apply(condition))
                        : one)
                .toList();
        return statements(statement -> switch (statement) {
            case SourceStatement.If choice -> choice.withCondition(change.apply(choice.condition()));
            case Evaluate evaluate -> evaluate.withSelections(
                    selections.apply(evaluate.subjects()), whens(evaluate, selections));
            default -> statement;
        }).andThen(loops(
                loop -> loop.replaced(UnaryOperator.identity(), UnaryOperator.identity(), change)))::apply;
    }

    private static UnaryOperator<SourceProgram> loops(UnaryOperator<SourceLoop> change) {
        return statements(statement -> switch (statement) {
            case Perform perform -> perform.withLoop(change.apply(perform.loop()));
            case InlinePerform perform -> perform.withLoop(change.apply(perform.loop()));
            default -> statement;
        });
    }

    /** Changes every condition, each one after those inside of it. */
    private static UnaryOperator<SourceProgram> conditions(UnaryOperator<SourceCondition> change) {
        return wholeConditions(whole -> changed(whole, change));
    }

    private static SourceCondition changed(SourceCondition condition, UnaryOperator<SourceCondition> change) {
        return change.apply(
                condition.withParts(condition.parts().stream().map(part -> changed(part, change)).toList()));
    }

    private static UnaryOperator<SourceProgram> names(
            BiFunction<Picture, SourceConditionName, SourceConditionName> change) {
        return program -> program.withItems(program.items().stream().map(item -> withNames(item, change)).toList());
    }

    /** The item, and every item below it, with each condition name changed. {@code change} gets what it tests first. */
    private static SourceItem withNames(
            SourceItem item, BiFunction<Picture, SourceConditionName, SourceConditionName> change) {
        Picture tested = item.referencedAs();
        return item.withConditionNames(item.conditionNames().stream().map(name -> change.apply(tested, name)).toList())
                .withItems(item.items().stream().map(below -> withNames(below, change)).toList());
    }

    /**
     * Changes what an item is compared with, where the two stand side by side. {@code change} gets the picture of the
     * item first.
     */
    private static UnaryOperator<SourceProgram> besideItems(BiFunction<Picture, Term, Term> change) {
        return program -> {
            BiFunction<Formula, Formula, Formula> beside = (one, other) ->
                    one instanceof Formula.Value(Term.Item(String name)) && other instanceof Formula.Value(Term term)
                            ? new Formula.Value(change.apply(program.pictureOf(name).orElseThrow(), term))
                            : other;
            return names((picture, name) -> name.withValues(name.values().stream()
                            .map(range -> new SourceConditionName.Range(
                                    change.apply(picture, range.low()),
                                    range.high().map(high -> change.apply(picture, high))))
                            .toList()))
                    .andThen(sideBySide(beside))
                    .apply(program);
        };
    }

    /**
     * Changes what a group is compared with, where the two stand side by side. {@code change} gets the length of the
     * group first. A part of a group is text, and no group.
     */
    private static UnaryOperator<SourceProgram> besideGroups(BiFunction<Integer, Term, Term> change) {
        return program -> {
            BiFunction<Formula, Formula, Formula> beside = (one, other) ->
                    one instanceof Formula.Value(Term.Item(String name)) && other instanceof Formula.Value(Term term)
                            && !name.contains(":")
                            ? program.itemOf(name)
                                    .filter(SourceItem::isGroup)
                                    .<Formula>map(group -> new Formula.Value(change.apply(group.size(), term)))
                                    .orElse(other)
                            : other;
            return sideBySide(beside).apply(program);
        };
    }

    /** Changes the other side of each relation and of each object beside its subject, as {@code beside} has it. */
    private static Function<SourceProgram, SourceProgram> sideBySide(BiFunction<Formula, Formula, Formula> beside) {
        return conditions(condition ->
                        condition instanceof Relation(Optional<Formula> left, String operator, Formula right)
                                ? new Relation(
                                        left.map(side -> beside.apply(right, side)),
                                        operator,
                                        left.map(side -> beside.apply(side, right)).orElse(right))
                                : condition)
                .andThen(objects((subject, object) ->
                        subject instanceof Selection.Values from && object instanceof Selection.Values to
                                ? new Selection.Values(
                                        to.negated(),
                                        beside.apply(from.low(), to.low()),
                                        to.high().map(high -> beside.apply(from.low(), high)),
                                        to.thru())
                                : object));
    }
}
