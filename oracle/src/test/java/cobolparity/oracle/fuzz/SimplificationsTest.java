package cobolparity.oracle.fuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.oracle.generator.Look;
import cobolparity.oracle.generator.SourceProcedure;
import cobolparity.oracle.generator.SourceProgram;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** What the shrinker tries for PERFORM, GO TO and EXIT, for what stands in paragraphs, and for some conditions. */
class SimplificationsTest {

    private static SourceProgram program(String statements) {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 II PIC 99.
                       01 JJ PIC 99.
                       01 KK PIC 99.
                           88 IS-LAST VALUE 7.
                       PROCEDURE DIVISION.
                       P-1.
                           %s.
                       P-2.
                           STOP RUN.
                """.formatted(statements.replaceAll("(.{50}\\S*) ", "$1\n           "));
        return SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
    }

    /** What stands in the first paragraph, in one line. */
    private static String firstParagraph(SourceProgram program) {
        String source = new String(program.source(), StandardCharsets.US_ASCII);
        String paragraph = source.substring(source.indexOf("P-1.\n") + 5, source.indexOf("       P-2."));
        return paragraph.strip().replaceAll("\\s+", " ").replaceFirst("\\.$", "");
    }

    /** The first paragraph of every program that is tried, is smaller, and still has both of its paragraphs. */
    private static List<String> tried(String statements) {
        SourceProgram program = program(statements);
        assertEquals(statements, firstParagraph(program));
        List<String> tried = new ArrayList<>();
        Simplifications.ALL.forEach(simplification -> simplification.apply(program).stream()
                .filter(candidate -> ProgramSize.of(candidate).compareTo(ProgramSize.of(program)) < 0)
                .filter(candidate -> candidate.procedures().stream()
                        .map(SourceProcedure::name)
                        .toList()
                        .equals(List.of("P-1", "P-2")))
                .forEach(candidate -> tried.add(firstParagraph(candidate))));
        return tried;
    }

    private static void triesAll(String statements, String... expected) {
        List<String> tried = tried(statements);
        for (String one : expected) {
            assertTrue(tried.contains(one), one + " is not among\n" + String.join("\n", tried));
        }
    }

    @Test
    void statementsInAParagraph() {
        triesAll("DISPLAY II MOVE JJ TO KK", "", "DISPLAY II", "MOVE JJ TO KK");
    }

    @Test
    void initialize() {
        triesAll("INITIALIZE II JJ KK", "", "INITIALIZE JJ KK", "INITIALIZE II KK", "INITIALIZE II JJ");
    }

    @Test
    void ranges() {
        triesAll(
                "PERFORM P-2 OF S-1 THRU P-3 IN S-1",
                "",
                "PERFORM P-2 OF S-1",
                "PERFORM P-3 IN S-1",
                "PERFORM P-2 THRU P-3 IN S-1",
                "PERFORM P-2 OF S-1 THRU P-3",
                "PERFORM P-2 OF S-1 THRU P-3 OF S-1");
    }

    @Test
    void loops() {
        triesAll("PERFORM P-2 12 TIMES", "PERFORM P-2", "PERFORM P-2 1 TIMES", "PERFORM P-2 2 TIMES");
        triesAll("PERFORM P-2 II TIMES", "PERFORM P-2", "PERFORM P-2 1 TIMES");
        triesAll(
                "PERFORM P-2 TEST AFTER UNTIL II = 1 OR JJ = 25",
                "PERFORM P-2",
                "PERFORM P-2 UNTIL II = 1 OR JJ = 25",
                "PERFORM P-2 TEST AFTER UNTIL II = 1",
                "PERFORM P-2 TEST AFTER UNTIL JJ = 25",
                "PERFORM P-2 TEST AFTER UNTIL II = 1 OR JJ = 5",
                "PERFORM P-2 TEST AFTER UNTIL A = 1 OR JJ = 25");
    }

    @Test
    void operatorsAndWhatTheyCompareWith() {
        triesAll(
                "IF II <= 1 OR >= 2 CONTINUE",
                "IF II < 1 OR >= 2 CONTINUE",
                "IF II <= 1 OR > 2 CONTINUE",
                "IF II <= 1 OR 2 CONTINUE");
        triesAll(
                "IF II <> SPACE OR NOT = \"X\" CONTINUE",
                "IF II = SPACE OR NOT = \"X\" CONTINUE",
                "IF II <> SPACE OR = \"X\" CONTINUE",
                "IF II <> SPACE OR \"X\" CONTINUE",
                "IF II <> 0 OR NOT = \"X\" CONTINUE",
                "IF II <> SPACE OR NOT = 0 CONTINUE");
    }

    @Test
    void whenOther() {
        triesAll(
                "EVALUATE II WHEN 1 CONTINUE WHEN 2 DISPLAY 1 WHEN OTHER DISPLAY 2",
                "EVALUATE II WHEN 1 CONTINUE WHEN 2 DISPLAY 2",
                "EVALUATE II WHEN 1 CONTINUE WHEN 2 DISPLAY 1",
                "EVALUATE II WHEN 2 DISPLAY 1 WHEN OTHER DISPLAY 2");
    }

    @Test
    void levelsOfVarying() {
        triesAll(
                "PERFORM P-2 VARYING II FROM 11 BY KK UNTIL II > 5 AFTER JJ FROM 1 BY 1 UNTIL IS-LAST",
                "PERFORM P-2",
                "PERFORM P-2 VARYING II FROM 11 BY KK UNTIL II > 5",
                "PERFORM P-2 VARYING JJ FROM 1 BY 1 UNTIL IS-LAST",
                "PERFORM P-2 VARYING II FROM 1 BY KK UNTIL II > 5 AFTER JJ FROM 1 BY 1 UNTIL IS-LAST",
                "PERFORM P-2 VARYING II FROM 11 BY 1 UNTIL II > 5",
                "PERFORM P-2 VARYING II FROM 11 BY KK UNTIL II > 5 AFTER JJ FROM 1 BY 1 UNTIL KK = 7",
                "PERFORM P-2 VARYING A FROM 11 BY KK UNTIL A > 5 AFTER JJ FROM 1 BY 1 UNTIL IS-LAST");
    }

    @Test
    void inlineLoops() {
        triesAll(
                "PERFORM 3 TIMES DISPLAY II EXIT PERFORM END-PERFORM",
                "DISPLAY II EXIT PERFORM",
                "PERFORM 3 TIMES DISPLAY II END-PERFORM",
                "PERFORM 3 TIMES EXIT PERFORM END-PERFORM",
                "PERFORM 3 TIMES CONTINUE END-PERFORM",
                "PERFORM DISPLAY II EXIT PERFORM END-PERFORM");
    }

    @Test
    void targets() {
        triesAll(
                "GO TO P-1 P-2 OF S-1 P-3 DEPENDING ON II",
                "",
                "GO TO P-1",
                "GO TO P-2 OF S-1",
                "GO TO P-1 P-2 OF S-1 DEPENDING ON II",
                "GO TO P-1 P-2 P-3 DEPENDING ON II",
                "GO TO P-1 P-2 OF S-1 P-3 DEPENDING ON A");
    }

    /** What stands behind the header of the PROCEDURE DIVISION, in one line, of every program that is tried. */
    private static void triesAllPrograms(String procedures, String... expected) {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       PROCEDURE DIVISION.
                %s""".formatted(procedures);
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        List<String> tried = new ArrayList<>();
        Simplifications.ALL.forEach(simplification -> simplification.apply(program).stream()
                .filter(candidate -> ProgramSize.of(candidate).compareTo(ProgramSize.of(program)) < 0)
                .forEach(candidate -> tried.add(procedures(candidate).strip().replaceAll("\\s+", " "))));
        for (String one : expected) {
            assertTrue(tried.contains(one), one + " is not among\n" + String.join("\n", tried));
        }
    }

