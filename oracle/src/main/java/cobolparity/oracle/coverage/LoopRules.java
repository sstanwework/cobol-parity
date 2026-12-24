package cobolparity.oracle.coverage;

import cobolparity.engine.Detour;
import cobolparity.engine.OpenPerform;
import cobolparity.ir.Condition;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.DataReference;
import cobolparity.ir.Exit;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Level;
import cobolparity.ir.Loop;
import cobolparity.ir.Move;
import cobolparity.ir.Once;
import cobolparity.ir.Perform;
import cobolparity.ir.Statement;
import cobolparity.ir.Times;
import cobolparity.ir.Until;
import cobolparity.ir.Update;
import cobolparity.ir.Varying;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Finds the rules about loops and the ways out of them. Call {@link #finished} after the run. */
final class LoopRules extends RuleFinder {
    private static final BigDecimal MOST_PASSES = BigDecimal.valueOf(Long.MAX_VALUE);

    /** A loop that has begun. */
    private static final class Begun {
        private final ControlStatement statement;
        private final State before;
        private int tests;
        /** The count of TIMES. */
        private long count;
        /** What each item of an AFTER held before it got its start value the last time. */
        private final Map<String, byte[]> beforeStart = new HashMap<>();

        Begun(ControlStatement statement, State before) {
            this.statement = statement;
            this.before = before;
        }
    }

    /** What a condition, a start or a step belongs to. @param level 0 for the one of VARYING or UNTIL */
    private record Part(Loop loop, int level) {}

    /** A test of the outermost condition of a VARYING. */
    private record Test(Begun begun, Varying loop, int position) {}

    // All of this is about identity, because two loops can be equal.
    private final Map<Loop, Begun> loops = new IdentityHashMap<>();
    private final Map<Object, Part> parts = new IdentityHashMap<>();
    /** The last event, if it was such a test. The next event tells whether the loop goes on. */
    private Optional<Test> lastTest = Optional.empty();

    LoopRules(Findings findings) {
        super(findings);
    }

    @Override
    void next(Statement statement, boolean isLookedAt) {
        lastTestIsDone(false);
        switch (statement) {
            case Perform perform -> begins(perform, perform.loop(), isLookedAt);
            case InlinePerform perform -> {
                begins(perform, perform.loop(), isLookedAt);
                if (isLookedAt) {
                    findings.addIf(Rule.PERFORM_INLINE, () -> whatIf.matters(whatIf.now().at(whatIf.behind(perform))));
                }
            }
            case Exit exit when isLookedAt -> exits(exit);
            case Move move when parts.containsKey(move) -> starts(parts.get(move), move);
            case Update step when parts.containsKey(step) -> steps(parts.get(step), step);
            default -> {}
        }
    }

    private void begins(ControlStatement statement, Loop loop, boolean isLookedAt) {
        loops.remove(loop);
        if (!isLookedAt || loop instanceof Once) {
            return;
        }
        loops.put(loop, new Begun(statement, now()));
        switch (loop) {
            case Until until -> {
                parts.put(until.condition(), new Part(until, 0));
                if (until.testAfter()) {
                    // The test is the last step of the statement.
                    Detour test = whatIf.now().at(whatIf.behind(statement) - 1);
                    findings.addIf(Rule.LOOP_TEST_AFTER, () -> whatIf.matters(test));
                }
            }
            case Varying varying -> {
                for (int i = 0; i < varying.levels().size(); i++) {
                    Level level = varying.levels().get(i);
                    Part part = new Part(varying, i);
                    parts.put(level.start(), part);
                    parts.put(level.step(), part);
                    parts.put(level.until(), part);
                }
            }
            case Times times -> {}
            case Once once -> {}
        }
    }

    // TIMES

    @Override
    public void counted(Times loop, int counter) {
        Begun begun = loops.get(loop);
        if (begun == null) {
            return;
        }
        Detour now = whatIf.now();
        begun.count = now.counters().get(counter);
        if (begun.count <= 0) {
            findings.addIf(Rule.TIMES_NONE, () -> whatIf.matters(now.withCounter(counter, 1)));
        }
        if (loop.count() instanceof DataReference item) {
            Field field = State.copy(items.get(item.name()));
            if (Bytes.hasBadByte(field)) {
                findings.addIf(
                        Rule.TIMES_BAD_BYTES,
                        () -> whatIf.matters(now.withCounter(counter, Bytes.whole(field, false))));
            } else {
                findings.addIf(
                        Rule.TIMES_64_BITS,
                        () -> whatIf.matters(
                                now.withCounter(counter, Numbers.read(field).min(MOST_PASSES).longValue())));
            }
        }
    }

    @Override
    public void beforeTest(Times loop, int counter) {
        lastTestIsDone(false);
        Begun begun = loops.get(loop);
        if (begun == null || !(loop.count() instanceof DataReference item) || begun.tests++ > TIMES_LOOKED_AT) {
            return;
        }
        Detour now = whatIf.now();
        long left = now.counters().get(counter);
        long again = Numbers.readInteger(State.copy(items.get(item.name()))) - (begun.count - left);
        if (Math.max(0, again) != Math.max(0, left)) {
            findings.addIf(Rule.TIMES_ONCE, () -> whatIf.matters(now.withCounter(counter, again)));
        }
    }

    // UNTIL and VARYING

    @Override
    public void beforeTest(Condition condition) {
        lastTestIsDone(false);
        Part part = parts.get(condition);
        if (part == null || part.level() > 0 || !loops.containsKey(part.loop())) {
            return;
        }
        Begun begun = loops.get(part.loop());
        Detour now = whatIf.now();
        boolean testsBefore = switch (part.loop()) {
            case Until until -> !until.testAfter();
            case Varying varying -> {
                lastTest = Optional.of(new Test(begun, varying, now.position()));
                yield !varying.testAfter();
            }
            case Times times -> false;
            case Once once -> false;
        };
        if (begun.tests++ == 0 && testsBefore) {
            // The first pass would run whatever the condition says.
            findings.addIf(Rule.LOOP_TEST_BEFORE, () -> whatIf.matters(now.at(now.position() + 1)));
        }
    }

    @Override
    public void opened(OpenPerform perform) {
        lastTestIsDone(true);
    }

    @Override
    public void atEnd(int position) {
        lastTestIsDone(false);
    }

    void finished() {
        lastTestIsDone(false);
    }

    /** @param startsPass whether a PERFORM of a range has just started a pass */
    private void lastTestIsDone(boolean startsPass) {
        if (lastTest.isEmpty()) {
            return;
        }
        Test test = lastTest.get();
        lastTest = Optional.empty();
        int here = whatIf.here();
        boolean goesOn = startsPass || test.position() < here && here < whatIf.behind(test.begun().statement);
        if (goesOn) {
            return;
        }
        List<Level> levels = test.loop().levels();
        if (test.loop().testAfter()) {
            Calculation step = calculation(levels.getFirst().step(), now());
            findings.addIf(Rule.VARYING_TEST_AFTER, () -> whatIf.matters(now(), step.run().state));
        } else {
            State other = now();
            test.begun().beforeStart.forEach(other::set);
            findings.addIf(Rule.AFTER_RESTART, () -> whatIf.matters(now(), other));
        }
    }

    private static Calculation calculation(Update step, State before) {
        return new Calculation(new Calculation.Step(step, before, List.of()));
    }

    /** An item is about to get its start value. */
    private void starts(Part part, Move start) {
        Begun begun = loops.get(part.loop());
        if (begun != null && part.level() > 0) {
            String item = start.receivers().getFirst().name();
            begun.beforeStart.put(item, now().bytes(item));
        }
    }

    /** An item is about to step. */
    private void steps(Part part, Update step) {
        Begun begun = loops.get(part.loop());
        if (begun == null) {
            return;
        }
        State before = now();
        State actual = calculation(step, before).run().state;
        int behind = whatIf.behind(step);
        findings.addIf(Rule.VARYING_STEP, () -> {
            State other = new WithSizeError(new Calculation.Step(step, before, List.of())).run().state;
            return whatIf.matters(actual, behind, other, behind);
        });
        String stepped = step.receivers().getFirst().item().name();
        if (step.operand() instanceof DataReference(String by, var byIndices, var byPart) && !by.equals(stepped)
                && !Arrays.equals(before.bytes(by), begun.before.bytes(by))) {
            findings.addIf(Rule.VARYING_STEP_AGAIN, () -> {
                State other = calculation(step, before.with(by, begun.before.bytes(by))).run().state;
                other.set(by, actual.bytes(by));
                return whatIf.matters(actual, behind, other, behind);
            });
        }
    }

    /** Keeps the bytes of a receiver when the result does not fit, as with ON SIZE ERROR. */
    private static final class WithSizeError extends Calculation {
        WithSizeError(Step step) {
            super(step);
        }

        @Override
        boolean protects() {
            return true;
        }
    }

    // EXIT PERFORM

    private void exits(Exit exit) {
        List<InlinePerform> around = whatIf.surroundings().loopsAround(exit);
        Detour now = whatIf.now();
        switch (exit.part()) {
            case PERFORM -> {
                findings.addIf(Rule.EXIT_PERFORM, () -> whatIf.matters(now.at(whatIf.behind(exit))));
                if (around.getLast().loop() instanceof Varying varying && varying.levels().size() > 1) {
                    // Only the innermost loop would be left. The one around it would test or step next.
                    int step = whatIf.startOf(varying.levels().get(varying.levels().size() - 2).step());
                    findings.addIf(
                            Rule.EXIT_PERFORM_AFTER,
                            () -> whatIf.matters(now.at(varying.testAfter() ? step - 1 : step)));
                }
                if (around.size() > 1) {
                    findings.addIf(
                            Rule.EXIT_PERFORM_INNERMOST,
                            () -> whatIf.matters(now.at(whatIf.behind(around.get(around.size() - 2)))));
                }
            }
            case PERFORM_CYCLE -> findings.addIf(
                    Rule.EXIT_PERFORM_CYCLE, () -> whatIf.matters(now.at(whatIf.behind(around.getLast()))));
            case PARAGRAPH, SECTION -> {}
        }
    }
}
