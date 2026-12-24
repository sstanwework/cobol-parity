package cobolparity.oracle.coverage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.frontend.Frontend;
import cobolparity.ir.Condition;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.Times;
import cobolparity.oracle.generator.ProgramGenerator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** What a program exercises is found by taking up its run in the middle. That must not change anything by itself. */
class WhatIfTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    /** Takes up the run at each of its events, with everything as it is, and notes where that changes the end. */
    private static final class TakenUp extends RuleFinder {
        private final List<String> changes = new ArrayList<>();
        private int events;
        private boolean isLookedAt;

        TakenUp(WhatIf whatIf) {
            super(new Findings(whatIf));
        }

        private void takeUp(String event) {
            events++;
            // The first position is none, so that the two are compared at all.
            if (isLookedAt && whatIf.matters(now(), -1, now(), whatIf.here())) {
                changes.add(event);
            }
        }

        @Override
        void next(Statement statement, boolean isLookedAt) {
            this.isLookedAt = isLookedAt;
            takeUp("line " + statement.line());
        }

        @Override
        public void beforeTest(Condition condition) {
            takeUp("a condition");
        }

        @Override
        public void beforeTest(Times loop, int counter) {
            takeUp("a pass");
        }

        @Override
        public void counted(Times loop, int counter) {
            takeUp("a count");
        }

        @Override
        public void atEnd(int position) {
            takeUp("the end of a paragraph");
        }
    }

    private static int eventsOf(String name, byte[] source) {
        WhatIf whatIf = new WhatIf(Frontend.compile(source));
        TakenUp observer = new TakenUp(whatIf);
        whatIf.watch(observer);
        assertEquals(List.of(), observer.changes, name);
        return observer.events;
    }

    @Test
    void aRunThatIsTakenUpEndsAsBefore() throws IOException {
        List<Path> programs;
        try (Stream<Path> files = Files.walk(CORPUS)) {
            programs = files.filter(file -> file.getParent().endsWith("accepted")).sorted().toList();
        }
        int events = 0;
        for (Path program : programs) {
            events += eventsOf(program.toString(), Files.readAllBytes(program));
        }
        assertTrue(events > 1000, events + " events");
        LongStream.rangeClosed(1, 60).forEach(seed ->
                eventsOf("seed " + seed, ProgramGenerator.generate(seed, 60).source()));
    }

    private static String source(String statements) {
        return """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. RULES.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 A PIC 9 VALUE 0.
                       01 B PIC 9(3) VALUE 2.
                       01 C PIC S9(3) VALUE "12A".
                       PROCEDURE DIVISION.
                """ + statements.indent(7);
    }

    private static Set<Rule> rulesIn(String statements) {
        return RuleCoverage.rulesIn(source(statements).getBytes(StandardCharsets.US_ASCII));
    }

    private static void assertFinds(Rule rule, String statements) {
        assertTrue(rulesIn(statements).contains(rule), rule + " in " + statements);
    }

    private static void assertDoesNotFind(Rule rule, String statements) {
        assertFalse(rulesIn(statements).contains(rule), rule + " in " + statements);
    }

    /** What a statement does in a loop can show in a later pass only, or in a paragraph further up. */
    @Test
    void rulesAreFoundInLoopsAndParagraphs() {
        assertFinds(Rule.RESULT_TOO_LARGE, "    PERFORM P 3 TIMES. DISPLAY A. STOP RUN.\nP.\n    ADD 4 TO A.");
        assertFinds(Rule.RESULT_TOO_LARGE, "    PERFORM 3 TIMES ADD 4 TO A END-PERFORM.");
        assertFinds(Rule.IF_ELSE, "    PERFORM 2 TIMES IF A = 0 ADD 1 TO A\n    ELSE DISPLAY A END-IF END-PERFORM.");
        assertFinds(Rule.IF_STOP_RUN, "P.\n    ADD 1 TO A. IF A = 3 STOP RUN. DISPLAY A. GO TO P.");
        assertFinds(Rule.COMPARE_BAD_SIGN, "    PERFORM UNTIL B < C ADD 1 TO A END-PERFORM.");
        assertFinds(Rule.CONDITION_ORDER, "    PERFORM UNTIL A = 0 OR A = 1 AND B = 3\n    ADD 1 TO A END-PERFORM.");
        assertFinds(Rule.MOVE_HIGH_DIGITS_LOST, "    PERFORM VARYING A FROM B BY 1 UNTIL A > 8 DISPLAY A\n"
                + "    MOVE 11 TO B END-PERFORM. MOVE B TO A.");
    }

    /** The rest of the run has to be the rest that this PERFORM goes back to. */
    @Test
    void whatAParagraphDoesHasToShowWhereItIsCalled() {
        String showsLater = "    PERFORM P. DISPLAY A. STOP RUN.\nP.\n    MOVE 12 TO A.";
        assertFinds(Rule.LITERAL_NUMBER, showsLater);
        String storesLater = "    PERFORM P. MOVE 1 TO A. STOP RUN.\nP.\n    MOVE 12 TO A.";
        assertFinds(Rule.LITERAL_NUMBER, storesLater);
        assertDoesNotFind(Rule.RESULT_TOO_LARGE, "    PERFORM P. MOVE 1 TO A. STOP RUN.\nP.\n    ADD 12 TO A.");
        assertFinds(Rule.RESULT_TOO_LARGE, "    PERFORM P. STOP RUN.\nP.\n    ADD 12 TO A.");
    }

    /** Only the first runs of a statement are looked at, because each look takes another run. */
    @Test
    void aLaterPassIsNotLookedAt() {
        assertFinds(Rule.RESULT_TOO_LARGE, "    MOVE 7 TO A. PERFORM 5 TIMES ADD 1 TO A END-PERFORM.");
        assertDoesNotFind(Rule.RESULT_TOO_LARGE, "    MOVE 6 TO A. PERFORM 5 TIMES ADD 1 TO A END-PERFORM.");
    }

    /** Without the rule, the loop would go on for ever. */
    @Test
    void aRunThatWouldNotEndIsAnotherEnd() {
        assertFinds(Rule.MOVE_SEVERAL, "    PERFORM UNTIL A = 5\n    IF B = 2 MOVE 5 TO B A END-IF END-PERFORM.");
    }

    /** Both are numbers of the same statement, and only its own phrase belongs to it. */
    @Test
    void phrasesOfTwoStatements() {
        assertFinds(Rule.SIZE_ERROR_NESTED, "    ADD 12 TO A ON SIZE ERROR ADD 1 TO A ON SIZE ERROR DISPLAY 1\n"
                + "        NOT ON SIZE ERROR DISPLAY 2.");
        assertDoesNotFind(Rule.SIZE_ERROR_NESTED,
                "    ADD 12 TO A ON SIZE ERROR ADD 1 TO A ON SIZE ERROR DISPLAY 1.");
    }

    @Test
    void theWayToGoOnDoesNotDisturbTheRun() {
        Program program = Frontend.compile(
                source("    DISPLAY A. ADD 1 TO A. DISPLAY A.").getBytes(StandardCharsets.US_ASCII));
        WhatIf whatIf = new WhatIf(program);
        List<Integer> seen = new ArrayList<>();
        whatIf.watch(new RuleFinder(new Findings(whatIf)) {
            @Override
            void next(Statement statement, boolean isLookedAt) {
                State other = now().with(new DataReference("A"), new byte[] {'7'});
                seen.add(Integer.parseInt(Bytes.ascii(now().bytes(new DataReference("A")))));
                assertTrue(whatIf.matters(now(), other));
                // Behind the last DISPLAY, the output is complete.
                boolean isLast = statement instanceof Display && seen.size() == 3;
                assertEquals(!isLast, whatIf.matters(now(), whatIf.here(), now(), whatIf.behind(statement)) && !isLast);
            }
        });
        assertEquals(List.of(0, 0, 1), seen);
        assertEquals(EnumSet.noneOf(Rule.class), new Findings(whatIf).rules());
    }
}