    @Test
    void fewerParagraphs() {
        triesAllPrograms(
                """
                           PERFORM MAIN-PART THRU LAST-PART.
                           GO TO LAST-PART.
                       MAIN-PART.
                           DISPLAY 1.
                       LAST-PART.
                           DISPLAY 2.
                """,
                "STOP RUN.",
                // Without a paragraph, and what is left of the statements that name it
                "PERFORM LAST-PART. GO TO LAST-PART. LAST-PART. DISPLAY 2.",
                "PERFORM MAIN-PART. MAIN-PART. DISPLAY 1.",
                // Without a header
                "DISPLAY 1. DISPLAY 2.",
                "PERFORM LAST-PART. GO TO LAST-PART. DISPLAY 1. LAST-PART. DISPLAY 2.",
                "PERFORM MAIN-PART. MAIN-PART. DISPLAY 1. DISPLAY 2.",
                // With the statements in the place of the PERFORM
                "DISPLAY 1. DISPLAY 2.",
                // With shorter names
                "PERFORM P1 THRU P2. GO TO P2. P1. DISPLAY 1. P2. DISPLAY 2.",
                "PERFORM MAIN-PART THRU P2. GO TO P2. MAIN-PART. DISPLAY 1. P2. DISPLAY 2.");
    }

    @Test
    void statementsInThePlaceOfAPerform() {
        triesAllPrograms(
                """
                       FIRST-PART.
                           IF 1 = 1 PERFORM SOME-PART 3 TIMES ELSE PERFORM OTHERS.
                       SOME-PART.
                           DISPLAY 1. DISPLAY 2.
                       OTHERS SECTION.
                           DISPLAY 3.
                       LAST-PART.
                           GO TO SOME-PART LAST-PART DEPENDING ON X.
                """,
                "FIRST-PART. IF 1 = 1 PERFORM 3 TIMES DISPLAY 1 DISPLAY 2 END-PERFORM ELSE PERFORM OTHERS. "
                        + "OTHERS SECTION. DISPLAY 3. LAST-PART. GO TO LAST-PART DEPENDING ON X.",
                "FIRST-PART. IF 1 = 1 PERFORM SOME-PART 3 TIMES ELSE DISPLAY 3 GO TO SOME-PART DEPENDING ON X. "
                        + "SOME-PART. DISPLAY 1. DISPLAY 2.");
    }

