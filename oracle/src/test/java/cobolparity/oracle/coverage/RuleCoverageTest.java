package cobolparity.oracle.coverage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** The rules in docs/semantics-notes.md and the code that recognises them belong together. */
class RuleCoverageTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));
    private static final Path NOTES = CORPUS.resolveSibling("docs").resolve("semantics-notes.md");

    private static final Pattern TABLE_ROW = Pattern.compile("\\| `([a-z0-9-]+)` \\|.*\\| (`[^|]*`) \\|[^|]*\\|");
    private static final Pattern BULLET = Pattern.compile("- \\*\\*`([a-z0-9-]+)`\\*\\* (.*)");
    private static final Pattern QUOTED = Pattern.compile("`([^`]+)`");

    /** A rule in the document and the corpus programs it names. */
    private record Documented(String id, List<String> programs) {}

    /** The document, with every bullet on a line of its own. */
    private static List<String> notes() throws IOException {
        return Files.readString(NOTES).replaceAll("\n  (?=\\S)", " ").lines().toList();
    }

    private static List<Documented> documented() throws IOException {
        List<Documented> rules = new ArrayList<>();
        for (String line : notes()) {
            Matcher row = TABLE_ROW.matcher(line);
            Matcher bullet = BULLET.matcher(line);
            if (row.matches()) {
                rules.add(new Documented(row.group(1), quoted(row.group(2))));
            } else if (bullet.matches()) {
                // The programs stand in parentheses at the end, if there are any.
                String text = bullet.group(2);
                int parenthesis = text.endsWith("`)") ? text.lastIndexOf('(') : text.length();
                rules.add(new Documented(bullet.group(1), quoted(text.substring(parenthesis))));
            }
        }
        return rules;
    }

    private static List<String> quoted(String text) {
        return QUOTED.matcher(text).results().map(result -> result.group(1)).toList();
    }

    private static Map<String, Path> acceptedPrograms() throws IOException {
        Map<String, Path> programs = new HashMap<>();
        try (Stream<Path> files = Files.walk(CORPUS)) {
            files.filter(file -> file.getParent().endsWith("accepted"))
                    .forEach(file -> programs.put(file.getFileName().toString().replace(".cbl", ""), file));
        }
        return programs;
    }

    @Test
    void theDocumentAndTheCodeHaveTheSameRules() throws IOException {
        assertEquals(
                Stream.of(Rule.values()).map(Rule::id).toList(), documented().stream().map(Documented::id).toList());
    }

    /** So that nobody adds a rule without an id. */
    @Test
    void everyNoteHasAnIdOrSaysWhyNot() throws IOException {
        boolean rules = false;
        for (String line : notes()) {
            if (line.startsWith("#")) {
                rules = !line.equals("# Semantics notes") && !line.equals("## Numeric literals, items and moves");
            } else if (rules && (line.startsWith("- ") || line.startsWith("| "))) {
                assertTrue(
                        BULLET.matcher(line).matches() || TABLE_ROW.matcher(line).matches()
                                || line.startsWith("- **rejected** ") || line.startsWith("- **background** ")
                                || line.startsWith("| Id | Rule |"),
                        line);
            }
        }
    }

    /** Otherwise the counts would mean nothing. */
    @TestFactory
    List<DynamicTest> eachRuleIsFoundInTheProgramsThatDemonstrateIt() throws IOException {
        Map<String, Path> programs = acceptedPrograms();
        List<DynamicTest> tests = new ArrayList<>();
        for (Documented rule : documented()) {
            for (String program : rule.programs()) {
                tests.add(dynamicTest(rule.id() + " in " + program, () -> {
                    assertTrue(programs.containsKey(program), "there is no corpus program " + program);
                    byte[] source = Files.readAllBytes(programs.get(program));
                    List<String> found = RuleCoverage.rulesIn(source).stream().map(Rule::id).toList();
                    assertTrue(found.contains(rule.id()), () -> "found only " + found);
                }));
            }
        }
        assertFalse(tests.isEmpty());
        return tests;
    }

    private static byte[] program(String item, String statement) {
        return ("       IDENTIFICATION DIVISION.\n       PROGRAM-ID. RULES.\n       DATA DIVISION.\n"
                        + "       WORKING-STORAGE SECTION.\n       01 A PIC " + item + ".\n"
                        + "       PROCEDURE DIVISION.\n           " + statement + ".\n")
                .getBytes(StandardCharsets.US_ASCII);
    }

    /** The two rules that no corpus program can show. */
    @Test
    void theRulesAboutStoredBytesAreFound() {
        assertTrue(RuleCoverage.rulesIn(program("S9(3) VALUE \"12A\"", "DISPLAY A")).contains(Rule.STORED_SIGN_REPAIR));
        assertTrue(RuleCoverage.rulesIn(program("S9(3)", "MOVE -0.0 TO A")).contains(Rule.STORED_NEGATIVE_ZERO));
    }

    @Test
    void nothingElseIsFound() {
        assertEquals(
                EnumSet.of(Rule.LITERAL_NUMBER, Rule.STORED_SIGN, Rule.END_NO_STOP_RUN),
                RuleCoverage.rulesIn(program("S9(5)V99", "MOVE -42.5 TO A")));
        assertEquals(
                EnumSet.of(Rule.OUTPUT_LINE, Rule.END_NO_STOP_RUN),
                RuleCoverage.rulesIn(program("9(3) VALUE \"123\"", "DISPLAY A")));
        assertEquals(
                EnumSet.of(
                        Rule.MOVE_TO_ITSELF, Rule.MOVE_EQUAL_PICTURES, Rule.VALUE_TEXT_IN_NUMBER, Rule.END_NO_STOP_RUN),
                RuleCoverage.rulesIn(program("9(3) VALUE \"1A\"", "MOVE A TO A")));
        assertEquals(
                EnumSet.of(Rule.LITERAL_TEXT_TO_TEXT, Rule.END_STOP_RUN),
                RuleCoverage.rulesIn(program("X(3) VALUE \"AB\"", "MOVE \"ABC\" TO A STOP RUN")));
    }

    /** Only what runs counts, and a STOP RUN in a phrase that does not run is not there. */
    @Test
    void statementsInPhrasesCountWhenTheyRun() {
        assertEquals(
                EnumSet.of(Rule.VALUE_NONE, Rule.OUTPUT_NO_ADVANCING, Rule.OUTPUT_OPEN_LINE, Rule.END_STOP_RUN,
                        Rule.END_AFTER_STOP_RUN),
                RuleCoverage.rulesIn(program("9", "DISPLAY 1 NO ADVANCING STOP RUN DISPLAY 2")));
        assertEquals(
                EnumSet.of(Rule.VALUE_NONE, Rule.OUTPUT_LINE, Rule.END_STOP_RUN, Rule.SIZE_ERROR_PHRASES),
                RuleCoverage.rulesIn(program("9", "ADD 10 TO A SIZE ERROR DISPLAY 1 STOP RUN END-ADD STOP RUN")));
        assertEquals(
                EnumSet.of(Rule.VALUE_NONE, Rule.END_NO_STOP_RUN),
                RuleCoverage.rulesIn(program("9", "ADD 1 TO A ON SIZE ERROR DISPLAY 1 STOP RUN")));
    }

    /** The rules about arithmetic that a statement with the item A exercises, when A is PIC S9(3) and holds 7. */
    private static Set<Rule> arithmetic(String statement) {
        Set<Rule> found = RuleCoverage.rulesIn(program("S9(3) VALUE 7", statement));
        found.removeIf(rule -> rule.compareTo(Rule.RECEIVER_AS_OPERAND) < 0
                || rule.compareTo(Rule.OPERAND_SIGN_REPAIR) > 0);
        return found;
    }

    /** A rule counts only where it makes a difference. */
    @Test
    void nothingElseIsFoundInArithmetic() {
        assertEquals(EnumSet.of(Rule.RECEIVER_AS_OPERAND), arithmetic("ADD 1 TO A"));
        assertEquals(EnumSet.of(Rule.RECEIVER_AS_OPERAND), arithmetic("ADD 0 TO A"));
        assertEquals(EnumSet.of(Rule.RECEIVER_AS_OPERAND), arithmetic("ADD 0.4 TO A"));
        assertEquals(EnumSet.of(Rule.RECEIVER_AS_OPERAND, Rule.RESULT_CUT), arithmetic("ADD 0.5 TO A"));
        assertEquals(EnumSet.of(Rule.RECEIVER_AS_OPERAND, Rule.RESULT_ROUNDED), arithmetic("ADD 0.5 TO A ROUNDED"));
        assertEquals(EnumSet.of(Rule.RECEIVER_AS_OPERAND, Rule.RESULT_TOO_LARGE), arithmetic("ADD 999.0 TO A"));
        assertEquals(EnumSet.of(Rule.GIVING), arithmetic("DIVIDE 8 BY 2 GIVING A REMAINDER A"));
        assertEquals(
                EnumSet.of(Rule.GIVING, Rule.REMAINDER),
                arithmetic("DIVIDE 9 BY 2 GIVING A REMAINDER A"));
        assertEquals(EnumSet.noneOf(Rule.class), arithmetic("COMPUTE A = ( A + 5 ) * 2 - A"));
        assertEquals(EnumSet.of(Rule.COMPUTE_ORDER), arithmetic("COMPUTE A = A + 5 * A"));
        assertEquals(EnumSet.noneOf(Rule.class), arithmetic("COMPUTE A = A + ( 5 + 2 )"));
        assertEquals(EnumSet.of(Rule.COMPUTE_SPACING), arithmetic("COMPUTE A = A* 5"));
        assertEquals(EnumSet.noneOf(Rule.class), arithmetic("COMPUTE A = ( A - 6 ) / 3"));
        assertEquals(
                EnumSet.of(Rule.COMPUTE_PRECISION, Rule.RESULT_CUT), arithmetic("COMPUTE A = 2 / 3 * 3"));
        assertEquals(EnumSet.of(Rule.DIVISION_BY_ZERO), arithmetic("COMPUTE A = A / 0"));
        assertEquals(
                EnumSet.of(Rule.DIVISION_BY_ZERO, Rule.COMPUTE_SIZE_ERROR), arithmetic("COMPUTE A = A / 0 * 2"));
    }

    /** That a rule applies is not enough. The run has to end in another way without it. */
    @Test
    void aRuleCountsOnlyIfItChangesTheEnd() {
        // What a rule leaves in an item can be overwritten before anything shows it.
        assertShows(Rule.LITERAL_BLANK, "9(3)", "MOVE \" \" TO A");
        assertHides(Rule.LITERAL_BLANK, "9(3)", "MOVE \" \" TO A MOVE 1 TO A");
        assertShows(Rule.LITERAL_BLANK, "9(3)", "MOVE \" \" TO A DISPLAY A MOVE 1 TO A");
        assertShows(Rule.RESULT_CUT, "9", "ADD 1.5 TO A");
        assertHides(Rule.RESULT_CUT, "9", "ADD 1.5 TO A SUBTRACT A FROM A");
        assertShows(Rule.VALUE_NONE, "9", "DISPLAY A");
        assertHides(Rule.VALUE_NONE, "9", "MOVE 1 TO A DISPLAY A");
        // A rule can leave the same bytes as any other one would.
        assertShows(Rule.MOVE_EQUAL_PICTURES, "9(3) VALUE \"1A\"", "MOVE A TO A");
        assertHides(Rule.MOVE_EQUAL_PICTURES, "9(3) VALUE \"1AB\"", "MOVE A TO A");
        assertShows(Rule.RECEIVER_AS_OPERAND, "9 VALUE 2", "ADD 1 TO A");
        assertHides(Rule.RECEIVER_AS_OPERAND, "9", "ADD 1 TO A");
        assertShows(Rule.SIZE_ERROR_KEEPS_BYTES, "9", "ADD 12 TO A SIZE ERROR CONTINUE");
        assertHides(Rule.SIZE_ERROR_KEEPS_BYTES, "9", "ADD 10 TO A SIZE ERROR CONTINUE");
        // Nothing is left to run, so it is the same whether the run ends here.
        assertShows(Rule.SIZE_ERROR_STOP_RUN, "9", "ADD 10 TO A SIZE ERROR STOP RUN END-ADD DISPLAY 2");
        assertHides(Rule.SIZE_ERROR_STOP_RUN, "9", "ADD 10 TO A SIZE ERROR STOP RUN END-ADD STOP RUN");
        // A number that is written in the shortest way looks the same without the rule.
        assertShows(Rule.DISPLAY_NUMBER_LITERAL, "9", "DISPLAY 007");
        assertShows(Rule.DISPLAY_NUMBER_LITERAL, "9", "DISPLAY 0.50");
        assertShows(Rule.DISPLAY_NUMBER_LITERAL, "9", "DISPLAY +7");
        assertHides(Rule.DISPLAY_NUMBER_LITERAL, "9", "DISPLAY 0.5 -7");
        assertShows(Rule.DISPLAY_UNSIGNED, "9(3) VALUE 12", "DISPLAY A");
        assertHides(Rule.DISPLAY_UNSIGNED, "9(3) VALUE 123", "DISPLAY A");
    }

    private static void assertShows(Rule rule, String item, String statement) {
        Set<Rule> found = RuleCoverage.rulesIn(program(item, statement));
        assertTrue(found.contains(rule), () -> statement + " does not show " + rule.id() + ", only " + found);
    }

    private static void assertHides(Rule rule, String item, String statement) {
        Set<Rule> found = RuleCoverage.rulesIn(program(item, statement));
        assertFalse(found.contains(rule), () -> statement + " shows " + rule.id());
    }

    /** A repair that another statement would do as well still shows in the bytes at the end. */
    @Test
    void aRepairCountsIfItIsThereAtTheEnd() {
        assertShows(Rule.STORED_SIGN_REPAIR, "S9(3) VALUE \"12A\"", "DISPLAY A DISPLAY A");
        assertHides(Rule.STORED_SIGN_REPAIR, "S9(3) VALUE \"12A\"", "DISPLAY A MOVE 1 TO A");
    }

    /** Working out an operation on two literals counts only if a later division shows it. */
    @Test
    void whatTheCompilerWorksOutHasToShow() {
        assertTrue(arithmetic("COMPUTE A = 2 * 3 * A").isEmpty());
        assertShows(Rule.COMPUTE_CONSTANTS, "V9(38)", "COMPUTE A ROUNDED = (0.7 + 1.3) / 3");
        assertHides(Rule.COMPUTE_CONSTANTS, "V9(38)", "COMPUTE A ROUNDED = (0.7 + 1.4) / 3");
        assertHides(Rule.COMPUTE_CONSTANTS, "9(5)", "COMPUTE A ROUNDED = (0.7 + 1.3) / 3");
        // The zero that is worked out has a decimal place.
        assertShows(Rule.COMPUTE_CONSTANTS, "V9(38)", "COMPUTE A ROUNDED = (1.5 - 1.5 + 2) / 3");
    }

    /** What a division loses counts only if the exact result would be stored in another way. */
    @Test
    void whatADivisionLosesHasToShow() {
        assertShows(Rule.COMPUTE_PRECISION, "9(3)", "COMPUTE A = 10 / 3 * 3");
        assertHides(Rule.COMPUTE_PRECISION, "9(3)", "COMPUTE A ROUNDED = 10 / 3 * 3");
        assertHides(Rule.COMPUTE_PRECISION, "9(3)", "COMPUTE A = 10 / 3 * 2");
    }

    /** Rules about words that the compiled program does not have. The statement is found by its place in the source. */
    @Test
    void theRightStatementIsFoundInTheSource() {
        assertShows(Rule.GIVING, "9 VALUE 1", "ADD 2 A GIVING A");
        assertHides(Rule.GIVING, "9 VALUE 1", "COMPUTE A = A + 2");
        assertHides(Rule.GIVING, "9 VALUE 1", "ADD 2 A GIVING A\n           COMPUTE A = 1");
        assertShows(Rule.GIVING, "9 VALUE 1", "ADD 9 TO A NOT SIZE ERROR STOP RUN\n"
                + "           SIZE ERROR ADD 1 A GIVING A");
        assertShows(Rule.REMAINDER_NOT_ROUNDED, "9 VALUE 1", "DIVIDE 2.6 BY 3 GIVING A REMAINDER A ROUNDED");
        assertHides(Rule.REMAINDER_NOT_ROUNDED, "9 VALUE 1", "DIVIDE 2.6 BY 3 GIVING A REMAINDER A");
        assertHides(Rule.REMAINDER_NOT_ROUNDED, "9 VALUE 1", "DIVIDE 2.4 BY 3 GIVING A REMAINDER A ROUNDED");
        // Parentheses that say the same leave nothing for the rule.
        assertShows(Rule.COMPUTE_ORDER, "9 VALUE 1", "COMPUTE A = 1 + A * 2");
        assertHides(Rule.COMPUTE_ORDER, "9 VALUE 1", "COMPUTE A = 1 + ( A * 2 )");
        assertHides(Rule.COMPUTE_ORDER, "9 VALUE 1", "COMPUTE A = 1 + A * 1");
    }

    /** Characters that a rule puts into a literal have to reach the output or an item. */
    @Test
    void whatALineLeavesInALiteralHasToShow() {
        String continued = "MOVE \"AB\n      -    \"CD\" TO A";
        assertShows(Rule.SOURCE_SHORT_LINE, "X(99)", continued);
        assertHides(Rule.SOURCE_SHORT_LINE, "X(2)", continued);
        assertHides(Rule.SOURCE_SHORT_LINE, "X(99)", continued + " MOVE \"A\" TO A");
        assertShows(Rule.SOURCE_EMPTY_LITERAL, "X", "DISPLAY \"\"");
        assertHides(Rule.SOURCE_EMPTY_LITERAL, "X", "MOVE \"\" TO A MOVE \"A\" TO A");
    }

    /** The places of a division count only if the last one reaches the stored bytes. */
    @Test
    void theLastPlaceOfAQuotientHasToShow() {
        String times = " *\n           1" + "0".repeat(37);
        assertTrue(arithmetic("COMPUTE A = A / 9" + times + " * 10").contains(Rule.DIVISION_PLACES));
        assertTrue(arithmetic("COMPUTE A ROUNDED = A / 9" + times).contains(Rule.DIVISION_PLACES));
        assertFalse(arithmetic("COMPUTE A = A / 9" + times).contains(Rule.DIVISION_PLACES));
        // The last of the 38 places is a zero here.
        assertFalse(arithmetic("COMPUTE A = A / 8" + times + " * 10").contains(Rule.DIVISION_PLACES));
        // With a phrase the item keeps its bytes, whatever the quotient is.
        assertFalse(arithmetic("COMPUTE A = A / 9" + times + " * 10\n           SIZE ERROR DISPLAY 1")
                .contains(Rule.DIVISION_PLACES));
    }

    /** The places that a literal got from an addition count only if they change what a division gives. */
    @Test
    void theNewPlacesOfALiteralHaveToShow() {
        String times = " *\n           1" + "0".repeat(37);
        assertTrue(arithmetic("COMPUTE A = ( A * .1 + 3 ) / 3" + times + " * 100")
                .contains(Rule.LITERAL_KEEPS_PLACES));
        assertTrue(arithmetic("COMPUTE A = A * .1 + 3\n           COMPUTE A = .7 / 3" + times + " * 100")
                .contains(Rule.LITERAL_KEEPS_PLACES));
        assertFalse(arithmetic("COMPUTE A = ( A * .1 + 3 ) / 3").contains(Rule.LITERAL_KEEPS_PLACES));
        assertFalse(arithmetic("COMPUTE A = ( A * .1 + 3 ) / 7" + times + " * 100")
                .contains(Rule.LITERAL_KEEPS_PLACES));
    }

    @Test
    void theReportCountsProgramsAndNamesWhatIsMissing() {
        int all = Rule.values().length;
        RuleCoverage coverage = new RuleCoverage();
        coverage.add(EnumSet.allOf(Rule.class));
        coverage.add(EnumSet.of(Rule.MOVE_CHAIN));
        assertEquals(List.of(), coverage.missing());
        assertTrue(coverage.report().contains("       2  move-chain\n"), coverage.report());
        assertTrue(
                coverage.report().endsWith("2 programs, " + all + " of " + all + " rules exercised\n"),
                coverage.report());

        RuleCoverage incomplete = new RuleCoverage();
        incomplete.add(EnumSet.complementOf(EnumSet.of(Rule.NAME_CASE)));
        assertTrue(incomplete.report()
                .endsWith((all - 1) + " of " + all + " rules exercised\nnot exercised: name-case\n"));
    }
}
