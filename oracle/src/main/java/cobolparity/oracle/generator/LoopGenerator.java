package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceLoop.Level;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Receiver;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Draws loops that end after a few passes, whatever the statements inside of them do. Their items belong to the loop
 * alone: other statements read them and never change them. A count can be any item, because it is read only once.
 */
final class LoopGenerator {
    /** Hands out items that no other statement changes. */
    interface Reserve {
        /** @return nothing if the program has no room for another item */
        Optional<SourceItem> item(Picture picture, Optional<Term> value);
    }

    /**
     * @param before statements that have to stand directly in front of the PERFORM
     * @param first statements that have to come first in each pass
     * @param passes how many passes there are at most, and 1 if there is none
     * @param items the items that the loop steps
     */
    record Drawn(
            List<SourceStatement> before,
            SourceLoop loop,
            List<SourceStatement> first,
            int passes,
            List<String> items) {
        Drawn(List<SourceStatement> before, SourceLoop loop, int passes) {
            this(before, loop, List.of(), passes, List.of());
        }
    }

    private static final int MOST_LEVELS = 4;

    private final Choices choices;
    private final Limits limits;
    private final ConditionGenerator conditions;
    private final List<SourceItem> items;
    private final List<SourceItem> numbers;
    private final Reserve reserve;

    /** @param numbers those of the items that are numeric */
    LoopGenerator(
            Choices choices,
            Limits limits,
            ConditionGenerator conditions,
            List<SourceItem> items,
            List<SourceItem> numbers,
            Reserve reserve) {
        this.choices = choices;
        this.limits = limits;
        this.conditions = conditions;
        this.items = items;
        this.numbers = numbers;
        this.reserve = reserve;
    }

    /** A loop for an inline PERFORM. */
    Optional<Drawn> inline() {
        return switch (choices.below(10)) {
            case 0 -> Optional.of(new Drawn(List.of(), new SourceLoop.Once(), 1));
            case 1, 2, 3 -> Optional.of(times());
            case 4, 5 -> counter().map(counter -> {
                Drawn loop = until(counter);
                return new Drawn(loop.before(), loop.loop(), List.of(addOne(counter)), loop.passes(), List.of(counter));
            });
            default -> varying();
        };
    }

    /** A loop for the PERFORM of a range. @param counter the item to which the range adds 1 at its start */
    Optional<Drawn> ofRange(Optional<String> counter) {
        if (counter.isPresent() && choices.below(3) < 2) {
            return Optional.of(until(counter.get()));
        }
        return switch (choices.below(8)) {
            case 0, 1, 2, 3 -> Optional.of(new Drawn(List.of(), new SourceLoop.Once(), 1));
            case 4, 5 -> Optional.of(times());
            default -> varying();
        };
    }

    /** An item that counts passes. It starts with 0. */
    Optional<String> counter() {
        Picture picture = Picture.plainNumber(choices.between(2, 4), 0, choices.oneIn(2));
        return reserve.item(picture, Optional.of(number(0))).map(SourceItem::name);
    }

    private static Term.Number number(int value) {
        return new Term.Number(String.valueOf(value));
    }

    private static SourceStatement move(Term sender, String receiver) {
        return new Move(sender, List.of(receiver), false, List.of());
    }

    static SourceStatement addOne(String item) {
        return new Arithmetic(
                new Calculation.Listing("ADD", List.of(number(1)), "TO", Optional.empty(), Optional.empty()),
                List.of(new Receiver(item, false)),
                List.of(),
                false,
                false,
                List.of());
    }

    private Drawn times() {
        int count = choices.below(5);
        List<SourceItem> counts = numbers.stream()
                .filter(item -> item.picture().scale() == 0 && item.picture().whole() > 0)
                .toList();
        if (counts.isEmpty() || choices.oneIn(3)) {
            String written = choices.pick(List.of("", "", "+", "0")) + count;
            return new Drawn(List.of(), new SourceLoop.Times(new Term.Number(written)), Math.max(count, 1));
        }
        String item = choices.pick(counts).name();
        // An unsigned item has no sign to lose.
        Term.Number value = number(choices.oneIn(6) ? -count : count);
        return new Drawn(List.of(move(value, item)), new SourceLoop.Times(new Term.Item(item)), Math.max(count, 1));
    }

