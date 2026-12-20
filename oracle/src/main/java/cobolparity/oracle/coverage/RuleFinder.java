package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.DataItem;
import cobolparity.ir.Statement;
import cobolparity.runtime.Field;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Looks for rules while a program runs. To see what would happen without one takes another run from that point on, so
 * only the first few times that a statement runs are looked at. A program can exercise a rule without being counted for
 * it, but not the other way round.
 */
abstract class RuleFinder implements RunObserver {
    private static final int TIMES_LOOKED_AT = 3;

    final Findings findings;
    final WhatIf whatIf;
    /** The items in storage, which always show what they hold by then. */
    final Map<String, Field> items = new HashMap<>();
    private final Map<Statement, Integer> timesRun = new IdentityHashMap<>();

    RuleFinder(Findings findings) {
        this.findings = findings;
        this.whatIf = findings.whatIf();
    }

    @Override
    public final void started(DataItem item, Field field) {
        items.put(item.name(), field);
    }

    @Override
    public final void beforeStatement(Statement statement) {
        next(statement, timesRun.merge(statement, 1, Integer::sum) <= TIMES_LOOKED_AT);
    }

    /** {@code statement} is about to run. @param isLookedAt whether its rules are to be found */
    abstract void next(Statement statement, boolean isLookedAt);

    /** What the items hold now. */
    final State now() {
        return new State(items);
    }
}
