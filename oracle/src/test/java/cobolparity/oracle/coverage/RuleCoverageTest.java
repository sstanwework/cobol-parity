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
                EnumSet.of(Rule.VALUE_NONE, Rule.LITERAL_NUMBER, Rule.STORED_SIGN, Rule.END_NO_STOP_RUN),
                RuleCoverage.rulesIn(program("S9(5)V99", "MOVE -42.5 TO A")));
        assertEquals(
                EnumSet.of(Rule.DISPLAY_UNSIGNED, Rule.OUTPUT_LINE, Rule.END_NO_STOP_RUN),
                RuleCoverage.rulesIn(program("9(3) VALUE \"123\"", "DISPLAY A")));
        assertEquals(
                EnumSet.of(Rule.MOVE_TO_ITSELF, Rule.MOVE_EQUAL_PICTURES, Rule.VALUE_TEXT_IN_NUMBER, Rule.END_NO_STOP_RUN),
                RuleCoverage.rulesIn(program("9(3) VALUE \"1A\"", "MOVE A TO A")));
        assertEquals(
                EnumSet.of(Rule.VALUE_TEXT, Rule.LITERAL_TEXT_TO_TEXT, Rule.END_STOP_RUN),
                RuleCoverage.rulesIn(program("X(3) VALUE \"AB\"", "MOVE \"ABC\" TO A STOP RUN")));
    }

    /** Only what runs counts, and a STOP RUN in a phrase that does not run is not there. */
    @Test
    void statementsInPhrasesCountWhenTheyRun() {
        assertEquals(
                EnumSet.of(Rule.VALUE_NONE, Rule.OUTPUT_NO_ADVANCING, Rule.OUTPUT_OPEN_LINE, Rule.END_STOP_RUN,
                        Rule.END_AFTER_STOP_RUN, Rule.DISPLAY_NUMBER_LITERAL),
                RuleCoverage.rulesIn(program("9", "DISPLAY 1 NO ADVANCING STOP RUN DISPLAY 2")));
        assertEquals(
                EnumSet.of(Rule.VALUE_NONE, Rule.OUTPUT_LINE, Rule.DISPLAY_NUMBER_LITERAL, Rule.END_STOP_RUN,
                        Rule.RECEIVER_AS_OPERAND, Rule.SIZE_ERROR_KEEPS_BYTES, Rule.SIZE_ERROR_PHRASES,
                        Rule.SIZE_ERROR_STOP_RUN),
                RuleCoverage.rulesIn(program("9", "ADD 10 TO A SIZE ERROR DISPLAY 1 STOP RUN END-ADD STOP RUN")));
        assertEquals(
                EnumSet.of(Rule.VALUE_NONE, Rule.END_NO_STOP_RUN, Rule.RECEIVER_AS_OPERAND),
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
                EnumSet.of(Rule.GIVING, Rule.RESULT_CUT, Rule.REMAINDER),
                arithmetic("DIVIDE 9 BY 2 GIVING A REMAINDER A"));
        assertEquals(EnumSet.noneOf(Rule.class), arithmetic("COMPUTE A = ( A + 5 ) * 2 - A"));
        assertEquals(EnumSet.of(Rule.COMPUTE_ORDER), arithmetic("COMPUTE A = A + 5 * A"));
        assertEquals(EnumSet.of(Rule.COMPUTE_CONSTANTS), arithmetic("COMPUTE A = A + ( 5 + 2 )"));
        assertEquals(EnumSet.of(Rule.COMPUTE_SPACING), arithmetic("COMPUTE A = A* 5"));
        assertEquals(EnumSet.noneOf(Rule.class), arithmetic("COMPUTE A = ( A - 6 ) / 3"));
        assertEquals(
                EnumSet.of(Rule.COMPUTE_PRECISION, Rule.RESULT_CUT), arithmetic("COMPUTE A = 2 / 3 * 3"));
        assertEquals(EnumSet.of(Rule.DIVISION_BY_ZERO), arithmetic("COMPUTE A = A / 0"));
        assertEquals(
                EnumSet.of(Rule.DIVISION_BY_ZERO, Rule.COMPUTE_SIZE_ERROR), arithmetic("COMPUTE A = A / 0 * 2"));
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
        assertTrue(coverage.report().endsWith("2 programs, " + all + " of " + all + " rules exercised\n"), coverage.report());

        RuleCoverage incomplete = new RuleCoverage();
        incomplete.add(EnumSet.complementOf(EnumSet.of(Rule.NAME_CASE)));
        assertTrue(incomplete.report().endsWith((all - 1) + " of " + all + " rules exercised\nnot exercised: name-case\n"));
    }
}