    /** Until the counter has reached a number. Nothing but the loop itself can set it back. */
    private Drawn until(String counter) {
        int passes = choices.between(0, 4);
        boolean startsAgain = choices.oneIn(2);
        String operator = startsAgain && passes > 0 ? choices.pick(List.of("=", ">=", "NOT <")) : ">=";
        SourceCondition condition = orSomethingElse(compared(counter, operator, passes));
        return new Drawn(
                startsAgain ? List.of(move(number(0), counter)) : List.of(),
                new SourceLoop.Until(test(), condition),
                Math.max(passes, 1));
    }

    private String test() {
        return choices.pick(List.of(
                "", "", "", "TEST BEFORE", "WITH TEST BEFORE", "TEST AFTER", "WITH TEST AFTER", "WITH TEST AFTER"));
    }

    private static SourceCondition compared(String item, String operator, int with) {
        return new SourceCondition.Relation(
                Optional.of(new Formula.Value(new Term.Item(item))), operator, new Formula.Value(number(with)));
    }

    /** The condition, or one that can end the loop earlier as well. */
    private SourceCondition orSomethingElse(SourceCondition condition) {
        if (items.isEmpty() || !choices.oneIn(4)) {
            return condition;
        }
        SourceCondition other = conditions.condition();
        SourceCondition joined = choices.oneIn(2)
                ? new SourceCondition.Joined("OR", condition, other)
                : new SourceCondition.Joined("OR", other, condition);
        return limits.allowCondition(joined) ? joined : condition;
    }

    /** One item of VARYING or AFTER, and how many of its values do not end the loop. */
    private record Counted(Level level, int passes) {}

    private Optional<Drawn> varying() {
        int levels = choices.oneIn(3) ? choices.between(2, MOST_LEVELS) : 1;
        String test = test();
        List<SourceStatement> before = new ArrayList<>();
        List<Level> all = new ArrayList<>();
        List<String> stepped = new ArrayList<>();
        int passes = 1;
        for (int i = 0; i < levels; i++) {
            Optional<Counted> level = level(levels == 1 ? 4 : 5 - levels, stepped, before);
            if (level.isEmpty()) {
                return Optional.empty();
            }
            all.add(level.get().level());
            stepped.add(level.get().level().item());
            // With TEST AFTER there is a pass for the value that ends the loop.
            passes *= level.get().passes() + (test.endsWith("AFTER") ? 1 : 0);
        }
        return Optional.of(new Drawn(before, new SourceLoop.Varying(test, all), List.of(), passes, stepped));
    }

    /**
     * @param mostSteps how often the item can step before it gets to its end
     * @param outer the items of the levels further out
     * @param before gets the statements that the level needs in front of the loop
     */
    private Optional<Counted> level(int mostSteps, List<String> outer, List<SourceStatement> before) {
        int steps = choices.between(1, mostSteps);
        int start = choices.below(4);
        int step = choices.between(1, 2);
        int end = start + step * steps;
        boolean isDown = choices.oneIn(4);
        boolean hasTenths = choices.oneIn(6);
        // Nothing is lost on the way, so the item gets to the other side of its end.
        Picture picture = Picture.plainNumber(choices.between(2, 3), hasTenths ? 1 : 0, isDown || choices.oneIn(3));
        Optional<String> reserved = reserve.item(picture, Optional.empty()).map(SourceItem::name);
        if (reserved.isEmpty()) {
            return Optional.empty();
        }
        String item = reserved.get();
        Term from = number(isDown ? end : start);
        if (!isDown && !outer.isEmpty() && choices.oneIn(3)) {
            from = new Term.Item(outer.getLast());
            end = Math.max(end, 4);
            // The outer item can be a little below zero at its end.
            steps = end + 4;
        } else if (start == 0 && !isDown && choices.oneIn(4)) {
            from = new Term.Figurative("ZERO");
        }
        Term by = new Term.Number((isDown ? "-" : choices.pick(List.of("", "", "+"))) + step + (hasTenths ? ".0" : ""));
        Optional<String> stepItem =
                choices.oneIn(5) ? reserve.item(picture, Optional.empty()).map(SourceItem::name) : Optional.empty();
        if (stepItem.isPresent()) {
            before.add(move(by, stepItem.get()));
            by = new Term.Item(stepItem.get());
        }
        SourceCondition until = isDown
                ? compared(item, choices.pick(List.of("<", "<=")), start)
                : compared(item, choices.pick(List.of(">", ">=", "NOT <")), end);
        // At the end itself, the operators differ.
        return Optional.of(new Counted(new Level(item, from, by, orSomethingElse(until)), steps + 1));
    }
}
