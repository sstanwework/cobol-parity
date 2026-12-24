package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.Statement;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Looks for rules while a program runs. To see what would happen without one takes another run from that point on, so
 * only the first few times that a statement runs are looked at. A program can exercise a rule without being counted for
 * it, but not the other way round.
 */
abstract class RuleFinder implements RunObserver {
    static final int TIMES_LOOKED_AT = 3;

    final Findings findings;
    final WhatIf whatIf;
    private final Map<Statement, Integer> timesRun = new IdentityHashMap<>();

    RuleFinder(Findings findings) {
        this.findings = findings;
        this.whatIf = findings.whatIf();
    }

    @Override
    public final void beforeStatement(Statement statement) {
        next(statement, timesRun.merge(statement, 1, Integer::sum) <= TIMES_LOOKED_AT);
    }

    /** {@code statement} is about to run. @param isLookedAt whether its rules are to be found */
    abstract void next(Statement statement, boolean isLookedAt);

    /** What the items hold now, as a copy. */
    final State now() {
        return whatIf.state();
    }
}
