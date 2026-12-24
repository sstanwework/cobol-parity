package cobolparity.oracle.coverage;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.Condition;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Initialize;
import cobolparity.ir.Move;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the rules that repair the sign of an item when it is read. Call {@link #finished} after the run.
 *
 * <p>Once an item is repaired, any other statement that reads it would do the same. So a repair counts as well when it
 * is still there at the end.
 */
final class Repairs extends RuleFinder {
    /** The items that have been repaired and not stored since, each with the rule that says so. */
    private final Map<String, Rule> repaired = new HashMap<>();
    /** What the last step did: the items that it stored, and the rule about signs for what it read. */
    private List<String> receivers = List.of();
    private Optional<Rule> rule = Optional.empty();
    private boolean isLastLookedAt;
    private State before;

    Repairs(Findings findings) {
        super(findings);
    }

    @Override
    void next(Statement statement, boolean isLookedAt) {
        begin(receivers(statement), ruleAbout(statement), isLookedAt);
    }

    /** The condition of an IF, an EVALUATE or a loop. It belongs to the statement that began last. */
    @Override
    public void beforeTest(Condition condition) {
        begin(List.of(), Optional.of(Rule.COMPARE_BAD_SIGN), isLastLookedAt);
    }

    private void begin(List<String> receivers, Optional<Rule> rule, boolean isLookedAt) {
        lastIsDone();
        this.receivers = receivers;
        this.rule = rule;
        isLastLookedAt = isLookedAt;
        before = now();
    }

    void finished() {
        lastIsDone();
        repaired.values().forEach(findings::add);
    }

    private void lastIsDone() {
        if (rule.isEmpty()) {
            return;
        }
        State now = now();
        for (String name : now.names()) {
            if (receivers.contains(name)) {
                repaired.remove(name);
            } else if (!Arrays.equals(before.bytes(name), now.bytes(name))) {
                // Nothing but a repair changes an item that is no receiver.
                repaired.put(name, rule.get());
                if (isLastLookedAt) {
                    findings.addUnlessSame(rule.get(), now, name, before.bytes(name));
                }
            }
        }
    }

    private static List<String> receivers(Statement statement) {
        return switch (statement) {
            case Move move -> move.receivers().stream().map(DataReference::name).toList();
            case Initialize initialize -> initialize.items().stream().map(DataReference::name).toList();
            case ArithmeticStatement arithmetic ->
                    WithoutRule.receivers(arithmetic).stream().map(receiver -> receiver.item().name()).toList();
            case Display display -> List.of();
            case Choice choice -> List.of();
            case ControlStatement control -> List.of();
            case Continue nothing -> List.of();
            case StopRun stop -> List.of();
        };
    }

    private static Optional<Rule> ruleAbout(Statement statement) {
        return switch (statement) {
            case Display display -> Optional.of(Rule.STORED_SIGN_REPAIR);
            case Move move -> Optional.of(Rule.STORED_SIGN_REPAIR);
            case Initialize initialize -> Optional.empty();
            case ArithmeticStatement arithmetic -> Optional.of(Rule.OPERAND_SIGN_REPAIR);
            case Choice choice -> Optional.empty();
            case ControlStatement control -> Optional.empty();
            case Continue nothing -> Optional.empty();
            case StopRun stop -> Optional.empty();
        };
    }
}
