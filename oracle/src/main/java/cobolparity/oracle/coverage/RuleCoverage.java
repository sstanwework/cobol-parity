package cobolparity.oracle.coverage;

import cobolparity.engine.Interpreter;
import cobolparity.frontend.Frontend;
import cobolparity.ir.Compute;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Update;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** How many programs exercise each rule. Programs are added one by one. */
public final class RuleCoverage {
    private final Map<Rule, Integer> programsPerRule = new EnumMap<>(Rule.class);
    private int programs;

    /** The rules that one program exercises, found by running it. */
    public static Set<Rule> rulesIn(byte[] source) {
        Program program = Frontend.compile(source);
        Set<Rule> rules = EnumSet.noneOf(Rule.class);
        SourceRules.find(source, program, rules);
        controlFlow(program.statements(), rules);
        try {
            Interpreter.observe(program, OutputStream.nullOutputStream(), new RunRules(rules));
        } catch (IOException e) {
            throw new UncheckedIOException("writing to nowhere failed", e);
        }
        return rules;
    }

    /** The rules about statements as a whole. Statements run from top to bottom, up to the first STOP RUN. */
    private static void controlFlow(List<Statement> statements, Set<Rule> rules) {
        boolean lineOpen = false;
        for (int i = 0; i < statements.size(); i++) {
            switch (statements.get(i)) {
                case Display display -> {
                    lineOpen = !display.advancing();
                    rules.add(lineOpen ? Rule.OUTPUT_NO_ADVANCING : Rule.OUTPUT_LINE);
                }
                case Move move -> {
                    if (move.receivers().size() > 1) {
                        rules.add(Rule.MOVE_SEVERAL);
                    }
                }
                case Compute compute -> {}
                case Update update -> {}
                case StopRun stop -> {
                    rules.add(Rule.END_STOP_RUN);
                    if (i < statements.size() - 1) {
                        rules.add(Rule.END_AFTER_STOP_RUN);
                    }
                    if (lineOpen) {
                        rules.add(Rule.OUTPUT_OPEN_LINE);
                    }
                    return;
                }
            }
        }
        rules.add(Rule.END_NO_STOP_RUN);
        if (lineOpen) {
            rules.add(Rule.OUTPUT_OPEN_LINE);
        }
    }

    public void add(Set<Rule> rulesOfOneProgram) {
        programs++;
        rulesOfOneProgram.forEach(rule -> programsPerRule.merge(rule, 1, Integer::sum));
    }

    /** The rules that no program exercised. */
    public List<Rule> missing() {
        return List.of(Rule.values()).stream().filter(rule -> !programsPerRule.containsKey(rule)).toList();
    }

    /** One line per rule with the number of programs, then the rules without any. */
    public String report() {
        StringBuilder text = new StringBuilder("programs  rule\n");
        for (Rule rule : Rule.values()) {
            text.append(String.format(
                    Locale.ROOT, "%8d  %s\n", programsPerRule.getOrDefault(rule, 0), rule.id()));
        }
        List<Rule> missing = missing();
        text.append(String.format(
                Locale.ROOT, "%d programs, %d of %d rules exercised\n",
                programs, Rule.values().length - missing.size(), Rule.values().length));
        missing.forEach(rule -> text.append("not exercised: ").append(rule.id()).append('\n'));
        return text.toString();
    }
}
