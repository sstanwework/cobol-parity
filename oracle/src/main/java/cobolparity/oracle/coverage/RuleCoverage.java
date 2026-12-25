package cobolparity.oracle.coverage;

import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.ir.Program;
import cobolparity.oracle.generator.SourceProgram;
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
        WhatIf whatIf = new WhatIf(program);
        Findings findings = new Findings(whatIf);
        String code = SourceRules.find(source, program, findings);
        RunRules runRules = new RunRules(program, findings);
        whatIf.watch(runRules);
        runRules.finished();
        whatIf.watch(new MoveRules(findings));
        whatIf.watch(new TableRules(findings));
        whatIf.watch(
                new ArithmeticRules(new WrittenStatements(code, program, unfolded.orElse(program)), findings));
        DecisionRules decisions = new DecisionRules(findings);
        whatIf.watch(decisions);
        decisions.finished();
        whatIf.watch(new JumpRules(findings));
        LoopRules loops = new LoopRules(findings);
        whatIf.watch(loops);
        loops.finished();
        Repairs repairs = new Repairs(findings);
        whatIf.watch(repairs);
        repairs.finished();
        SourceProgram.read(source).ifPresent(written -> Rewriting.find(written, findings));
        findings.addIf(Rule.COMPUTE_CONSTANTS, () -> unfolded.isEmpty() || whatIf.differsFrom(unfolded.get()));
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


    public void add(Set<Rule> rulesOfOneProgram) {
        programs++;
        rulesOfOneProgram.forEach(rule -> programsPerRule.merge(rule, 1, Integer::sum));
    }

    /** The rules that no program exercised. */
    public List<Rule> missing() {
        return rarerThan(1);
    }

    /** How many of the programs exercise the rule. */
    public int programs(Rule rule) {
        return programsPerRule.getOrDefault(rule, 0);
    }

    /** The rules that fewer than {@code least} of the programs exercised, in the order of the notes. */
    public List<Rule> rarerThan(int least) {
        return List.of(Rule.values()).stream().filter(rule -> programs(rule) < least).toList();
    }

    /** One line per rule with the number of programs, then the rules without any. */
    public String report() {
        StringBuilder text = new StringBuilder("programs  rule\n");
        for (Rule rule : Rule.values()) {
            text.append(String.format(
                    Locale.ROOT, "%8d  %s\n", programs(rule), rule.id()));
        }
        List<Rule> missing = missing();
        text.append(String.format(
                Locale.ROOT, "%d programs, %d of %d rules exercised\n",
                programs, Rule.values().length - missing.size(), Rule.values().length));
        missing.forEach(rule -> text.append("not exercised: ").append(rule.id()).append('\n'));
        return text.toString();
    }
}
