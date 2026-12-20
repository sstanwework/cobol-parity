package cobolparity.oracle.coverage;

import cobolparity.engine.Detour;
import cobolparity.engine.OpenPerform;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.Exit;
import cobolparity.ir.GoTo;
import cobolparity.ir.GoToDepending;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Perform;
import cobolparity.ir.ProcedureReference;
import cobolparity.ir.Statement;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Finds the rules about paragraphs, about the way back from a PERFORM, and about GO TO and EXIT. */
final class JumpRules extends RuleFinder {
    private final Surroundings surroundings;
    /** For each open PERFORM the counters of all loops when it was opened, the newest last. */
    private final Deque<List<Long>> countersBefore = new ArrayDeque<>();
    /** How often the run has come to each end, by what it did there and by its position. */
    private final Map<String, Integer> timesAtEnd = new HashMap<>();

    JumpRules(Findings findings) {
        super(findings);
        this.surroundings = whatIf.surroundings();
    }

    @Override
    void next(Statement statement, boolean isLookedAt) {
        if (isLookedAt && statement instanceof Continue) {
            staysInside(Rule.EVALUATE_EXIT, statement);
        }
        if (isLookedAt && statement instanceof ControlStatement control) {
            switch (control) {
                case GoTo goTo -> {
                    findings.addIf(
                            Rule.GO_TO, () -> whatIf.matters(whatIf.now().at(whatIf.behind(goTo))));
                    jump(whatIf.startOf(goTo.target()));
                }
                case GoToDepending goTo -> depending(goTo);
                case Exit exit -> exit(exit);
                case Perform perform -> {}
                case InlinePerform perform -> {}
            }
        }
    }

    /** The run goes on with the next WHEN. Without the rule it would leave the EVALUATE. */
    private void staysInside(Rule rule, Statement last) {
        surroundings.staysIn(last).ifPresent(evaluate -> findings.addIf(
                rule, () -> whatIf.matters(whatIf.now().at(whatIf.behind(evaluate)))));
    }

    // GO TO

    /** The run goes to another paragraph. Without the rule, this would end each PERFORM whose range it leaves. */
    private void jump(int target) {
        Detour now = whatIf.now();
        List<OpenPerform> left = new ArrayList<>(now.performs());
        while (!left.isEmpty() && !isInside(target, left.getLast())) {
            left.removeLast();
        }
        findings.addIf(Rule.PERFORM_LEFT_OPEN, () -> whatIf.matters(now.at(target).withPerforms(left), now.at(target)));
    }

    private static boolean isInside(int position, OpenPerform range) {
        // A range whose end stands in front has everything in it but what is between the two.
        return range.start() <= range.end()
                ? range.start() <= position && position <= range.end()
                : range.start() <= position || position <= range.end();
    }

    private void depending(GoToDepending goTo) {
        Field field = State.copy(items.get(goTo.number().name()));
        int number = Numbers.readChoice(State.copy(field));
        if (number >= 1 && number <= goTo.targets().size()) {
            isChosen(Rule.GO_TO_DEPENDING, goTo, number + 1);
            jump(whatIf.startOf(goTo.targets().get(number - 1)));
        } else {
            isChosen(Rule.GO_TO_DEPENDING_NONE, goTo, goTo.targets().size());
            staysInside(Rule.EVALUATE_GO_TO_DEPENDING, goTo);
        }
        if (Bytes.hasBadByte(field)) {
            for (boolean byDistance : new boolean[] {false, true}) {
                isChosen(Rule.GO_TO_DEPENDING_BAD_BYTES, goTo, (int) Bytes.whole(field, byDistance));
            }
            return;
        }
        BigDecimal exact = Numbers.read(field);
        isChosen(Rule.GO_TO_DEPENDING_DECIMALS, goTo, inRange(exact.setScale(0, RoundingMode.HALF_UP), number));
        isChosen(Rule.GO_TO_DEPENDING_32_BITS, goTo, inRange(exact.setScale(0, RoundingMode.DOWN), 0));
    }

    /** A number of 32 bits, or another one if it does not fit. */
    private static int inRange(BigDecimal number, int otherwise) {
        return number.compareTo(BigDecimal.valueOf(number.intValue())) == 0 ? number.intValue() : otherwise;
    }

    /** Adds the rule if the run would end in another way with this number. */
    private void isChosen(Rule rule, GoToDepending goTo, int number) {
        int actual = target(goTo, Numbers.readChoice(State.copy(items.get(goTo.number().name()))));
        Detour now = whatIf.now();
        findings.addIf(rule, () -> whatIf.matters(now.at(target(goTo, number)), now.at(actual)));
    }

    private int target(GoToDepending goTo, int number) {
        return number >= 1 && number <= goTo.targets().size()
                ? whatIf.startOf(goTo.targets().get(number - 1))
                : whatIf.behind(goTo);
    }

    // EXIT

