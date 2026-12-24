package cobolparity.oracle.fuzz;

import static cobolparity.oracle.fuzz.SimplerFormulas.mentions;
import static cobolparity.oracle.fuzz.SimplerFormulas.with;

import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceLoop;
import cobolparity.oracle.generator.SourceLoop.Level;
import cobolparity.oracle.generator.SourceLoop.Once;
import cobolparity.oracle.generator.SourceLoop.Times;
import cobolparity.oracle.generator.SourceLoop.Until;
import cobolparity.oracle.generator.SourceLoop.Varying;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** The ways to make what a PERFORM says about its loop simpler. Some of the loops that they give never end. */
final class SimplerLoops {
    private SimplerLoops() {}

    /** The loop without everything that mentions an item. A level goes as a whole. */
    static SourceLoop withoutItems(SourceLoop loop, List<String> names) {
        return switch (loop) {
            case Once once -> once;
            case Times times -> mentions(times.count(), names) ? new Once() : times;
            case Until until -> SimplerConditions.withoutItems(until.condition(), names)
                    .<SourceLoop>map(left -> new Until(until.test(), left))
                    .orElse(new Once());
            case Varying varying -> {
                List<Level> left = varying.levels().stream()
                        .flatMap(level -> withoutItems(level, names).stream())
                        .toList();
                yield left.isEmpty() ? new Once() : new Varying(varying.test(), left);
            }
        };
    }

    private static Optional<Level> withoutItems(Level level, List<String> names) {
        return Reference.mentions(level.item(), names) || mentions(level.from(), names) || mentions(level.by(), names)
                ? Optional.empty()
                : SimplerConditions.withoutItems(level.until(), names)
                        .map(left -> new Level(level.item(), level.from(), level.by(), left));
    }

    /** No loop, fewer levels, a test in front of each pass, or shorter conditions. */
    static List<SourceLoop> withFewerTerms(SourceLoop loop) {
        List<SourceLoop> others = new ArrayList<>();
        if (!(loop instanceof Once)) {
            others.add(new Once());
        }
        if (loop instanceof Varying varying) {
            for (Part part : Part.allOf(varying.levels().size())) {
                List<Level> rest = part.removedFrom(varying.levels());
                if (!rest.isEmpty()) {
                    others.add(new Varying(varying.test(), rest));
                }
            }
        }
        if (loop.testsAfter()) {
            others.add(withTest(loop, ""));
        }
        others.addAll(withOtherConditions(loop, SimplerConditions::withFewerTerms));
        return others;
    }

    private static SourceLoop withTest(SourceLoop loop, String test) {
        return switch (loop) {
            case Until until -> new Until(test, until.condition());
            case Varying varying -> new Varying(test, varying.levels());
            case Once once -> once;
            case Times times -> times;
        };
    }

    /** One loop for each other condition that can stand in the place of one. */
    private static List<SourceLoop> withOtherConditions(
            SourceLoop loop, Function<SourceCondition, List<SourceCondition>> others) {
        List<SourceLoop> variants = new ArrayList<>();
        if (loop instanceof Until until) {
            others.apply(until.condition()).forEach(other -> variants.add(new Until(until.test(), other)));
        }
        if (loop instanceof Varying varying) {
            variants.addAll(withOtherLevels(varying, level -> others.apply(level.until()).stream()
                    .map(other -> new Level(level.item(), level.from(), level.by(), other))
                    .toList()));
        }
        return variants;
    }

    private static List<SourceLoop> withOtherLevels(Varying varying, Function<Level, List<Level>> others) {
        List<SourceLoop> variants = new ArrayList<>();
        for (int i = 0; i < varying.levels().size(); i++) {
            for (Level other : others.apply(varying.levels().get(i))) {
                variants.add(new Varying(varying.test(), with(varying.levels(), i, other)));
            }
        }
        return variants;
    }

    /** One loop for each other way to write one of its terms. */
    static List<SourceLoop> withOtherTerms(SourceLoop loop, Function<Term, List<Term>> others) {
        List<SourceLoop> variants = new ArrayList<>();
        if (loop instanceof Times times) {
            others.apply(times.count()).forEach(other -> variants.add(new Times(other)));
        }
        if (loop instanceof Varying varying) {
            variants.addAll(withOtherLevels(varying, level -> {
                List<Level> levels = new ArrayList<>();
                others.apply(level.from()).forEach(
                        from -> levels.add(new Level(level.item(), from, level.by(), level.until())));
                others.apply(level.by()).forEach(
                        by -> levels.add(new Level(level.item(), level.from(), by, level.until())));
                return levels;
            }));
        }
        variants.addAll(withOtherConditions(
                loop, condition -> SimplerConditions.withOtherTerms(condition, others)));
        return variants;
    }

    /** The loop with each term and each name replaced, as {@link SimplerStatements#replaced} does it. */
    static SourceLoop replaced(SourceLoop loop, UnaryOperator<Term> terms, UnaryOperator<String> names) {
        return loop.replaced(terms, names, condition -> SimplerConditions.replaced(condition, terms, names));
    }

    /** The loop with another condition wherever a condition name stands. */
    static SourceLoop withCondition(SourceLoop loop, String name, SourceCondition other) {
        return withConditions(loop, condition -> SimplerConditions.withCondition(condition, name, other));
    }

    /** The loop in the shortest wording. */
    static SourceLoop plain(SourceLoop loop) {
        return withTest(withConditions(loop, SimplerConditions::plain), loop.testsAfter() ? "TEST AFTER" : "");
    }

    private static SourceLoop withConditions(SourceLoop loop, UnaryOperator<SourceCondition> conditions) {
        return loop.replaced(UnaryOperator.identity(), UnaryOperator.identity(), conditions);
    }
}
