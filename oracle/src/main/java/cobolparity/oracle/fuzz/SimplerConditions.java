package cobolparity.oracle.fuzz;

import static cobolparity.oracle.fuzz.SimplerFormulas.with;

import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.Selection;
import cobolparity.oracle.generator.Selection.Values;
import cobolparity.oracle.generator.Selection.Whole;
import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceCondition.Distributed;
import cobolparity.oracle.generator.SourceCondition.Name;
import cobolparity.oracle.generator.SourceCondition.Relation;
import cobolparity.oracle.generator.SourceCondition.Test;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** The ways to make a condition simpler, or what stands behind EVALUATE and WHEN. */
final class SimplerConditions {
    private SimplerConditions() {}

    /** The condition without everything that mentions one of the names, if something is left. */
    static Optional<SourceCondition> withoutItems(SourceCondition condition, List<String> names) {
        if (condition instanceof Name name && Reference.mentions(name.name(), names)) {
            return Optional.empty();
        }
        List<Formula> sides = condition.sides().stream()
                .flatMap(side -> SimplerFormulas.withoutItems(side, names).stream())
                .toList();
        if (sides.size() < condition.sides().size()) {
            return Optional.empty();
        }
        List<SourceCondition> parts = condition.parts().stream()
                .flatMap(part -> withoutItems(part, names).stream())
                .toList();
        // A condition that lost one part is the other part.
        return parts.size() < condition.parts().size()
                ? parts.stream().findFirst()
                : Optional.of(condition.withSides(sides).withParts(parts));
    }

    static List<SourceCondition> withFewerTerms(SourceCondition condition) {
        return variants(condition, part -> {
            List<SourceCondition> others = new ArrayList<>(part.parts());
            if (part instanceof Distributed distributed) {
                for (Formula side : distributed.inner().sides()) {
                    others.add(new Relation(Optional.of(distributed.left()), distributed.operator(), side));
                }
            }
            if (part instanceof Relation relation) {
                for (String operator : simplerOperators(relation)) {
                    others.add(new Relation(relation.left(), operator, relation.right()));
                }
            }
            if (part instanceof Test test && test.words().contains("NOT ")) {
                others.add(new Test(test.side(), test.words().replace("NOT ", "")));
            }
            others.addAll(withOtherSides(part, SimplerFormulas::withFewerTerms));
            others.addAll(withOtherSides(part, SimplerConditions::asNumber));
            return others;
        });
    }

    /** Operators with fewer words or characters. Behind a side that is left out, there does not have to be one. */
    private static List<String> simplerOperators(Relation relation) {
        String operator = SourceCondition.shortest(relation.operator());
        List<String> simpler = new ArrayList<>();
        if (relation.left().isEmpty()) {
            simpler.add("");
        }
        simpler.add(relation.operator().replace("NOT ", ""));
        switch (operator) {
            case "<>" -> simpler.add("=");
            case "<=" -> simpler.add("<");
            case ">=" -> simpler.add(">");
            default -> {}
        }
        simpler.removeIf(relation.operator()::equals);
        return simpler;
    }

    /** A number in the place of a text, if that is all there is on a side. */
    private static List<Formula> asNumber(Formula side) {
        return side instanceof Formula.Value(Term term)
                        && (term instanceof Term.Text || term instanceof Term.Figurative)
                ? List.of(new Formula.Value(new Term.Number("0")))
                : List.of();
    }

    static List<SourceCondition> withOtherTerms(SourceCondition condition, Function<Term, List<Term>> others) {
        return variants(condition, part -> withOtherSides(part, side -> SimplerFormulas.withOtherTerms(side, others)));
    }

    private static List<SourceCondition> withOtherSides(
            SourceCondition condition, Function<Formula, List<Formula>> others) {
        List<SourceCondition> variants = new ArrayList<>();
        for (int i = 0; i < condition.sides().size(); i++) {
            for (Formula other : others.apply(condition.sides().get(i))) {
                variants.add(condition.withSides(with(condition.sides(), i, other)));
            }
        }
        return variants;
    }

    /** All conditions in which one part, or the whole, is replaced. */
    private static List<SourceCondition> variants(
            SourceCondition condition, Function<SourceCondition, List<SourceCondition>> others) {
        List<SourceCondition> variants = new ArrayList<>(others.apply(condition));
        for (int i = 0; i < condition.parts().size(); i++) {
            for (SourceCondition other : variants(condition.parts().get(i), others)) {
                variants.add(condition.withParts(with(condition.parts(), i, other)));
            }
        }
        return variants;
    }

