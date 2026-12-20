package cobolparity.oracle.coverage;

import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.ir.Program;
import cobolparity.oracle.generator.ProgramGenerator;
import cobolparity.oracle.generator.SourceProgram;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** How many programs exercise each rule. Programs are added one by one. */
public final class RuleCoverage {
    private final Map<Rule, Integer> programsPerRule = new EnumMap<>(Rule.class);
    private int programs;

    /** The rules that one program exercises, found by running it. */
    public static Set<Rule> rulesIn(byte[] source) {
        Program program = Frontend.compile(source);
        Optional<Program> unfolded = unfolded(source);
        Findings findings = new Findings(new WhatIf(program));
        String code = SourceRules.find(source, program, findings);
        RunRules runRules = new RunRules(program, findings);
        run(program, runRules);
        runRules.finished();
        run(program, new MoveRules(findings));
        run(program, new ArithmeticRules(new WrittenStatements(code, program, unfolded.orElse(program)), findings));
        DecisionRules decisions = new DecisionRules(findings);
        run(program, decisions);
        decisions.finished();
        Repairs repairs = new Repairs(findings);
        run(program, repairs);
        repairs.finished();
        SourceProgram.read(source).ifPresent(written -> Rewriting.find(program, written, findings));
        findings.addIf(Rule.COMPUTE_CONSTANTS, () -> unfolded.isEmpty() || WhatIf.differ(program, unfolded.get()));
        return findings.rules();
    }

    /** The program with the operations on two literals left in it. Empty if it needs too many registers then. */
    private static Optional<Program> unfolded(byte[] source) {
        try {
            return Optional.of(Frontend.compileWithoutFolding(source));
        } catch (UnsupportedFeatureException e) {
            return Optional.empty();
        }
    }

    private static void run(Program program, RunObserver observer) {
        try {
            Interpreter.observe(program, OutputStream.nullOutputStream(), observer, ProgramGenerator.MOST_STEPS);
        } catch (IOException e) {
            throw new UncheckedIOException("writing to nowhere failed", e);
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
