package cobolparity.oracle.coverage;

import cobolparity.ir.Choice;
import cobolparity.ir.Condition;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Times;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Finds the rules about conditions while a program runs. Call {@link #finished} after the run. */
final class DecisionRules extends RuleFinder {
    /** The last statement if it is an IF or EVALUATE to look at, and what the items held before it. */
    private Optional<Choice> last = Optional.empty();
    private State before;
    private final List<Decision.LiteralRead> literals = new ArrayList<>();

    DecisionRules(Findings findings) {
        super(findings);
    }

    @Override
    void next(Statement statement, boolean isLookedAt) {
        lastIsDone(Optional.of(statement));
        if (statement instanceof StopRun && whatIf.surroundings().isInBranch(statement)) {
            findings.addIf(
                    Rule.IF_STOP_RUN,
                    () -> whatIf.matters(now(), whatIf.atTheEnd(), now(), whatIf.behind(statement)));
        }
        if (statement instanceof Choice choice && isLookedAt) {
            last = Optional.of(choice);
            before = now();
            literals.clear();
        }
    }

    // The test of a loop or the end of a paragraph can follow an IF without any statement in between.

    @Override
    public void atEnd(int position) {
        lastIsDone(Optional.empty());
    }

    @Override
    public void beforeTest(Times loop, int counter) {
        lastIsDone(Optional.empty());
    }

    @Override
    public void beforeTest(Condition condition) {
        boolean isPartOfLast = last.isPresent()
                && last.get().branches().stream().anyMatch(branch -> branch.condition() == condition);
        if (!isPartOfLast) {
            lastIsDone(Optional.empty());
        }
    }

    @Override
    public void literalRead(NumericLiteral literal, BigDecimal number) {
        literals.add(new Decision.LiteralRead(literal, number));
    }

    void finished() {
        lastIsDone(Optional.empty());
    }

    /** @param next the statement that the engine goes on with, if it is one */
    private void lastIsDone(Optional<Statement> next) {
        if (last.isEmpty()) {
            return;
        }
        Choice choice = last.get();
        last = Optional.empty();
        Decision.Step step = new Decision.Step(choice, before, literals);
        Decision actual = new Decision(step).run();
        boolean sameBranch = actual.chosen().isEmpty()
                || next.filter(statement -> statement == actual.chosen().getFirst()).isPresent();
        if (!sameBranch || !actual.state.holdsTheSameAs(now())) {
            throw new IllegalStateException("the engine has decided line " + choice.line() + " in another way");
        }
        for (DecisionWithoutRule other : DecisionWithoutRule.ALL) {
            findings.addIf(other.rule(), () -> {
                Decision result = other.decision().apply(step).run();
                return whatIf.matters(
                        actual.state,
                        whatIf.startOf(actual.chosen(), choice),
                        result.state,
                        whatIf.startOf(result.chosen(), choice));
            });
        }
    }
}
