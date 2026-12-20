package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.runtime.Field;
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
final class Repairs implements RunObserver {
    private final Findings findings;
    private final Map<String, Field> items = new HashMap<>();
    /** The items that have been repaired and not stored since, each with the rule that says so. */
    private final Map<String, Rule> repaired = new HashMap<>();
    private Optional<Statement> last = Optional.empty();
    private State before;

    Repairs(Findings findings) {
        this.findings = findings;
    }

    @Override
    public void started(DataItem item, Field field) {
        items.put(item.name(), field);
    }

    @Override
    public void beforeStatement(Statement next) {
        lastIsDone(WhatIf.together(List.of(next), findings.whatIf().behind(next)));
        last = Optional.of(next);
        before = new State(items);
    }

    void finished() {
        lastIsDone(List.of());
        repaired.values().forEach(findings::add);
    }

    /** @param rest what runs from here on */
    private void lastIsDone(List<Statement> rest) {
        if (last.isEmpty()) {
            return;
        }
        State now = new State(items);
        List<String> receivers = receivers(last.get());
        for (String name : now.names()) {
            if (receivers.contains(name)) {
                repaired.remove(name);
            } else if (!Arrays.equals(before.bytes(name), now.bytes(name))) {
                // Nothing but a repair changes an item that is no receiver.
                ruleAbout(last.get()).ifPresent(rule -> {
                    repaired.put(name, rule);
                    findings.addUnlessSame(rule, now, name, before.bytes(name), rest);
                });
            }
        }
    }

    private static List<String> receivers(Statement statement) {
        return switch (statement) {
            case Move move -> move.receivers().stream().map(DataReference::name).toList();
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
            case ArithmeticStatement arithmetic -> Optional.of(Rule.OPERAND_SIGN_REPAIR);
            case Choice choice -> Optional.of(Rule.COMPARE_BAD_SIGN);
            case ControlStatement control -> Optional.empty();
            case Continue nothing -> Optional.empty();
            case StopRun stop -> Optional.empty();
        };
    }
}