    private void exit(Exit exit) {
        int procedure = surroundings.procedureOf(exit);
        Detour now = whatIf.now();
        switch (exit.part()) {
            case PARAGRAPH -> {
                findings.addIf(Rule.EXIT_PARAGRAPH, () -> whatIf.matters(now.at(whatIf.behind(exit))));
                boolean isInFront = surroundings.isBeforeParagraph(procedure)
                        && (procedure == Surroundings.IN_FRONT || surroundings.isSection(procedure));
                if (isInFront) {
                    findings.addIf(
                            Rule.EXIT_PARAGRAPH_IN_FRONT, () -> whatIf.matters(now.at(endOfSection(procedure))));
                }
            }
            case SECTION -> {
                int end = endOfSection(procedure);
                findings.addIf(Rule.EXIT_SECTION, () -> whatIf.matters(now.at(endOfParagraph(procedure))));
                if (surroundings.sectionOf(procedure) == Surroundings.IN_FRONT) {
                    findings.addIf(Rule.EXIT_SECTION_IN_FRONT, () -> whatIf.matters(now.at(whatIf.atTheEnd())));
                }
                if (!now.performs().isEmpty()) {
                    OpenPerform newest = now.performs().getLast();
                    if (now.position() < newest.end() && newest.end() < end) {
                        findings.addIf(Rule.PERFORM_EXIT_SECTION, () -> whatIf.matters(back(now, newest)));
                    }
                }
            }
            case PERFORM, PERFORM_CYCLE -> {}
        }
    }

    /** The position to which EXIT PARAGRAPH goes. */
    private int endOfParagraph(int procedure) {
        if (procedure != Surroundings.IN_FRONT && !surroundings.isSection(procedure)) {
            return whatIf.endOf(new ProcedureReference(procedure));
        }
        return surroundings.isBeforeParagraph(procedure)
                ? whatIf.startOf(new ProcedureReference(procedure + 1))
                : endOfSection(procedure);
    }

    /** The position to which EXIT SECTION goes. */
    private int endOfSection(int procedure) {
        int section = surroundings.sectionOf(procedure);
        if (section != Surroundings.IN_FRONT) {
            return whatIf.endOf(new ProcedureReference(section));
        }
        int next = surroundings.nextSection(procedure);
        return next < surroundings.procedures() ? whatIf.startOf(new ProcedureReference(next)) : whatIf.atTheEnd();
    }

    // The way back

    @Override
    public void opened(OpenPerform perform) {
        countersBefore.addLast(whatIf.now().counters());
    }

    @Override
    public void atEnd(int position) {
        Detour now = whatIf.now();
        if (now.performs().isEmpty() || now.performs().getLast().end() != position) {
            if (isLookedAt("past", position)) {
                goesPast(now);
            }
        } else {
            List<Long> before = countersBefore.removeLast();
            if (isLookedAt("back", position)) {
                goesBack(now, before);
            }
        }
    }

    private boolean isLookedAt(String what, int position) {
        return timesAtEnd.merge(what + position, 1, Integer::sum) <= TIMES_LOOKED_AT;
    }

    /** The newest PERFORM ends here. */
    private void goesBack(Detour now, List<Long> countersBefore) {
        OpenPerform newest = now.performs().getLast();
        Detour back = back(now, newest);
        findings.addIf(Rule.PERFORM, () -> whatIf.matters(back.at(now.position() + 1), back));
        // With one way back for each paragraph, there would be none for those who started it before.
        List<OpenPerform> others = back.performs().stream().filter(open -> open.end() != newest.end()).toList();
        findings.addIf(Rule.PERFORM_RECURSIVE, () -> whatIf.matters(back.withPerforms(others), back));
        findings.addIf(Rule.TIMES_SHARED, () -> whatIf.matters(back.withCounters(countersBefore), back));
    }

    /** No PERFORM ends here, and the next paragraph follows. */
    private void goesPast(Detour now) {
        int next = now.position() + 1;
        findings.addIf(Rule.PROCEDURE_FALL_THROUGH, () -> whatIf.matters(now.at(whatIf.atTheEnd()), now.at(next)));
        List<OpenPerform> performs = now.performs();
        if (performs.isEmpty()) {
            return;
        }
        OpenPerform newest = performs.getLast();
        Perform perform = newest.statement();
        if (!perform.first().equals(perform.last()) && now.position() == whatIf.endOf(perform.first())) {
            boolean isBackwards = newest.end() < newest.start();
            findings.addIf(
                    isBackwards ? Rule.PERFORM_THRU_BACKWARDS : Rule.PERFORM_THRU,
                    () -> whatIf.matters(back(now, newest), now.at(next)));
        }
        if (perform.first().equals(perform.last()) && now.position() < newest.end()
                && now.position() >= newest.start()) {
            findings.addIf(Rule.PERFORM_SECTION, () -> whatIf.matters(back(now, newest), now.at(next)));
        }
        performs.stream()
                .filter(open -> open.end() == now.position())
                .reduce((earlier, later) -> later)
                .ifPresent(older -> findings.addIf(
                        Rule.PERFORM_NEWEST_ONLY, () -> whatIf.matters(back(now, older), now.at(next))));
        if (next == whatIf.atTheEnd()) {
            findings.addIf(Rule.PERFORM_OPEN_AT_END, () -> whatIf.matters(back(now, newest), now.at(next)));
        }
    }

    /** Goes back to where an open PERFORM came from. This closes the ones that are newer. */
    private static Detour back(Detour now, OpenPerform perform) {
        return now.at(perform.back()).withPerforms(now.performs().subList(0, now.performs().lastIndexOf(perform)));
    }
}