    /** The condition with each term and each condition name replaced. */
    static SourceCondition replaced(SourceCondition condition, UnaryOperator<Term> terms, UnaryOperator<String> names) {
        if (condition instanceof Name name) {
            return new Name(names.apply(name.name()));
        }
        return condition
                .withSides(condition.sides().stream()
                        .map(side -> SimplerFormulas.replaced(side, terms))
                        .toList())
                .withParts(condition.parts().stream()
                        .map(part -> replaced(part, terms, names))
                        .toList());
    }

    /** The condition with another one wherever a condition name stands. */
    static SourceCondition withCondition(SourceCondition condition, String name, SourceCondition other) {
        return condition.equals(new Name(name))
                ? other
                : condition.withParts(condition.parts().stream()
                        .map(part -> withCondition(part, name, other))
                        .toList());
    }

    /** The condition with every operator written in the shortest way. */
    static SourceCondition plain(SourceCondition condition) {
        SourceCondition plain = switch (condition) {
            case Relation relation ->
                new Relation(relation.left(), SourceCondition.shortest(relation.operator()), relation.right());
            case Test test -> new Test(test.side(), SourceCondition.shortest(test.words()));
            case Distributed distributed -> new Distributed(
                    distributed.left(), SourceCondition.shortest(distributed.operator()), distributed.inner());
            default -> condition;
        };
        return plain.withParts(plain.parts().stream().map(SimplerConditions::plain).toList());
    }

    // What stands behind EVALUATE and WHEN

    static Optional<Selection> withoutItems(Selection selection, List<String> names) {
        return switch (selection) {
            case Selection.Any any -> Optional.of(any);
            case Selection.Truth truth -> Optional.of(truth);
            case Whole whole -> withoutItems(whole.condition(), names).map(Whole::new);
            case Values values -> {
                Optional<Formula> low = SimplerFormulas.withoutItems(values.low(), names);
                Optional<Formula> high = values.high().flatMap(end -> SimplerFormulas.withoutItems(end, names));
                // A range that lost one end is the other end.
                yield low.isPresent()
                        ? Optional.of(new Values(values.negated(), low.get(), high, values.thru()))
                        : high.map(end -> new Values(values.negated(), end, Optional.empty(), values.thru()));
            }
        };
    }

    static List<Selection> withFewerTerms(Selection selection) {
        return switch (selection) {
            case Selection.Any any -> List.of();
            case Selection.Truth truth -> List.of();
            case Whole whole -> withFewerTerms(whole.condition()).stream().<Selection>map(Whole::new).toList();
            case Values values -> {
                List<Selection> others = new ArrayList<>();
                values.high().ifPresent(high -> {
                    others.add(new Values(values.negated(), values.low(), Optional.empty(), values.thru()));
                    others.add(new Values(values.negated(), high, Optional.empty(), values.thru()));
                });
                if (values.negated()) {
                    others.add(new Values(false, values.low(), values.high(), values.thru()));
                }
                others.addAll(withOtherEnds(values, SimplerFormulas::withFewerTerms));
                yield others;
            }
        };
    }

    static List<Selection> withOtherTerms(Selection selection, Function<Term, List<Term>> others) {
        return switch (selection) {
            case Selection.Any any -> List.of();
            case Selection.Truth truth -> List.of();
            case Whole whole ->
                withOtherTerms(whole.condition(), others).stream().<Selection>map(Whole::new).toList();
            case Values values -> withOtherEnds(values, end -> SimplerFormulas.withOtherTerms(end, others));
        };
    }

    private static List<Selection> withOtherEnds(Values values, Function<Formula, List<Formula>> others) {
        List<Selection> variants = new ArrayList<>();
        for (Formula low : others.apply(values.low())) {
            variants.add(new Values(values.negated(), low, values.high(), values.thru()));
        }
        for (Formula high : values.high().map(others).orElse(List.of())) {
            variants.add(new Values(values.negated(), values.low(), Optional.of(high), values.thru()));
        }
        return variants;
    }

    static Selection replaced(Selection selection, UnaryOperator<Term> terms, UnaryOperator<String> names) {
        return switch (selection) {
            case Selection.Any any -> any;
            case Selection.Truth truth -> truth;
            case Whole whole -> new Whole(replaced(whole.condition(), terms, names));
            case Values values -> new Values(
                    values.negated(),
                    SimplerFormulas.replaced(values.low(), terms),
                    values.high().map(high -> SimplerFormulas.replaced(high, terms)),
                    values.thru());
        };
    }

    static Selection plain(Selection selection) {
        return switch (selection) {
            case Selection.Any any -> any;
            case Selection.Truth truth -> truth;
            case Whole whole -> new Whole(plain(whole.condition()));
            case Values values -> new Values(values.negated(), values.low(), values.high(), "THRU");
        };
    }
}
