package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/** What a PERFORM says about how often it runs something. */
public sealed interface SourceLoop {
    /** Nothing. */
    record Once() implements SourceLoop {}

    /** {@code count TIMES}. @param count a number or an item */
    record Times(Term count) implements SourceLoop {}

    /** {@code UNTIL}. @param test the words of TEST BEFORE or TEST AFTER, or nothing */
    record Until(String test, SourceCondition condition) implements SourceLoop {}

    /** {@code VARYING}. @param levels the one of VARYING and those of AFTER */
    record Varying(String test, List<Level> levels) implements SourceLoop {
        public Varying {
            levels = List.copyOf(levels);
            if (levels.isEmpty()) {
                throw new IllegalArgumentException("VARYING needs an item");
            }
        }
    }

    /** {@code item FROM from BY by UNTIL until}. */
    record Level(String item, Term from, Term by, SourceCondition until) {}

    /** Whether the condition is tested behind each pass. */
    default boolean testsAfter() {
        return switch (this) {
            case Until until -> until.test().endsWith("AFTER");
            case Varying varying -> varying.test().endsWith("AFTER");
            case Once once -> false;
            case Times times -> false;
        };
    }

    /** The conditions, the outermost first. */
    default List<SourceCondition> conditions() {
        return switch (this) {
            case Until until -> List.of(until.condition());
            case Varying varying -> varying.levels().stream().map(Level::until).toList();
            case Once once -> List.of();
            case Times times -> List.of();
        };
    }

    /** The terms outside of conditions: a count, or the FROM and BY of each level. */
    default List<Term> terms() {
        return switch (this) {
            case Times times -> List.of(times.count());
            case Varying varying -> {
                List<Term> terms = new ArrayList<>();
                varying.levels().forEach(level -> terms.addAll(List.of(level.from(), level.by())));
                yield terms;
            }
            case Once once -> List.of();
            case Until until -> List.of();
        };
    }

    /**
     * This loop with each of its parts replaced.
     *
     * @param names changes the names of the items that VARYING steps
     */
    default SourceLoop replaced(
            UnaryOperator<Term> terms, UnaryOperator<String> names, UnaryOperator<SourceCondition> conditions) {
        return switch (this) {
            case Once once -> once;
            case Times times -> new Times(terms.apply(times.count()));
            case Until until -> new Until(until.test(), conditions.apply(until.condition()));
            case Varying varying -> new Varying(varying.test(), varying.levels().stream()
                    .map(level -> new Level(
                            names.apply(level.item()),
                            terms.apply(level.from()),
                            terms.apply(level.by()),
                            conditions.apply(level.until())))
                    .toList());
        };
    }
}
