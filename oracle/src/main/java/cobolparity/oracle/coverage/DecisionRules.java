package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.Choice;
import cobolparity.ir.DataItem;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.runtime.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Finds the rules about conditions while a program runs. Call {@link #finished} after the run. */
final class DecisionRules implements RunObserver {
    private final Findings findings;
    private final Map<String, Field> items = new HashMap<>();
    /** The last statement if it is an IF or EVALUATE, and what the items held before it. */
    private Optional<Choice> last = Optional.empty();
    private State before;
    private final List<Decision.LiteralRead> literals = new ArrayList<>();

    DecisionRules(Findings findings) {
        this.findings = findings;
    }

    @Override
    public void started(DataItem item, Field field) {
        items.put(item.name(), field);
    }

    @Override
    public void beforeStatement(Statement next) {
        lastIsDone(Optional.of(next));
        WhatIf whatIf = findings.whatIf();
        if (next instanceof StopRun && whatIf.isInBranch(next)) {
            State now = new State(items);
            findings.addIf(Rule.IF_STOP_RUN, () -> whatIf.matters(now, List.of(), now, whatIf.behind(next)));
        }
        if (next instanceof Choice choice) {
            last = Optional.of(choice);
            before = new State(items);
            literals.clear();
        }
    }

    @Override
    public void literalRead(NumericLiteral literal, BigDecimal number) {
        literals.add(new Decision.LiteralRead(literal, number));
    }

    void finished() {
        lastIsDone(Optional.empty());
    }

    /** @param next the statement that the engine goes on with */
    private void lastIsDone(Optional<Statement> next) {
        if (last.isEmpty()) {
            return;
        }
        Choice choice = last.get();
        last = Optional.empty();
        Decision.Step step = new Decision.Step(choice, before, literals);
        Decision actual = new Decision(step).run();
        List<Statement> behind = findings.whatIf().behind(choice);
        List<Statement> rest = WhatIf.together(actual.chosen(), behind);
        boolean sameStatement = next.map(statement -> !rest.isEmpty() && rest.getFirst() == statement)
                .orElse(rest.isEmpty());
        if (!sameStatement || !actual.state.holdsTheSameAs(new State(items))) {
            throw new IllegalStateException("the engine has decided line " + choice.line() + " in another way");
        }
        for (DecisionWithoutRule other : DecisionWithoutRule.ALL) {
            findings.addIf(other.rule(), () -> {
                Decision result = other.decision().apply(step).run();
                return findings.whatIf().matters(
                        actual.state, rest, result.state, WhatIf.together(result.chosen(), behind));
            });
        }
    }
}
