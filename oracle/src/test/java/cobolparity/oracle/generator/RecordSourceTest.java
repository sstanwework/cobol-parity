package cobolparity.oracle.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Records, tables and references to their items, read from text and written again. */
class RecordSourceTest {
    private static final String START = """
                   IDENTIFICATION DIVISION.
                   PROGRAM-ID. TEST.
                   DATA DIVISION.
                   WORKING-STORAGE SECTION.
            """;

    private static final String ITEMS = """
                   01 G.
                       05 A PIC X(2) VALUE "AB".
                       05 FILLER PIC X.
                       05 PIC 9 VALUE 7.
                       05 H REDEFINES A.
                           10 H1 PIC X.
                           10 H2 PIC X.
                       05 T OCCURS 3 TIMES.
                           10 N PIC 9 VALUE 1.
                               88 ONE VALUE 1.
                           10 FILLER.
                               15 C OCCURS 2 PIC X.
                       05 K PIC S9(3)V9.
                   01 R REDEFINES G PIC X(20).
                   77 I PIC 9 VALUE 2.
                   01 V VALUE SPACE.
                       05 A PIC X(2).
                       05 B PIC 9.
            """;

    private static String written(byte[] source) {
        String text = new String(source, StandardCharsets.US_ASCII);
        return text.substring(text.indexOf("SECTION.\n") + 9);
    }

    private static void staysAsItIs(String statements) {
        String procedure = "       PROCEDURE DIVISION.\n" + statements;
        byte[] source = (START + ITEMS + procedure).getBytes(StandardCharsets.US_ASCII);
        assertEquals(ITEMS + procedure, written(SourceProgram.read(source).orElseThrow().source()));
    }

    @Test
    void itemsBelowGroups() {
        staysAsItIs("""
                           DISPLAY G.
                """);
    }

    @Test
    void qualifiedNames() {
        staysAsItIs("""
                           MOVE A OF G TO A IN V
                           IF ONE OF N OF T OF G(1)
                               DISPLAY H1.
                           SET ONE IN T(I) TO TRUE.
                """);
    }

    @Test
    void subscriptsOfEveryForm() {
        staysAsItIs("""
                           DISPLAY N(1) N(I) N(I + 1) N(I - 2) N(N(1)) C(I 2) C OF T(I
                           +1).
                           ADD N(I) TO K
                           COMPUTE K = N(I) * 2 + C(I 1)
                           PERFORM 2 TIMES
                               MOVE 1 TO N(I)
                           END-PERFORM
                           PERFORM VARYING N(1) FROM 1 BY 1 UNTIL N(1) > 2
                               DISPLAY C(N(1) I)
                           END-PERFORM.
                """);
    }

    /** TIMES stands behind the whole name of the count, so the name is no paragraph. */
    @Test
    void aCountWithQualifiersAndSubscripts() {
        String statements = """
                           PERFORM N OF T(I) TIMES
                               DISPLAY G
                           END-PERFORM.
                """;
        staysAsItIs(statements);
        byte[] source = (START + ITEMS + "       PROCEDURE DIVISION.\n" + statements).getBytes(StandardCharsets.US_ASCII);
        SourceStatement perform = SourceProgram.read(source).orElseThrow().statements().getFirst();
        assertTrue(perform instanceof SourceStatement.InlinePerform, perform.toString());
    }

    @Test
    void referenceModification() {
        staysAsItIs("""
                           DISPLAY A(1:1) A OF V(I:) G(I + 1:I - 1) N(I)(1:1).
                           IF A(1:I) = "A" OR R(2:N(I)) NUMERIC
                               MOVE G(1:2) TO R(I:1)
                           END-IF.
                """);
    }

    @Test
    void initialize() {
        staysAsItIs("""
                           INITIALIZE G N(I) A OF V(1:1)
                           IF ONE(1)
                               INITIALIZE R
                           END-IF
                           INITIALIZE I.
                """);
    }

    @Test
    void aConditionNameIsAnItemWhereItIsCompared() {
        String items = START + """
                       01 A PIC 9.
                           88 N VALUE 1.
                       01 G.
                           05 N PIC 9.
                       PROCEDURE DIVISION.
                """;
        String statements = """
                           IF N OF A AND N OF G = 1
                               DISPLAY "Y".
                """;
        byte[] source = (items + statements).getBytes(StandardCharsets.US_ASCII);
        SourceProgram program = SourceProgram.read(source).orElseThrow();
        assertEquals(items + statements, new String(program.source(), StandardCharsets.US_ASCII));
        SourceStatement.If choice = (SourceStatement.If) program.statements().getFirst();
        assertEquals(
                new SourceCondition.Joined(
                        "AND",
                        new SourceCondition.Name("N OF A"),
                        new SourceCondition.Relation(
                                Optional.of(new Formula.Value(new Term.Item("N OF G"))),
                                "=",
                                new Formula.Value(new Term.Number("1")))),
                choice.condition());
    }

    @Test
    void aLongReferenceIsBrokenBetweenItsWords() {
        String items = START + """
                       01 A-RECORD-WITH-A-LONG-NAME.
                           05 A-GROUP-WITH-A-LONG-NAME.
                               10 AN-ITEM-WITH-A-LONG-NAME OCCURS 9 PIC X.
                       77 A-SUBSCRIPT-WITH-A-LONG-NAME PIC 9.
                       PROCEDURE DIVISION.
                """;
        String statements = """
                           MOVE AN-ITEM-WITH-A-LONG-NAME OF A-GROUP-WITH-A-LONG-NAME OF
                           A-RECORD-WITH-A-LONG-NAME(A-SUBSCRIPT-WITH-A-LONG-NAME + 1)
                           TO A-SUBSCRIPT-WITH-A-LONG-NAME.
                """;
        byte[] source = (items + statements).getBytes(StandardCharsets.US_ASCII);
        String written = new String(SourceProgram.read(source).orElseThrow().source(), StandardCharsets.US_ASCII);
        assertEquals(items + statements, written);
    }

    /** One item over each record, which redefines it behind its last item at level 01 or 77. */
    @Test
    void theBytesOfEachRecordAreShown() {
        byte[] source = (START + ITEMS + "       PROCEDURE DIVISION.\n           DISPLAY G.\n")
                .getBytes(StandardCharsets.US_ASCII);
        String shown = new String(SourceProgram.read(source).orElseThrow().sourceWithStorageShown(),
                StandardCharsets.US_ASCII);
        assertTrue(shown.contains("""
                       01 R REDEFINES G PIC X(20).
                       01 STORED-BYTES-1 REDEFINES G PIC X(20).
                       77 I PIC 9 VALUE 2.
                       77 STORED-BYTES-2 REDEFINES I PIC X.
                """), shown);
        assertTrue(shown.contains("""
                           05 B PIC 9.
                       01 STORED-BYTES-3 REDEFINES V PIC X(3).
                       PROCEDURE DIVISION.
                """), shown);
        assertTrue(shown.endsWith("""
                           DISPLAY STORED-BYTES-1 NO ADVANCING.
                           DISPLAY STORED-BYTES-2 NO ADVANCING.
                           DISPLAY STORED-BYTES-3 NO ADVANCING.
                """), shown);
    }
}
