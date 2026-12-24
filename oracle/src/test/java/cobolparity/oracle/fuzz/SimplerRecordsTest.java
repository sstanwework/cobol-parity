package cobolparity.oracle.fuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.oracle.generator.Look;
import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceProgram;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** What the shrinker tries for groups, tables and redefinitions, and how it keeps each REDEFINES beside its item. */
class SimplerRecordsTest {
    private static final String DATA = """
                   01 GROUP-1.
                       05 ALPHA PIC X(2).
                       05 HOLDER.
                           10 BETA OCCURS 4 PIC 9.
                           10 GAMMA PIC X.
                       05 RHO REDEFINES HOLDER PIC X(5).
                   01 KAPPA PIC X(3).
                   01 LAMBDA REDEFINES KAPPA PIC 9(3).
                   01 MU REDEFINES KAPPA PIC X(2).
                   01 GROUP-2.
                       05 ALPHA PIC X.
            """;

    private static final String STATEMENTS = """
                       MOVE BETA OF HOLDER(2) TO GAMMA OF HOLDER.
                       DISPLAY ALPHA OF GROUP-1 RHO LAMBDA ALPHA IN GROUP-2.
                       STOP RUN.
            """;

    private static SourceProgram program() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                """ + DATA + "       PROCEDURE DIVISION.\n" + STATEMENTS;
        return SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow().withPlainLayout();
    }

    /** The entries of WORKING-STORAGE, then the statements, each part in one line. */
    private static String text(SourceProgram program) {
        String source = new String(program.source(), StandardCharsets.US_ASCII);
        int procedure = source.indexOf("PROCEDURE DIVISION.");
        String data = source.substring(source.indexOf("SECTION.") + 8, procedure);
        String statements = source.substring(procedure + "PROCEDURE DIVISION.".length());
        return oneLine(data) + " | " + oneLine(statements);
    }

    private static String oneLine(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    /** The programs that a simplification tries, with each REDEFINES mended as the shrinker mends it. */
    private static List<String> tried(Function<SourceProgram, List<SourceProgram>> simplification) {
        return simplification.apply(program()).stream()
                .map(candidate -> candidate.withItems(ItemTree.mended(candidate.items())))
                .map(SimplerRecordsTest::text)
                .toList();
    }

    private static void triesAll(Function<SourceProgram, List<SourceProgram>> simplification, String... expected) {
        List<String> tried = tried(simplification);
        for (String one : expected) {
            assertTrue(tried.contains(one), one + "\nis not among\n" + String.join("\n", tried));
        }
    }

    @Test
    void theProgramReadsBackAsItWasWritten() {
        assertEquals(oneLine(DATA) + " | " + oneLine(STATEMENTS), text(program()));
    }

    @Test
    void itemsGoOutOfGroupsWithWhatMentionsThem() {
        triesAll(SimplerRecords::fewerLevels,
                "01 GROUP-1. 05 ALPHA PIC X(2). 05 HOLDER. 10 GAMMA PIC X. 05 RHO REDEFINES HOLDER PIC X(5)."
                        + " 01 KAPPA PIC X(3). 01 LAMBDA REDEFINES KAPPA PIC 9(3). 01 MU REDEFINES KAPPA PIC X(2)."
                        + " 01 GROUP-2. 05 ALPHA PIC X."
                        + " | DISPLAY ALPHA OF GROUP-1 RHO LAMBDA ALPHA IN GROUP-2. STOP RUN.");
        // A group keeps at least one item.
        assertFalse(tried(SimplerRecords::fewerLevels).stream().anyMatch(one -> one.contains("05 HOLDER. 05")));
    }

    @Test
    void aGroupMakesWayForItsItemsAndLeavesTheirReferences() {
        // GROUP-2 goes, and ALPHA IN GROUP-2 loses its qualifier. HOLDER is redefined, so it stays.
        triesAll(SimplerRecords::fewerLevels,
                "01 GROUP-1. 05 ALPHA PIC X(2). 05 HOLDER. 10 BETA OCCURS 4 PIC 9. 10 GAMMA PIC X."
                        + " 05 RHO REDEFINES HOLDER PIC X(5). 01 KAPPA PIC X(3). 01 LAMBDA REDEFINES KAPPA PIC 9(3)."
                        + " 01 MU REDEFINES KAPPA PIC X(2). 01 ALPHA PIC X."
                        + " | MOVE BETA OF HOLDER(2) TO GAMMA OF HOLDER."
                        + " DISPLAY ALPHA OF GROUP-1 RHO LAMBDA ALPHA. STOP RUN.");
        assertFalse(tried(SimplerRecords::fewerLevels).stream().anyMatch(one -> one.contains("05 BETA")));
    }

    @Test
    void anItemTakesThePlaceAndTheNameOfItsGroup() {
        // So that a statement that names the record itself can stay: references to what was in it name the record,
        // what tests a condition name of another item in it goes, and the item of the other record stays as it is.
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 REC.
                           05 ALPHA PIC 9.
                               88 ONE VALUE 1.
                           05 BETA PIC X.
                               88 BLANK-B VALUE " ".
                       01 OTHER-REC.
                           05 BETA PIC X.
                       PROCEDURE DIVISION.
                           IF ONE
                               DISPLAY REC ALPHA OF REC.
                           IF BLANK-B
                               DISPLAY BETA IN REC.
                           MOVE BETA OF OTHER-REC TO BETA OF REC.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        List<String> tried = SimplerRecords.fewerLevels(program.withPlainLayout()).stream()
                .map(SimplerRecordsTest::text)
                .toList();
        String other = " 01 OTHER-REC. 05 BETA PIC X. | ";
        for (String one : List.of(
                "01 REC PIC 9. 88 ONE VALUE 1." + other
                        + "IF ONE DISPLAY REC REC. MOVE BETA OF OTHER-REC TO REC. STOP RUN.",
                "01 REC PIC X. 88 BLANK-B VALUE \" \"." + other
                        + "IF BLANK-B DISPLAY REC. MOVE BETA OF OTHER-REC TO REC. STOP RUN.")) {
            assertTrue(tried.contains(one), one + "\nis not among\n" + String.join("\n", tried));
        }
        // Neither a table nor a group takes the place of a group.
        assertFalse(tried(SimplerRecords::fewerLevels).stream()
                .anyMatch(one -> one.contains("05 HOLDER PIC 9") || one.startsWith("01 GROUP-1. 10")));
        assertTrue(tried(SimplerRecords::fewerLevels).stream().anyMatch(one -> one.contains("05 HOLDER PIC X.")));
    }

    @Test
    void aConditionNameQualifiedByItsItemIsFoundToo() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 REC.
                           05 ALPHA OCCURS 3 PIC 9.
                               88 ONE VALUE 1.
                       01 OTHER-REC.
                           05 BETA PIC X.
                               88 BLANK-B VALUE " ".
                       PROCEDURE DIVISION.
                           IF ONE OF ALPHA OF REC(2) OR BLANK-B OF BETA
                               DISPLAY REC OTHER-REC.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow()
                .withPlainLayout();
        String table = "01 REC. 05 ALPHA OCCURS 3 PIC 9. 88 ONE VALUE 1.";
        String other = " 01 OTHER-REC. 05 BETA PIC X. 88 BLANK-B VALUE \" \". | ";
        String statements = " DISPLAY REC OTHER-REC. STOP RUN.";
        // The table without OCCURS, and the condition name without its subscript
        String plain = "01 REC. 05 ALPHA PIC 9. 88 ONE VALUE 1." + other
                + "IF ONE OF ALPHA OF REC OR BLANK-B OF BETA" + statements;
        List<String> fewer = SimplerRecords.fewerOccurrences(program).stream().map(SimplerRecordsTest::text).toList();
        assertTrue(fewer.contains(plain), plain + "\nis not among\n" + String.join("\n", fewer));
        // BETA in the place of OTHER-REC, and the condition name without BETA as its qualifier
        String single = table + " 01 OTHER-REC PIC X. 88 BLANK-B VALUE \" \". | "
                + "IF ONE OF ALPHA OF REC(2) OR BLANK-B" + statements;
        List<String> levels = SimplerRecords.fewerLevels(program).stream().map(SimplerRecordsTest::text).toList();
        assertTrue(levels.contains(single), single + "\nis not among\n" + String.join("\n", levels));
    }

    @Test
    void aTableGetsFewerOccurrencesOrNone() {
        String before = "01 GROUP-1. 05 ALPHA PIC X(2). 05 HOLDER. 10 BETA ";
        String after = " PIC 9. 10 GAMMA PIC X. 05 RHO REDEFINES HOLDER PIC X(5). 01 KAPPA PIC X(3)."
                + " 01 LAMBDA REDEFINES KAPPA PIC 9(3). 01 MU REDEFINES KAPPA PIC X(2). 01 GROUP-2. 05 ALPHA PIC X. | ";
        String statements = " TO GAMMA OF HOLDER. DISPLAY ALPHA OF GROUP-1 RHO LAMBDA ALPHA IN GROUP-2. STOP RUN.";
        triesAll(SimplerRecords::fewerOccurrences,
                before + "OCCURS 1" + after + "MOVE BETA OF HOLDER(2)" + statements,
                before + "OCCURS 2" + after + "MOVE BETA OF HOLDER(2)" + statements,
                before + "OCCURS 3" + after + "MOVE BETA OF HOLDER(2)" + statements,
                before.strip() + after + "MOVE BETA OF HOLDER" + statements);
    }

    @Test
    void aRedefinitionGetsBytesOfItsOwnAndTheNextOneRedefinesWhatIsLeft() {
        String group = "01 GROUP-1. 05 ALPHA PIC X(2). 05 HOLDER. 10 BETA OCCURS 4 PIC 9. 10 GAMMA PIC X.";
        String rest = " 01 GROUP-2. 05 ALPHA PIC X. | " + oneLine(STATEMENTS);
        triesAll(SimplerRecords::fewerRedefinitions,
                group + " 05 RHO PIC X(5). 01 KAPPA PIC X(3). 01 LAMBDA REDEFINES KAPPA PIC 9(3)."
                        + " 01 MU REDEFINES KAPPA PIC X(2)." + rest,
                // MU cannot redefine KAPPA behind LAMBDA, which is no redefinition now, so it gets bytes of its own.
                group + " 05 RHO REDEFINES HOLDER PIC X(5). 01 KAPPA PIC X(3). 01 LAMBDA PIC 9(3). 01 MU PIC X(2)."
                        + rest);
    }

    @Test
    void whenTheRedefinedItemGoesTheFirstRedefinitionTakesItsPlace() {
        SourceProgram program = program();
        List<SourceItem> withoutKappa = new ArrayList<>(program.items());
        withoutKappa.remove(1);
        assertEquals(
                "01 GROUP-1. 05 ALPHA PIC X(2). 05 HOLDER. 10 BETA OCCURS 4 PIC 9. 10 GAMMA PIC X."
                        + " 05 RHO REDEFINES HOLDER PIC X(5). 01 LAMBDA PIC 9(3). 01 MU REDEFINES LAMBDA PIC X(2)."
                        + " 01 GROUP-2. 05 ALPHA PIC X. | " + oneLine(STATEMENTS),
                text(program.withItems(ItemTree.mended(withoutKappa))));
    }

    @Test
    void namesGetShorterInEveryReference() {
        triesAll(program -> List.of(Simplifications.shorterNames(program).getFirst()),
                "01 A. 05 B PIC X(2). 05 C. 10 D OCCURS 4 PIC 9. 10 E PIC X. 05 F REDEFINES C PIC X(5)."
                        + " 01 G PIC X(3). 01 H REDEFINES G PIC 9(3). 01 I REDEFINES G PIC X(2). 01 J. 05 B PIC X."
                        + " | MOVE D OF C(2) TO E OF C. DISPLAY B OF A F H B IN J. STOP RUN.");
    }

    @Test
    void aNameNoLongerThanThePlainOneGetsThePlainOneToo() {
        // As when an item in a group takes the place of its group, or the items in front of it go
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 B PIC 9.
                           88 N1 VALUE 1.
                       PROCEDURE DIVISION.
                           IF N1
                               DISPLAY B.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow()
                .withPlainLayout();
        List<SourceProgram> smaller = Simplifications.shorterNames(program).stream()
                .filter(candidate -> ProgramSize.of(candidate).compareTo(ProgramSize.of(program)) < 0)
                .toList();
        List<String> expected = List.of(
                "01 A PIC 9. 88 N0 VALUE 1. | IF N0 DISPLAY A. STOP RUN.",
                "01 A PIC 9. 88 N1 VALUE 1. | IF N1 DISPLAY A. STOP RUN.",
                "01 B PIC 9. 88 N0 VALUE 1. | IF N0 DISPLAY B. STOP RUN.");
        assertEquals(expected, smaller.stream().map(SimplerRecordsTest::text).toList());
    }

    @Test
    void aRecordWithFillerKeepsItsGroup() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 GROUP-1.
                           05 FILLER PIC X.
                           05 HOLDER.
                               10 FILLER PIC X.
                               10 ALPHA PIC X.
                       PROCEDURE DIVISION.
                           DISPLAY ALPHA.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        List<String> tried = SimplerRecords.fewerLevels(program.withPlainLayout()).stream()
                .map(SimplerRecordsTest::text)
                .toList();
        // Below level 01, a group with FILLER makes way for its items.
        String flat = "01 GROUP-1. 05 FILLER PIC X. 05 FILLER PIC X. 05 ALPHA PIC X. | DISPLAY ALPHA. STOP RUN.";
        assertTrue(tried.contains(flat), String.join("\n", tried));
        assertFalse(tried.stream().anyMatch(one -> one.startsWith("01 FILLER")), String.join("\n", tried));
    }

    @Test
    void anItemInAGroupGetsThePlainLayoutOnItsOwn() {
        Look lower = new Look(0, 0, false, Look.Letters.LOWER, false, 12, false, List.of(), "", "");
        SourceItem group = program().items().getFirst();
        SourceItem alpha = group.items().getFirst().withLooks(List.of(lower, lower, lower, lower));
        SourceItem lowerGroup = group.withLooks(List.of(lower, lower)).withItems(List.of(alpha));
        SourceProgram program = program().withItems(List.of(lowerGroup));
        assertTrue(text(program).startsWith("01 group-1. 05 alpha pic x(2). |"), text(program));
        List<String> tried = Simplifications.ALL.getLast().apply(program).stream()
                .map(SimplerRecordsTest::text)
                .filter(one -> one.startsWith("01 group-1. 05 ALPHA PIC X(2). |"))
                .toList();
        assertFalse(tried.isEmpty());
    }

    @Test
    void aRecordGoesWithWhatMentionsTheItemsInIt() {
        triesAll(Simplifications::fewerItems,
                "01 KAPPA PIC X(3). 01 LAMBDA REDEFINES KAPPA PIC 9(3). 01 MU REDEFINES KAPPA PIC X(2)."
                        + " 01 GROUP-2. 05 ALPHA PIC X. | DISPLAY LAMBDA ALPHA IN GROUP-2. STOP RUN.",
                // Two records at once, and LAMBDA in the place of KAPPA
                "01 LAMBDA PIC 9(3). 01 MU REDEFINES LAMBDA PIC X(2)."
                        + " 01 GROUP-2. 05 ALPHA PIC X. | DISPLAY LAMBDA ALPHA IN GROUP-2. STOP RUN.");
    }

    @Test
    void aReferenceMentionsWhatItCanName() {
        List<String> group1 = ItemTree.qualifiedNames(program().items(), List.of(0));
        assertEquals(List.of("GROUP-1", "ALPHA OF GROUP-1", "HOLDER OF GROUP-1", "BETA OF HOLDER OF GROUP-1",
                "GAMMA OF HOLDER OF GROUP-1", "RHO OF GROUP-1"), group1);
        assertEquals(
                List.of("BETA OF HOLDER OF GROUP-1"), ItemTree.qualifiedNames(program().items(), List.of(0, 1, 0)));
        for (String mentions : List.of("ALPHA OF GROUP-1", "ALPHA", "BETA OF GROUP-1(2)", "BETA IN HOLDER OF GROUP-1",
                "KAPPA(BETA(1):)", "KAPPA(1:GAMMA)", "KAPPA(RHO + 1:2)", "KAPPA(RHO(BETA(1)):)")) {
            assertTrue(Reference.mentions(mentions, group1), mentions);
        }
        for (String other : List.of("ALPHA IN GROUP-2", "BETA OF GROUP-2", "BETA OF GROUP-1 OF HOLDER", "KAPPA(1:2)",
                "KAPPA(ALPHA IN GROUP-2:)")) {
            assertFalse(Reference.mentions(other, group1), other);
        }
    }

    @Test
    void referencesGetLessBetweenTheirParentheses() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 TABLE-1.
                           05 CELL OCCURS 3 PIC X(4).
                       01 I PIC 9.
                       PROCEDURE DIVISION.
                           MOVE CELL(I + 1)(I:2) TO CELL(CELL(1)).
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        List<String> tried = SimplerRecords.plainerReferences(program).stream()
                .map(SimplerRecordsTest::text)
                .map(one -> one.substring(one.indexOf("| ") + 2))
                .toList();
        assertEquals(List.of(
                "MOVE CELL(I + 1) TO CELL(CELL(1)). STOP RUN.",
                "MOVE CELL(I + 1)(I:) TO CELL(CELL(1)). STOP RUN.",
                "MOVE CELL(1)(I:2) TO CELL(CELL(1)). STOP RUN.",
                "MOVE CELL(I)(I:2) TO CELL(CELL(1)). STOP RUN.",
                "MOVE CELL(I + 1)(1:2) TO CELL(CELL(1)). STOP RUN.",
                "MOVE CELL(I + 1)(I:2) TO CELL(1). STOP RUN."), tried);
        for (SourceProgram candidate : SimplerRecords.plainerReferences(program)) {
            assertTrue(ProgramSize.of(candidate).compareTo(ProgramSize.of(program)) < 0, text(candidate));
        }
    }

    @Test
    void everyItemInEveryGroupCounts() {
        assertEquals(11, ProgramSize.of(program()).items());
    }

    /** The shrinker only tries programs that are smaller than the one it has. */
    @Test
    void whatRecordsGiveIsSmaller() {
        ProgramSize size = ProgramSize.of(program());
        List<Function<SourceProgram, List<SourceProgram>>> simplifications = List.of(
                SimplerRecords::fewerLevels, SimplerRecords::fewerOccurrences, SimplerRecords::fewerRedefinitions,
                SimplerRecords::plainerReferences);
        for (Function<SourceProgram, List<SourceProgram>> simplification : simplifications) {
            for (SourceProgram candidate : simplification.apply(program())) {
                assertTrue(ProgramSize.of(candidate).compareTo(size) < 0, text(candidate));
            }
        }
    }

    @Test
    void aLevelBelowAGroupGetsTwoDigits() {
        String source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. TEST.
                       DATA DIVISION.
                       WORKING-STORAGE SECTION.
                       01 GROUP-1.
                           5 ALPHA PIC X.
                       PROCEDURE DIVISION.
                           DISPLAY ALPHA.
                           STOP RUN.
                """;
        SourceProgram program = SourceProgram.read(source.getBytes(StandardCharsets.US_ASCII)).orElseThrow();
        List<String> tried = Simplifications.plainerWording(program).stream().map(SimplerRecordsTest::text).toList();
        assertTrue(tried.contains("01 GROUP-1. 05 ALPHA PIC X. | DISPLAY ALPHA. STOP RUN."), String.join("\n", tried));
        assertFalse(tried.stream().anyMatch(one -> one.contains("01 ALPHA")), String.join("\n", tried));
    }
}
