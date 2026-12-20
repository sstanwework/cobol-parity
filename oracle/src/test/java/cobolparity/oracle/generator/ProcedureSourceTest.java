package cobolparity.oracle.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Paragraphs, sections, PERFORM, GO TO and EXIT, read from text and written again. */
class ProcedureSourceTest {
    private static final String START = """
                   IDENTIFICATION DIVISION.
                   PROGRAM-ID. TEST.
                   DATA DIVISION.
                   WORKING-STORAGE SECTION.
                   01 A PIC 9.
                   01 B PIC 9.
                   PROCEDURE DIVISION.
            """;

    private static SourceProgram read(String procedures) {
        return SourceProgram.read((START + procedures).getBytes(StandardCharsets.US_ASCII)).orElseThrow();
    }

    private static String written(byte[] source) {
        String text = new String(source, StandardCharsets.US_ASCII);
        return text.substring(text.indexOf("DIVISION.\n", text.indexOf("PROCEDURE")) + 10);
    }

    private static void staysAsItIs(String procedures) {
        assertEquals(procedures, written(read(procedures).source()));
    }

    @Test
    void headers() {
        staysAsItIs("""
                           DISPLAY "FIRST".
                       P-1.
                       P-2.
                           DISPLAY "SECOND"
                           MOVE 1 TO A.
                       S-1 SECTION.
                       S-2 SECTION.
                           CONTINUE.
                           EXIT.
                       100.
                           STOP RUN.
                       0100-READ.
                """);
    }

    @Test
    void aProgramCanStartWithAHeader() {
        staysAsItIs("""
                       MAIN SECTION.
                       MAIN-1.
                           STOP RUN.
                """);
    }

    @Test
    void performOfAParagraph() {
        staysAsItIs("""
                           PERFORM P-1.
                           PERFORM P-1 OF S-1
                           PERFORM 100 THRU 200
                           PERFORM P-1 OF S-1 THRU P-2 IN S-1.
                           PERFORM P-1 3 TIMES
                           PERFORM 100 3 TIMES
                           PERFORM P-1 THRU P-2 A TIMES.
                           PERFORM P-1 UNTIL A = 1 OR 2
                           PERFORM P-1 TEST AFTER UNTIL A > B.
                           PERFORM P-1 VARYING A FROM 1 BY 2 UNTIL A > 5 AFTER B FROM A
                           BY -1 UNTIL B < A.
                           PERFORM P-1 THRU P-2 TEST AFTER VARYING A FROM B BY B UNTIL A
                           > 5.
                """);
    }

    @Test
    void inlinePerform() {
        staysAsItIs("""
                           PERFORM
                               DISPLAY A
                               PERFORM 3 TIMES
                                   EXIT PERFORM CYCLE
                               END-PERFORM
                               PERFORM A TIMES
                                   PERFORM P-1
                                   EXIT PERFORM
                               END-PERFORM
                           END-PERFORM
                           PERFORM TEST BEFORE UNTIL A = B
                               ADD 1 TO A
                           END-PERFORM.
                           PERFORM VARYING A FROM 1 BY 1 UNTIL A > 3
                               IF A = 2
                                   GO TO P-1
                               END-IF
                           END-PERFORM.
                """);
    }

    @Test
    void goToAndExit() {
        staysAsItIs("""
                           GO TO P-1.
                           GO TO P-1 OF S-1.
                           GO TO P-1 100 P-2 OF S-1 DEPENDING ON A
                           IF A = 1
                               EXIT PARAGRAPH
                           ELSE
                               EXIT SECTION.
                           EXIT.
                """);
    }

    @Test
    void optionalWordsAreReadInAnyForm() {
        assertEquals(
                """
                           PERFORM P-1 THRU P-2 TEST AFTER UNTIL A = 1
                           PERFORM TEST BEFORE VARYING A FROM 1 BY 1 UNTIL A = 1
                               EXIT PERFORM CYCLE
                           END-PERFORM
                           GO TO P-1
                           GO TO P-1 P-2 DEPENDING ON A.
                """,
                written(read("""
                           perform P-1 through P-2 with test after until A = 1
                           PERFORM WITH TEST BEFORE VARYING A FROM 1 BY 1 UNTIL A = 1
                           EXIT PERFORM CYCLE END-PERFORM
                           GO P-1
                           GO P-1 P-2 DEPENDING A.
                """).source()));
    }

    /** The END- words are there only because the statement behind would belong to the IF or ADD otherwise. */
    @Test
    void anInlinePerformEndsWhatStandsInIt() {
        assertEquals(
                """
                           PERFORM 2 TIMES
                               IF A = 1
                                   ADD 1 TO A
                                       ON SIZE ERROR
                                           EXIT PERFORM
                           END-PERFORM
                           PERFORM P-1.
                """,
                written(read("""
                           PERFORM 2 TIMES
                               IF A = 1
                                   ADD 1 TO A ON SIZE ERROR EXIT PERFORM
                           END-PERFORM
                           PERFORM P-1.
                """).source()));
    }

    private static SourceStatement exit(boolean period) {
        return new SourceStatement.Exit("", period, List.of());
    }

    @Test
    void exitDoesNotTakeThePerformBehindIt() {
        SourceStatement perform = new SourceStatement.Perform(
                new SourceProcedure.Name("P-1", ""), Optional.empty(), "THRU", new SourceLoop.Once(), true, List.of());
        SourceProgram program = read("       P-1.\n")
                .withStatements(List.of(exit(false), exit(false), perform, exit(true), perform));
        assertEquals(
                """
                           EXIT
                           EXIT CONTINUE
                           PERFORM P-1.
                           EXIT.
                           PERFORM P-1.
                       P-1.
                """,
                written(program.source()));
    }

    @Test
    void aProgramWithParagraphsShowsItsStorageInASectionOfItsOwn() {
        assertEquals(
                """
                           PERFORM P-1.
                           DISPLAY STORED-BYTES-1 NO ADVANCING
                           DISPLAY STORED-BYTES-2 NO ADVANCING
                           STOP RUN.
                       P-1.
                           EXIT SECTION.
                       SHOW-STORAGE SECTION.
                           DISPLAY STORED-BYTES-1 NO ADVANCING.
                           DISPLAY STORED-BYTES-2 NO ADVANCING.
                """,
                written(read("""
                           PERFORM P-1.
                           STOP RUN.
                       P-1.
                           EXIT SECTION.
                """).sourceWithStorageShown()));
    }

    /** EXIT PARAGRAPH jumps past the last statement, STOP RUN or not. */
    @Test
    void soDoesAProgramThatCanJumpToItsEnd() {
        assertEquals(
                """
                           IF A = 1
                               EXIT PARAGRAPH
                           END-IF
                           DISPLAY STORED-BYTES-1 NO ADVANCING
                           DISPLAY STORED-BYTES-2 NO ADVANCING
                           STOP RUN.
                       SHOW-STORAGE SECTION.
                           DISPLAY STORED-BYTES-1 NO ADVANCING.
                           DISPLAY STORED-BYTES-2 NO ADVANCING.
                """,
                written(read("""
                           IF A = 1
                               EXIT PARAGRAPH
                           END-IF
                           STOP RUN.
                """).sourceWithStorageShown()));
    }
}
