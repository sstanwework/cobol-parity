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
import java.util.stream.Collectors;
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

    /** The two rules about stored bytes are found without a group around the item too. */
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

    // Conditions

    /** What every test about conditions has: A is 5, B is 6, X is a text, and the last byte of S is no digit. */
    private static final String ITEMS = String.join("\n       ",
            "9(3) VALUE 5.",
            "01 B PIC 9(3) VALUE 6.",
            "01 D PIC 9V9 VALUE 5.",
            "01 X PIC X(3) VALUE \"5\".",
            "01 S PIC S9(3) VALUE \"12A\"");

    /** @param hiding the same statement with something in it that makes the rule not matter */
    private static void assertShowsAndHides(Rule rule, String showing, String hiding) {
        assertShows(rule, ITEMS, showing);
        assertHides(rule, ITEMS, hiding);
    }

    /** Both answers have to lead to something else, and without the rule the answer has to be another one. */
    @Test
    void aComparisonCountsOnlyIfItsResultShows() {
        assertShowsAndHides(Rule.COMPARE_NUMBERS, "IF A = D DISPLAY 1", "IF A = D CONTINUE");
        assertShowsAndHides(Rule.COMPARE_OPERATORS, "IF A NOT > 5 DISPLAY 1", "IF A NOT > 5 CONTINUE");
        assertShowsAndHides(Rule.COMPARE_NUMBER_WITH_TEXT, "IF A = \"005\" DISPLAY 1", "IF A = \"777\" DISPLAY 1");
        assertShowsAndHides(Rule.COMPARE_TEXTS, "IF X = \"5\" DISPLAY 1", "IF X = \"6\" DISPLAY 1");
        assertShowsAndHides(Rule.COMPARE_TEXT_WITH_NUMBER,
                "MOVE \"50\" TO X IF X = 5.0 DISPLAY 1", "MOVE \"50\" TO X IF X = 7.0 DISPLAY 1");
        assertShowsAndHides(Rule.COMPARE_FIGURATIVE,
                "MOVE \"0\" TO X IF X = ZERO DISPLAY 1", "MOVE \"5\" TO X IF X = ZERO DISPLAY 1");
        assertShowsAndHides(Rule.COMPARE_LITERAL_TOO_LONG, "IF A > -1000 DISPLAY 1", "IF A < 1000 DISPLAY 1");
        assertShowsAndHides(Rule.COMPARE_EXPRESSION, "IF A / 2 > 2 DISPLAY 1", "IF A / 2 < 9 DISPLAY 1");
        assertShowsAndHides(Rule.COMPARE_DIVISION_BY_ZERO, "IF A / 0 > 9 DISPLAY 1", "IF A / 0 > -9 DISPLAY 1");
    }

    // Records

    private static Set<Rule> rulesInRecords(String data, String statement) {
        return RuleCoverage.rulesIn(("       IDENTIFICATION DIVISION.\n       PROGRAM-ID. RULES.\n"
                        + "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n" + data.indent(7)
                        + "       PROCEDURE DIVISION.\n           " + statement + ".\n")
                .getBytes(StandardCharsets.US_ASCII));
    }

    /** A part whose length is only known when the program runs is compared with ZERO as long as it is. */
    @Test
    void aPartOfUnknownLengthIsComparedWithAFigurativeConstant() {
        String data = "01 A PIC X(3) VALUE \"00A\".\n01 L PIC 9 VALUE 2.\n";
        assertTrue(rulesInRecords(data, "IF A(1:L) = ZERO DISPLAY 1").contains(Rule.OUTPUT_LINE));
        assertFalse(rulesInRecords(data, "IF A(1:L) NOT = ZERO DISPLAY 1").contains(Rule.OUTPUT_LINE));
    }

    /** A condition name on a group tests text, and one on an item inside a group counts like any other. */
    @Test
    void conditionNamesOnGroupsAndInsideThemCount() {
        String data = """
                01 G.
                   88 G-ON VALUES "XY" "AB5".
                   05 X PIC X(2) VALUE "AB".
                   05 N PIC 9 VALUE 5.
                      88 N-ON VALUES 7 5.
                """;
        assertTrue(rulesInRecords(data, "IF G-ON DISPLAY 1").contains(Rule.CONDITION_NAME));
        assertTrue(rulesInRecords(data, "IF N-ON DISPLAY 1").contains(Rule.CONDITION_NAME));
    }

    /** A part of length 0 shows nothing, so it cannot end in a space. */
    @Test
    void aPartOfLength0IsDisplayed() {
        String data = "01 A PIC X(3) VALUE \"AB \".\n01 L PIC 9 VALUE 0.\n";
        assertFalse(rulesInRecords(data, "DISPLAY A(1:L)").contains(Rule.DISPLAY_TEXT));
        assertTrue(rulesInRecords(data, "DISPLAY A(3:1)").contains(Rule.DISPLAY_TEXT));
    }

    @Test
    void howBytesThatAreNoDigitsAreComparedHasToShow() {
        String blank = "9(3) VALUE \"  5\".\n       01 B PIC ";
        // As a number 1Z5 would be 525. The blanks would make a number below zero, which is less than 5 as well.
        String letter = "9(3) VALUE \"1Z5\".\n       01 B PIC ";
        assertShows(Rule.COMPARE_EQUAL_PICTURES, letter + "9(3) VALUE 205", "IF A < B DISPLAY 1");
        assertHides(Rule.COMPARE_EQUAL_PICTURES, letter + "9(3) VALUE 705", "IF A < B DISPLAY 1");
        assertHides(Rule.COMPARE_EQUAL_PICTURES, blank + "9(3) VALUE 5", "IF A < B DISPLAY 1");
        assertShows(Rule.COMPARE_EQUAL_PICTURES,
                "9(2)V9 VALUE \"  5\".\n       01 B PIC 9(2)V9 VALUE .5", "IF A < B DISPLAY 1");
        assertShows(Rule.COMPARE_BAD_BYTES, blank + "9(4) VALUE 5", "IF A < B DISPLAY 1");
        assertHides(Rule.COMPARE_BAD_BYTES, blank + "9(4) VALUE 5", "IF A < 999 DISPLAY 1");
        // This one is about the item as well: whether it keeps its last byte.
        assertShowsAndHides(Rule.COMPARE_BAD_SIGN, "IF 0 < S CONTINUE", "IF A = 5 CONTINUE");
    }

    @Test
    void aTestCountsOnlyIfItsResultShows() {
        assertShowsAndHides(Rule.CLASS_NUMERIC, "IF S NUMERIC DISPLAY 1", "IF S NUMERIC CONTINUE");
        assertShowsAndHides(Rule.CLASS_ALPHABETIC, "IF X ALPHABETIC DISPLAY 1", "IF X NUMERIC DISPLAY 1");
        assertShowsAndHides(Rule.SIGN_CONDITION, "IF A POSITIVE DISPLAY 1", "IF A POSITIVE CONTINUE");
    }

    /** Another way to read the condition has to give another answer. */
    @Test
    void howAConditionIsReadHasToShow() {
        assertShowsAndHides(Rule.CONDITION_ORDER,
                "IF A = 5 OR B = 6 AND B = 7 DISPLAY 1", "IF A = 5 OR B = 6 AND B = 6 DISPLAY 1");
        assertShowsAndHides(Rule.CONDITION_SHORT_CIRCUIT,
                "IF A = 5 OR 0 < S CONTINUE", "IF A = 6 OR 0 < S CONTINUE");
        assertShowsAndHides(Rule.CONDITION_ABBREVIATED,
                "IF A = 4 OR 5 DISPLAY 1", "IF A = 5 OR 4 DISPLAY 1");
        assertShowsAndHides(Rule.CONDITION_ABBREVIATED_NOT,
                "IF A NOT = 5 OR 6 DISPLAY 1", "IF A NOT = 7 OR 8 DISPLAY 1");
        assertShowsAndHides(Rule.CONDITION_ABBREVIATED_PARENTHESES,
                "IF A = (6 OR B = 7) DISPLAY 1", "IF A = (5 OR 6) DISPLAY 1");
    }

    @Test
    void aConditionNameCountsOnlyIfItShows() {
        String items = "9 VALUE 5.\n         88 N VALUES 1 4 THRU 6 FALSE 2";
        assertShows(Rule.CONDITION_NAME, items, "IF N DISPLAY 1");
        assertHides(Rule.CONDITION_NAME, items, "MOVE 1 TO A IF N DISPLAY 1");
        assertShows(Rule.SET_TRUE, items, "SET N TO TRUE");
        assertHides(Rule.SET_TRUE, items, "SET N TO TRUE MOVE 1 TO A");
        assertShows(Rule.SET_FALSE, items, "SET N TO FALSE");
        assertHides(Rule.SET_FALSE, items, "SET N TO FALSE MOVE 1 TO A");
    }

    /** The statements have to stand in another branch without the rule, and that has to make a difference. */
    @Test
    void whereABranchEndsHasToShow() {
        assertShowsAndHides(Rule.IF_ELSE,
                "IF A = 5 DISPLAY 1 ELSE DISPLAY 2", "IF A = 5 DISPLAY 1 ELSE DISPLAY 1");
        assertShowsAndHides(Rule.IF_NEAREST_ELSE,
                "IF A = 6 IF A = 5 DISPLAY 1 ELSE DISPLAY 2", "IF A = 5 IF A = 5 DISPLAY 1 ELSE DISPLAY 2");
        assertShowsAndHides(Rule.IF_PERIOD,
                "IF A = 6 DISPLAY 1. DISPLAY 2", "IF A = 5 DISPLAY 1. DISPLAY 2");
        assertShowsAndHides(Rule.IF_IN_SIZE_ERROR,
                "IF A = 5 ADD 999 TO A SIZE ERROR DISPLAY 1\n           ELSE DISPLAY 2",
                "IF A = 5 ADD 9 TO A SIZE ERROR DISPLAY 1\n           ELSE DISPLAY 2");
        assertShowsAndHides(Rule.IF_STOP_RUN,
                "IF A = 5 STOP RUN END-IF DISPLAY 1", "IF A = 5 STOP RUN END-IF STOP RUN");
        assertShowsAndHides(Rule.CONTINUE,
                "ADD 999 TO A SIZE ERROR CONTINUE", "ADD 9 TO A SIZE ERROR CONTINUE");
    }

    @Test
    void whichWhenWinsHasToShow() {
        assertShowsAndHides(Rule.EVALUATE_FIRST_MATCH,
                "EVALUATE A WHEN 5 DISPLAY 1 WHEN 5 DISPLAY 2", "EVALUATE A WHEN 5 DISPLAY 1 WHEN 6 DISPLAY 2");
        assertShowsAndHides(Rule.EVALUATE_STACKED_WHEN,
                "EVALUATE A WHEN 5 WHEN 6 DISPLAY 1", "EVALUATE A WHEN 6 WHEN 5 DISPLAY 1");
        assertShowsAndHides(Rule.EVALUATE_OBJECT,
                "EVALUATE A WHEN 5 DISPLAY 1", "EVALUATE A WHEN 5 CONTINUE");
        assertShowsAndHides(Rule.EVALUATE_RANGE,
                "EVALUATE A WHEN 1 THRU 9 DISPLAY 1", "EVALUATE A WHEN 5 THRU 9 DISPLAY 1");
        assertShowsAndHides(Rule.EVALUATE_NOT,
                "EVALUATE A WHEN NOT 1 THRU 9 DISPLAY 1", "EVALUATE A WHEN NOT 6 DISPLAY 1");
        assertShowsAndHides(Rule.EVALUATE_ALSO,
                "EVALUATE A ALSO B WHEN 5 ALSO 5 DISPLAY 1", "EVALUATE A ALSO B WHEN 5 ALSO 6 DISPLAY 1");
        assertShowsAndHides(Rule.EVALUATE_TRUE,
                "EVALUATE TRUE WHEN A = 5 DISPLAY 1", "EVALUATE TRUE WHEN A = 5 CONTINUE");
        assertShowsAndHides(Rule.EVALUATE_CONDITION,
                "EVALUATE A = 5 WHEN TRUE DISPLAY 1", "EVALUATE A = 5 WHEN ANY DISPLAY 1");
        assertShowsAndHides(Rule.EVALUATE_READS_AGAIN,
                "EVALUATE S ALSO S NUMERIC WHEN 0 THRU 1 ALSO ANY\n           CONTINUE WHEN ANY ALSO TRUE DISPLAY 1",
                "EVALUATE S NUMERIC WHEN TRUE DISPLAY 1\n           WHEN FALSE DISPLAY 2");
        assertShowsAndHides(Rule.EVALUATE_NESTED,
                "EVALUATE A WHEN 5 EVALUATE B\n           WHEN 7 DISPLAY 1 WHEN 6 DISPLAY 2",
                "EVALUATE A WHEN 5 EVALUATE B\n           WHEN 6 DISPLAY 1 WHEN 7 DISPLAY 2");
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

    @Test
    void itCountsTheProgramsOfEachRuleAndNamesTheRareOnes() {
        RuleCoverage coverage = new RuleCoverage();
        coverage.add(EnumSet.allOf(Rule.class));
        coverage.add(EnumSet.complementOf(EnumSet.of(Rule.MOVE_CHAIN, Rule.NAME_CASE)));
        coverage.add(EnumSet.complementOf(EnumSet.of(Rule.NAME_CASE)));
        assertEquals(3, coverage.programs(Rule.OUTPUT_LINE));
        assertEquals(2, coverage.programs(Rule.MOVE_CHAIN));
        assertEquals(1, coverage.programs(Rule.NAME_CASE));
        assertEquals(List.of(), coverage.rarerThan(1));
        assertEquals(List.of(Rule.NAME_CASE), coverage.rarerThan(2));
        // In the order of the notes.
        assertEquals(List.of(Rule.MOVE_CHAIN, Rule.NAME_CASE), coverage.rarerThan(3));
    }

    // Paragraphs and loops

    /** Statements and headers like P-1 and S-1 SECTION, each on a line of its own. The last one has no period. */
    private static String code(String... lines) {
        return Stream.of(lines)
                .map(line -> (line.matches("[PS]-\\d( SECTION)?\\.") ? "       " : "           ") + line)
                .collect(Collectors.joining("\n"))
                .strip();
    }

    @Test
    void whereAJumpLeadsHasToShow() {
        assertShowsAndHides(Rule.PROCEDURE_FALL_THROUGH,
                code("CONTINUE.", "P-1.", "P-2.", "DISPLAY 1"), code("CONTINUE.", "P-1.", "P-2.", "CONTINUE"));
        assertShowsAndHides(Rule.GO_TO, code("GO TO P-1.", "DISPLAY 1.", "P-1"), code("GO TO P-1.", "P-1"));
        assertShowsAndHides(Rule.GO_TO_DEPENDING,
                code("MOVE 1 TO A", "GO TO P-1 DEPENDING ON A", "DISPLAY 1.", "P-1"),
                code("MOVE 1 TO A", "GO TO P-1 DEPENDING ON A.", "P-1"));
        assertShowsAndHides(Rule.GO_TO_DEPENDING_NONE,
                code("GO TO P-1 DEPENDING ON A", "DISPLAY 1.", "P-1"), code("GO TO P-1 DEPENDING ON A.", "P-1"));
        assertShowsAndHides(Rule.GO_TO_DEPENDING_DECIMALS,
                code("MOVE 0.6 TO D", "GO TO P-1 DEPENDING ON D", "DISPLAY 1.", "P-1"),
                code("MOVE 0.4 TO D", "GO TO P-1 DEPENDING ON D", "DISPLAY 1.", "P-1"));
        String jump = code("GO TO P-1 DEPENDING ON A", "DISPLAY 1.", "P-1");
        assertShows(Rule.GO_TO_DEPENDING_32_BITS, "9(10) VALUE 4294967297", jump);
        assertHides(Rule.GO_TO_DEPENDING_32_BITS, "9(10) VALUE 4294967298", jump);
        assertShows(Rule.GO_TO_DEPENDING_BAD_BYTES, "9(3) VALUE \"  1\"", jump);
        assertHides(Rule.GO_TO_DEPENDING_BAD_BYTES, "9(3) VALUE \"  2\"", jump);
    }

    @Test
    void whatRunsBehindAWhenThatDoesNotLeaveHasToShow() {
        for (String other : List.of("WHEN 5 DISPLAY 1", "WHEN OTHER DISPLAY 1")) {
            assertShowsAndHides(Rule.EVALUATE_EXIT,
                    code("EVALUATE A WHEN 5 EXIT", other), code("EVALUATE A WHEN 5 EXIT CONTINUE", other));
            assertShowsAndHides(Rule.EVALUATE_GO_TO_DEPENDING,
                    code("EVALUATE A WHEN 5", "GO TO P-1 DEPENDING ON A", other + ".", "P-1"),
                    code("EVALUATE A WHEN 6", "GO TO P-1 DEPENDING ON A", other + ".", "P-1"));
        }
        assertShowsAndHides(Rule.EVALUATE_EXIT,
                code("EVALUATE A WHEN 5 DISPLAY 1 EXIT", "WHEN ANY DISPLAY 1"),
                code("EVALUATE A WHEN 5 DISPLAY 1 EXIT", "WHEN 1 DISPLAY 1"));
    }

    @Test
    void whereAnExitLeadsHasToShow() {
        assertShowsAndHides(Rule.EXIT, code("EXIT", "DISPLAY 1"), code("DISPLAY 1", "EXIT"));
        assertShowsAndHides(Rule.EXIT_PARAGRAPH,
                code("CONTINUE.", "P-1.", "EXIT PARAGRAPH", "DISPLAY 1"), code("CONTINUE.", "P-1.", "EXIT PARAGRAPH"));
        assertShowsAndHides(Rule.EXIT_PARAGRAPH_IN_FRONT,
                code("EXIT PARAGRAPH.", "P-1.", "DISPLAY 1"), code("EXIT PARAGRAPH.", "P-1.", "CONTINUE"));
        assertShowsAndHides(Rule.EXIT_SECTION,
                code("CONTINUE.", "S-1 SECTION.", "P-1.", "EXIT SECTION.", "P-2.", "DISPLAY 1"),
                code("CONTINUE.", "S-1 SECTION.", "P-1.", "EXIT SECTION.", "P-2.", "CONTINUE"));
        assertShowsAndHides(Rule.EXIT_SECTION_IN_FRONT,
                code("EXIT SECTION.", "P-1.", "DISPLAY 2.", "S-1 SECTION.", "DISPLAY 1"),
                code("EXIT SECTION.", "P-1.", "DISPLAY 2.", "S-1 SECTION.", "CONTINUE"));
    }

    @Test
    void whichParagraphANameMeansHasToShow() {
        assertShowsAndHides(Rule.PROCEDURE_NAME_IN_SECTION,
                code("CONTINUE.", "S-1 SECTION.", "GO TO P-1.", "P-1.", "DISPLAY 1 STOP RUN.", "S-2 SECTION.", "P-1.",
                        "DISPLAY 2"),
                code("CONTINUE.", "S-1 SECTION.", "GO TO P-1.", "P-1.", "DISPLAY 1 STOP RUN.", "S-2 SECTION.", "P-1.",
                        "DISPLAY 1"));
        assertShowsAndHides(Rule.PROCEDURE_NAME_QUALIFIED,
                code("CONTINUE.", "S-1 SECTION.", "GO TO P-1 OF S-2.", "P-1.", "DISPLAY 1.", "S-2 SECTION.", "P-1.",
                        "DISPLAY 2"),
                code("CONTINUE.", "S-1 SECTION.", "GO TO P-1 OF S-2.", "P-1.", "CONTINUE.", "S-2 SECTION.", "P-1.",
                        "DISPLAY 2"));
    }

    @Test
    void whereARangeEndsHasToShow() {
        assertShowsAndHides(Rule.PERFORM,
                code("PERFORM P-1", "DISPLAY 1 STOP RUN.", "P-1.", "DISPLAY 2"),
                code("PERFORM P-1", "STOP RUN.", "P-1.", "DISPLAY 2"));
        assertShowsAndHides(Rule.PERFORM_SECTION,
                code("PERFORM S-1 STOP RUN.", "S-1 SECTION.", "P-1.", "DISPLAY 1.", "P-2.", "DISPLAY 2"),
                code("PERFORM S-1 STOP RUN.", "S-1 SECTION.", "P-1.", "DISPLAY 1.", "P-2.", "CONTINUE"));
        assertShowsAndHides(Rule.PERFORM_THRU,
                code("PERFORM P-1 THRU P-2 STOP RUN.", "P-1.", "DISPLAY 1.", "P-2.", "DISPLAY 2"),
                code("PERFORM P-1 THRU P-2 STOP RUN.", "P-1.", "DISPLAY 1.", "P-2.", "CONTINUE"));
        assertShowsAndHides(Rule.PERFORM_THRU_BACKWARDS,
                code("PERFORM P-2 THRU P-1 STOP RUN.", "P-1.", "DISPLAY 1.", "P-2.", "DISPLAY 2.", "P-3.",
                        "GO TO P-1"),
                code("PERFORM P-2 THRU P-1 STOP RUN.", "P-1.", "CONTINUE.", "P-2.", "DISPLAY 2.", "P-3.",
                        "GO TO P-1"));
        assertShowsAndHides(Rule.PERFORM_OPEN_AT_END,
                code("PERFORM P-2 THRU P-1", "DISPLAY 1 STOP RUN.", "P-1.", "CONTINUE.", "P-2"),
                code("PERFORM P-2 THRU P-1", "STOP RUN.", "P-1.", "CONTINUE.", "P-2"));
        assertShowsAndHides(Rule.PERFORM_EXIT_SECTION,
                code("PERFORM P-1", "DISPLAY 1 STOP RUN.", "S-1 SECTION.", "P-1.", "EXIT SECTION"),
                code("PERFORM P-1", "STOP RUN.", "S-1 SECTION.", "P-1.", "EXIT SECTION"));
    }

    @Test
    void whichPerformEndsHasToShow() {
        // P-2 performs a range that it is in itself, and only the older PERFORM ends with it.
        String inside = "MOVE 6 TO A PERFORM P-1 THRU P-3.";
        assertShowsAndHides(Rule.PERFORM_NEWEST_ONLY,
                code("PERFORM P-2 STOP RUN.", "P-1.", "CONTINUE.", "P-2.", "IF A = 5", inside, "P-3.", "DISPLAY 1"),
                code("PERFORM P-2 STOP RUN.", "P-1.", "CONTINUE.", "P-2.", "IF A = 5", inside, "P-3.", "CONTINUE"));
        assertShowsAndHides(Rule.PERFORM_LEFT_OPEN,
                code("PERFORM P-2", "DISPLAY 1 STOP RUN.", "P-1.", "MOVE 6 TO A.", "P-2.", "IF A = 5 GO TO P-1"),
                code("PERFORM P-2", "STOP RUN.", "P-1.", "MOVE 6 TO A.", "P-2.", "IF A = 5 GO TO P-1"));
        assertShowsAndHides(Rule.PERFORM_RECURSIVE,
                code("PERFORM P-1", "DISPLAY 1 STOP RUN.", "P-1.", "IF A = 5 MOVE 6 TO A PERFORM P-1"),
                code("PERFORM P-1", "STOP RUN.", "P-1.", "IF A = 5 MOVE 6 TO A PERFORM P-1"));
    }

    @Test
    void howOftenALoopRunsHasToShow() {
        assertShowsAndHides(Rule.TIMES_ONCE,
                "PERFORM B TIMES MOVE 1 TO B DISPLAY 1 END-PERFORM", "PERFORM B TIMES MOVE 1 TO B END-PERFORM");
        assertShowsAndHides(Rule.TIMES_NONE,
                "PERFORM 0 TIMES DISPLAY 1 END-PERFORM", "PERFORM 0 TIMES CONTINUE END-PERFORM");
        String loop = "PERFORM A TIMES DISPLAY 1 END-PERFORM";
        assertShows(Rule.TIMES_BAD_BYTES, "9(3) VALUE \"  3\"", loop);
        assertHides(Rule.TIMES_BAD_BYTES, "9(3) VALUE \"  0\"", loop);
        assertShows(Rule.TIMES_64_BITS, "9(20) VALUE 18446744073709551617", loop);
        assertHides(Rule.TIMES_64_BITS, "9(20) VALUE 1", loop);
        assertShowsAndHides(Rule.TIMES_SHARED,
                code("PERFORM P-1 STOP RUN.", "P-1.", "PERFORM P-2 2 TIMES.", "P-2.", "DISPLAY 1",
                        "IF A = 5 MOVE 6 TO A PERFORM P-1"),
                code("PERFORM P-1 STOP RUN.", "P-1.", "PERFORM P-2 2 TIMES.", "P-2.", "CONTINUE",
                        "IF A = 5 MOVE 6 TO A PERFORM P-1"));
        assertShowsAndHides(Rule.LOOP_TEST_BEFORE,
                "PERFORM UNTIL A = 5 DISPLAY 1 END-PERFORM", "PERFORM UNTIL A = 5 CONTINUE END-PERFORM");
        assertShowsAndHides(Rule.LOOP_TEST_AFTER,
                code("PERFORM TEST AFTER UNTIL A = 5", "DISPLAY 1 END-PERFORM"),
                code("PERFORM TEST AFTER UNTIL A = 5", "CONTINUE END-PERFORM"));
    }

    @Test
    void whatAnItemOfALoopHoldsHasToShow() {
        String digit = "9.\n       01 B PIC 9 VALUE 1";
        assertShows(Rule.VARYING_STEP, digit,
                code("PERFORM VARYING A FROM 9 BY 1 UNTIL A = 1", "DISPLAY 1 END-PERFORM"));
        assertHides(Rule.VARYING_STEP, digit,
                code("PERFORM VARYING A FROM 9 BY 1 UNTIL A = 1", "CONTINUE END-PERFORM"));
        assertShowsAndHides(Rule.VARYING_STEP_AGAIN,
                code("PERFORM VARYING A FROM 1 BY B UNTIL A > 9", "ADD 1 TO B END-PERFORM"),
                code("PERFORM VARYING A FROM 1 BY B UNTIL A > 9", "ADD 0 TO B END-PERFORM"));
        assertShowsAndHides(Rule.VARYING_TEST_AFTER,
                code("PERFORM TEST AFTER VARYING A FROM 1 BY 1", "UNTIL A = 2 CONTINUE END-PERFORM"),
                code("PERFORM TEST AFTER VARYING A FROM 1 BY 1", "UNTIL A = 2 CONTINUE END-PERFORM MOVE 1 TO A"));
        String levels = code("PERFORM VARYING A FROM 1 BY 1 UNTIL A > 2", "AFTER B FROM 1 BY 1 UNTIL B > 2");
        assertShowsAndHides(Rule.AFTER_ORDER,
                levels + " DISPLAY A\n           END-PERFORM MOVE 1 TO A B",
                levels + " DISPLAY 1\n           END-PERFORM MOVE 1 TO A B");
        assertShowsAndHides(Rule.AFTER_RESTART,
                levels + " CONTINUE\n           END-PERFORM",
                levels + " CONTINUE\n           END-PERFORM MOVE 1 TO A B");
        assertShowsAndHides(Rule.EXIT_PERFORM_AFTER,
                levels + " EXIT PERFORM\n           END-PERFORM",
                levels + " EXIT PERFORM\n           END-PERFORM MOVE 1 TO A B");
    }

    @Test
    void whatAnInlinePerformSkipsHasToShow() {
        assertShowsAndHides(Rule.PERFORM_INLINE, "PERFORM DISPLAY 1 END-PERFORM", "PERFORM CONTINUE END-PERFORM");
        assertShowsAndHides(Rule.EXIT_PERFORM,
                "PERFORM EXIT PERFORM DISPLAY 1 END-PERFORM", "PERFORM DISPLAY 1 EXIT PERFORM END-PERFORM");
        assertShowsAndHides(Rule.EXIT_PERFORM_INNERMOST,
                code("PERFORM 2 TIMES PERFORM EXIT PERFORM END-PERFORM", "DISPLAY 1 END-PERFORM"),
                code("PERFORM 2 TIMES PERFORM EXIT PERFORM END-PERFORM", "CONTINUE END-PERFORM"));
        assertShowsAndHides(Rule.EXIT_PERFORM_CYCLE,
                "PERFORM 2 TIMES DISPLAY 1 EXIT PERFORM CYCLE END-PERFORM",
                "PERFORM 1 TIMES DISPLAY 1 EXIT PERFORM CYCLE END-PERFORM");
        assertShowsAndHides(Rule.EXIT_PERFORM_ON_TWO_LINES,
                code("PERFORM EXIT", "PERFORM END-PERFORM"), code("EXIT.", "PERFORM CONTINUE END-PERFORM"));
    }
}