    @Test
    void fewerSections() {
        triesAllPrograms(
                """
                       OLD SECTION.
                       HERE. PERFORM HERE IN NEW.
                       NEW SECTION.
                       HERE. DISPLAY 2. STOP RUN.
                """,
                "OLD. HERE. PERFORM HERE IN NEW. NEW SECTION. HERE. DISPLAY 2. STOP RUN.",
                "OLD SECTION. HERE. PERFORM HERE. NEW. HERE. DISPLAY 2. STOP RUN.",
                "P1 SECTION. P2. PERFORM P2 OF P3. P3 SECTION. P2. DISPLAY 2. STOP RUN.",
                "OLD SECTION. HERE. PERFORM HERE OF P3. P3 SECTION. HERE. DISPLAY 2. STOP RUN.");
    }

    /** A paragraph that performs itself and nothing else has nothing to put in the place of the PERFORM. */
    @Test
    void aParagraphThatPerformsItself() {
        triesAllPrograms("       AGAIN. PERFORM AGAIN.\n", "STOP RUN.", "P1. PERFORM P1.");
    }

    private static String procedures(SourceProgram program) {
        String source = new String(program.source(), StandardCharsets.US_ASCII);
        return source.substring(source.indexOf("DIVISION.\n", source.indexOf("PROCEDURE")) + 10);
    }

    /** Each token of a header and of a statement can get the plain layout without the others. */
    @Test
    void theLayoutInParagraphs() {
        Look lower = new Look(0, 0, false, Look.Letters.LOWER, false, 12, false, List.of(), "", "");
        SourceProgram plain = program("DISPLAY II");
        SourceProgram program = plain.withProcedures(plain.procedures().stream()
                        .map(procedure -> procedure.withLooks(List.of(lower)))
                        .toList())
                .withChangedStatements(
                        statement -> Optional.of(statement.with(statement.period(), List.of(lower, lower))));
        List<String> tried = Simplifications.ALL.getLast().apply(program).stream()
                .map(SimplificationsTest::procedures)
                .toList();
        for (String one : List.of(
                "P-1. display ii. p-2. stop run.",
                "p-1. DISPLAY ii. p-2. stop run.",
                "p-1. display II. p-2. stop run.",
                "p-1. display ii. P-2. stop run.",
                "p-1. display ii. p-2. stop RUN.",
                "P-1. DISPLAY II. P-2. STOP RUN.")) {
            assertTrue(
                    tried.stream().anyMatch(text -> text.strip().replaceAll("\\s+", " ").equals(one)),
                    one + " is not among\n" + String.join("\n", tried));
        }
    }
}
