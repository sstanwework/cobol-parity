package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.frontend.Frontend;
import cobolparity.ir.Program;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

/**
 * Loops and jumps at their edges: counts that are zero, negative, too long or no number at all, steps that do not fit,
 * ranges that overlap in every way, and every way to leave a loop.
 *
 * <p>Each check displays something in every pass, so it shows the order of things and not only where they end. None
 * runs for ever: the ones whose loop could, leave it after a few passes.
 */
@Tag("oracle")
class ControlFlowEdgeCasesTest {
    /** A check can leave a PERFORM open or two, and only {@link #MOST_OPEN} can be. */
    private static final int CHECKS_PER_PROGRAM = 100;
    /** GnuCOBOL can have this many PERFORMs open. */
    private static final int MOST_OPEN = 254;
    private static final long MOST_STEPS = 10_000_000;

    /**
     * Statements that display a few characters, without the end of a line.
     *
     * @param statements with # where the number of the check belongs, and {@code @} in front of the header of a
     *     paragraph or section
     * @param entries the descriptions of its items, in the same way
     */
    private record Check(String statements, List<String> entries) {
        Check numbered(int number) {
            String n = Integer.toString(number);
            // A value can have a # too, behind the one in the name.
            return new Check(
                    statements.replace("#", n), entries.stream().map(entry -> entry.replaceFirst("#", n)).toList());
        }
    }

    private record Group(String name, List<Check> checks) {}

    /** A value for an item, with its picture. */
    private record Value(String picture, String value) {
        String entry(String name) {
            return "01 " + name + "# PIC " + picture + " VALUE " + value;
        }
    }

    private static final String COUNTER = "01 N# PIC 99 VALUE 0";
    /** Ends a loop that could go on for ever. */
    private static final String LIMIT = "ADD 1 TO N# IF N# > 9 EXIT PERFORM END-IF\n";

    @TestFactory
    List<DynamicTest> controlFlowMatchesGnuCobol() {
        Oracle oracle = Oracle.open();
        return Stream.of(
                        new Group("TIMES", times()),
                        new Group("TIMES with an item that changes", timesWithChanges()),
                        new Group("TIMES in a paragraph that performs itself", timesInRecursion()),
                        new Group("UNTIL", until()),
                        new Group("VARYING", varying()),
                        new Group("VARYING with the same item twice", varyingWithOneItem()),
                        new Group("AFTER", after()),
                        new Group("AFTER with three and four levels", deeperAfter()),
                        new Group("GO TO DEPENDING ON", depending()),
                        new Group("the last statement of a WHEN", endsOfWhen()),
                        new Group("PERFORM in a range", performInRanges()),
                        new Group("GO TO in a range", goToInRanges()),
                        new Group("EXIT in loops", exits()),
                        new Group("as many open PERFORMs as there can be", mostOpen()))
                .map(g -> dynamicTest(g.name(), () -> requireSameResults(oracle, g.checks())))
                .toList();
    }

    // Counts and numbers

    private static List<Value> values(String picture, String... values) {
        return Stream.of(values).map(value -> new Value(picture, value)).toList();
    }

    /** Whole numbers of every size, around the edges of 32 and 64 bits too. */
    private static List<Value> wholeNumbers() {
        return Stream.of(
                        values("9", "0", "1", "9"),
                        values("9(3)", "0", "2", "999"),
                        values("S9(3)", "-999", "-1", "-0", "0", "+3", "999"),
                        values("9(9)", "4", "999999999"),
                        values("S9(9)", "-999999999", "5"),
                        values("9(10)", "2", "2147483647", "2147483648", "4294967295", "4294967296", "4294967298"),
                        values("S9(10)", "-2147483648", "-2147483649", "-4294967295", "-4294967294"),
                        values("9(18)", "3", "999999999999999999", "4294967297"),
                        values("S9(18)", "-999999999999999999", "-4294967293", "4"),
                        values("9(19)", "3", "9223372036854775807", "9223372036854775808", "9999999999999999999"),
                        values("S9(19)", "-9223372036854775807", "-9223372036854775809", "2"),
                        values("9(20)", "18446744073709551615", "18446744073709551616", "18446744073709551618"),
                        values("S9(20)", "-18446744073709551614", "-18446744073709551617", "1"),
                        // The second one is a multiple of 2 to the power of 64, plus 2.
                        values("9(38)", "5", "18446744073709551616000000000000000002", "9".repeat(38)),
                        values("S9(38)", "-3", "-18446744073709551615999999999999999999", "-" + "9".repeat(38)))
                .flatMap(List::stream)
                .toList();
    }

    /** Bytes that are no digits, behind the sign and in the last place, and fields that are not full. */
    private static List<Value> badDigits(int length) {
        List<Value> values = new ArrayList<>();
        for (String sign : List.of("", "S")) {
            String picture = sign + "9(" + length + ")";
            for (char c = ' '; c <= '~'; c++) {
                if (c != '"') {
                    values.add(new Value(picture, "\"" + c + "0".repeat(length - 2) + "1\""));
                    values.add(new Value(picture, "\"" + "0".repeat(length - 1) + c + "\""));
                }
            }
            for (String text : List.of("", "2", " 2", "-1", "+1", "1.", "~~", "p", "0p")) {
                String rest = " ".repeat(length - text.length());
                values.add(new Value(picture, "\"" + text + rest + "\""));
                values.add(new Value(picture, "\"" + rest + text + "\""));
            }
        }
        return values;
    }

    private static List<Value> counts() {
        List<Value> counts = new ArrayList<>(wholeNumbers());
        for (int length : List.of(2, 3, 9, 18, 20)) {
            counts.addAll(badDigits(length));
        }
        return counts;
    }

    private static List<Check> times() {
        List<Check> checks = new ArrayList<>();
        String body = LIMIT + "DISPLAY \"X\" NO ADVANCING\n";
        for (String count : List.of("0", "1", "007", "+3", "5", "9223372036854775807")) {
            checks.add(new Check("PERFORM " + count + " TIMES\n" + body + "END-PERFORM.", List.of(COUNTER)));
        }
        for (Value count : counts()) {
            checks.add(new Check(
                    "PERFORM A# TIMES\n" + body + "END-PERFORM.", List.of(COUNTER, count.entry("A"))));
        }
        // A range somewhere else cannot leave the loop, so these counts are small.
        for (Value count : values("S9(2)", "-99", "-1", "0", "1", "2", "12", "\"1p\"", "\"0A\"", "\"  \"")) {
            checks.add(new Check(
                    "PERFORM P# A# TIMES GO TO E#.\n@P#.\nADD 1 TO N# DISPLAY N# NO ADVANCING.\n@E#.\nCONTINUE.",
                    List.of(COUNTER, count.entry("A"))));
        }
        return checks;
    }

    /** The count is read once, whatever happens to the item. */
    private static List<Check> timesWithChanges() {
        List<Check> checks = new ArrayList<>();
        for (String change : List.of("MOVE 0 TO A#", "MOVE 9 TO A#", "ADD 1 TO A#", "SUBTRACT 1 FROM A#")) {
            for (String count : List.of("0", "1", "2", "5")) {
                List<String> entries = List.of(COUNTER, new Value("9", count).entry("A"));
                checks.add(new Check("PERFORM A# TIMES\n" + LIMIT + change + "\nDISPLAY A# NO ADVANCING\nEND-PERFORM.",
                        entries));
                checks.add(new Check("PERFORM 2 TIMES PERFORM P# A# TIMES END-PERFORM GO TO E#.\n@P#.\n" + change
                        + "\nDISPLAY A# NO ADVANCING.\n@E#.\nCONTINUE.", entries));
            }
        }
        return checks;
    }

    /** There is one counter for each PERFORM, however often it is open. */
    private static List<Check> timesInRecursion() {
        List<Check> checks = new ArrayList<>();
        for (int depth = 1; depth <= 5; depth++) {
            for (int outside = 1; outside <= 3; outside++) {
                for (int inside = 0; inside <= 4; inside++) {
                    for (String loop : List.of(inside + " TIMES", "A# TIMES")) {
                        checks.add(new Check(
                                "PERFORM P# " + outside + " TIMES GO TO E#.\n@P#.\nADD 1 TO D# N#\n"
                                        + "DISPLAY D# NO ADVANCING\nIF D# < " + depth + " AND N# < 40\n"
                                        + "PERFORM P# " + loop + "\nEND-IF\nSUBTRACT 1 FROM D#\n"
                                        + "DISPLAY \"-\" NO ADVANCING.\n@E#.\nCONTINUE.",
                                List.of(COUNTER, "01 D# PIC 9 VALUE 0", new Value("9", "" + inside).entry("A"))));
                    }
                }
            }
        }
        return checks;
    }

    private static List<Check> until() {
        List<Check> checks = new ArrayList<>();
        List<String> conditions = List.of("A# > 3", "A# = 3", "NOT A# < 2", "A# = 2 OR 5", "A# > 1 AND N# > 3",
                "L#", "NOT L#", "A# IS NUMERIC", "A# IS NOT NUMERIC", "A# IS ZERO", "A# IS NOT NEGATIVE", "A# = \"4\"");
        for (String condition : conditions) {
            for (String test : List.of("", "TEST BEFORE", "WITH TEST AFTER")) {
                for (Value value : values("S9", "0", "2", "3", "9", "-5", "\" \"", "\"A\"", "\"p\"")) {
                    List<String> entries = List.of(COUNTER, value.entry("A"), "88 L# VALUE 4 THRU 6");
                    checks.add(new Check("PERFORM " + test + " UNTIL " + condition + "\n" + LIMIT
                            + "DISPLAY A# NO ADVANCING ADD 1 TO A#\nEND-PERFORM.", entries));
                }
            }
        }
        return checks;
    }

    /** Every item with every start, and every item with every step. The bytes of the items show each rule of MOVE. */
    private static List<Check> varying() {
        List<String> pictures = List.of("9", "99", "S9", "S99", "V9", "SV99", "9V9", "S9V99", "9(9)", "S9(10)",
                "9(18)", "S9(18)", "9(16)V99", "9(19)", "S9(20)V9(5)", "9(38)");
        List<Value> others = List.of(
                new Value("S9(3)", "-5"), new Value("S9(3)", "999"), new Value("9", "3"), new Value("S9V99", "-0.75"),
                new Value("9(18)", "999999999999999998"), new Value("9(20)", "10000000000000000002"),
                new Value("S9(5)V9(5)", "-00001.50000"), new Value("99", "\" 2\""), new Value("S99", "\"1p\""),
                new Value("9(3)", "\"1A3\""));
        List<String> starts = List.of("0", "1", "-1", "10", "0.5", "-9.99", "999999999999999999", "ZERO", "B#");
        List<String> steps = List.of("1", "-1", "3", "0.1", "-0.55", "15", "100", "-2147483648", "B#");
        List<Check> checks = new ArrayList<>();
        for (String picture : pictures) {
            for (String start : starts) {
                for (Value other : start.equals("B#") ? others : others.subList(0, 1)) {
                    checks.add(varying(picture, start, "1", other, "A# > 4", ""));
                    checks.add(varying(picture, start, "-1", other, "A# < 0 OR A# = 5", "TEST AFTER"));
                }
            }
            for (String step : steps) {
                for (Value other : step.equals("B#") ? others : others.subList(0, 1)) {
                    checks.add(varying(picture, "1", step, other, "A# > 40", ""));
                    checks.add(varying(picture, "8", step, other, "A# = 9 OR 0", "TEST AFTER"));
                }
            }
        }
        return checks;
    }

    private static Check varying(
            String picture, String start, String step, Value other, String condition, String test) {
        return new Check(
                "PERFORM " + test + "\nVARYING A# FROM " + start + "\nBY " + step + "\nUNTIL " + condition + "\n"
                        + LIMIT + "DISPLAY A# \",\" NO ADVANCING\nEND-PERFORM.",
                List.of(COUNTER, "01 A# PIC " + picture, other.entry("B")));
    }

    /** The item is its own start, step or limit, or the statements in the loop change it. */
    private static List<Check> varyingWithOneItem() {
        List<Check> checks = new ArrayList<>();
        List<String> loops = List.of(
                "A# FROM A# BY 1 UNTIL A# > 4", "A# FROM 1 BY A# UNTIL A# > 8", "A# FROM A# BY A# UNTIL A# > 8",
                "A# FROM B# BY B# UNTIL A# > B#", "A# FROM 1 BY B# UNTIL A# > B#", "A# FROM B# BY 1 UNTIL A# = B#");
        List<String> changes = List.of("CONTINUE", "ADD 1 TO A#", "ADD 1 TO B#", "MOVE 0 TO B#", "SUBTRACT 2 FROM B#");
        for (String loop : loops) {
            for (String change : changes) {
                for (String value : List.of("0", "1", "3", "-2")) {
                    for (String test : List.of("", "TEST AFTER ")) {
                        checks.add(new Check("PERFORM " + test + "\nVARYING " + loop + "\n" + LIMIT
                                + "DISPLAY A# B# \",\" NO ADVANCING\n" + change + "\nEND-PERFORM.",
                                List.of(COUNTER, new Value("S9", value).entry("A"), new Value("S9", "2").entry("B"))));
                    }
                }
            }
        }
        return checks;
    }

    /** Two levels, also with items of the outer one in the inner one. */
    private static List<Check> after() {
        List<String> outer = List.of("1 BY 1 UNTIL A# > 2", "1 BY 1 UNTIL A# > 0", "3 BY -1 UNTIL A# < 1",
                "8 BY 1 UNTIL A# = 0", "1 BY B# UNTIL A# > 4", "1 BY 1 UNTIL A# = 4 OR B# = 2");
        List<String> inner = List.of("1 BY 1 UNTIL B# > 2", "1 BY 1 UNTIL B# > 0", "A# BY 1 UNTIL B# > 2",
                "1 BY A# UNTIL B# > 4", "1 BY 1 UNTIL B# > A#", "5 BY -2 UNTIL B# < A#", "9 BY 1 UNTIL B# = 1");
        List<String> changes = List.of("", "IF N# = 3 EXIT PERFORM CYCLE END-IF", "IF N# = 3 EXIT PERFORM END-IF",
                "IF N# = 2 ADD 1 TO A# END-IF", "IF N# = 2 MOVE 1 TO B# END-IF");
        List<Check> checks = new ArrayList<>();
        for (String first : outer) {
            for (String second : inner) {
                for (String test : List.of("", "TEST AFTER ")) {
                    for (String change : changes) {
                        checks.add(new Check("PERFORM " + test + "\nVARYING A# FROM " + first + "\nAFTER B# FROM "
                                + second + "\n" + LIMIT + change + "\nDISPLAY A# B# \",\" NO ADVANCING\nEND-PERFORM.",
                                List.of(COUNTER, "01 A# PIC 9 VALUE 7", "01 B# PIC 9 VALUE 6")));
                    }
                }
            }
        }
        return checks;
    }

    private static List<Check> deeperAfter() {
        List<String> levels = List.of("FROM 1 BY 1 UNTIL @ > 2", "FROM 2 BY -1 UNTIL @ = 0", "FROM 1 BY 1 UNTIL @ > 0",
                "FROM A# BY 1 UNTIL @ > 2", "FROM 1 BY 1 UNTIL @ > A#");
        List<Check> checks = new ArrayList<>();
        for (String a : levels.subList(0, 3)) {
            for (String b : levels) {
                for (String c : levels) {
                    for (String d : List.of("", levels.get(0), levels.get(4))) {
                        for (String test : List.of("", "TEST AFTER ")) {
                            String loop = "PERFORM " + test + "\nVARYING A# " + a.replace("@", "A#") + "\nAFTER B# "
                                    + b.replace("@", "B#") + "\nAFTER C# " + c.replace("@", "C#")
                                    + (d.isEmpty() ? "" : "\nAFTER D# " + d.replace("@", "D#"));
                            checks.add(new Check(loop + "\nADD 1 TO N# IF N# > 40 EXIT PERFORM END-IF\n"
                                    + "DISPLAY A# B# C# D# \",\" NO ADVANCING\nEND-PERFORM.",
                                    List.of(COUNTER, "01 A# PIC 9 VALUE 7", "01 B# PIC 9 VALUE 6",
                                            "01 C# PIC 9 VALUE 5", "01 D# PIC 9 VALUE 4")));
                        }
                    }
                }
            }
        }
        return checks;
    }

    // Jumps

    private static List<Check> depending() {
        List<Value> numbers = new ArrayList<>(counts());
        numbers.addAll(values("9V9", "0.9", "1.0", "1.9", "2.5", "\"1 \"", "\" 1\"", "\"A1\"", "\"2}\""));
        numbers.addAll(values("S9V99", "-1.99", "-0.50", "1.01", "3.99", "\"10p\"", "\"  2\""));
        numbers.addAll(values("SV9", "-0.9", "0.9"));
        numbers.addAll(values("S9(18)V9(4)", "2.9999", "-4294967295.0001", "4294967298.5"));
        numbers.addAll(values("9(30)V9(8)", "1.99999999", "18446744073709551617.5"));
        List<Check> checks = new ArrayList<>();
        for (Value number : numbers) {
            for (String targets : List.of("F#", "F# G# H#")) {
                checks.add(new Check(
                        "GO TO " + targets + " DEPENDING ON A#\nDISPLAY \"0\" NO ADVANCING GO TO E#.\n"
                                + "@F#.\nDISPLAY \"1\" NO ADVANCING GO TO E#.\n"
                                + "@G#.\nDISPLAY \"2\" NO ADVANCING GO TO E#.\n"
                                + "@H#.\nDISPLAY \"3\" NO ADVANCING.\n@E#.\nCONTINUE.",
                        List.of(number.entry("A"))));
            }
        }
        return checks;
    }

    /**
     * Every kind of statement at the end of a WHEN, also inside of another one. Behind some of them the run stays in
     * the EVALUATE.
     */
    private static List<Check> endsOfWhen() {
        String jump = "GO TO Q# DEPENDING ON B#";
        List<String> statements = List.of("EXIT", jump, "GO TO Q#", "EXIT PARAGRAPH", "EXIT SECTION", "CONTINUE",
                "DISPLAY \"x\" NO ADVANCING", "MOVE 2 TO A#", "ADD 1 TO A#", "PERFORM Q#",
                "IF A# = 1 EXIT END-IF", "IF A# = 2 CONTINUE ELSE " + jump + " END-IF",
                "PERFORM EXIT END-PERFORM", "PERFORM 2 TIMES " + jump + " END-PERFORM",
                "ADD 9 TO A# SIZE ERROR EXIT END-ADD", "ADD 9 TO A# SIZE ERROR " + jump + " END-ADD",
                "EVALUATE A# WHEN 1 EXIT END-EVALUATE",
                "EVALUATE A# WHEN 1 EXIT\nWHEN OTHER DISPLAY \"i\" NO ADVANCING END-EVALUATE",
                "EVALUATE A# WHEN 1 " + jump + "\nWHEN OTHER DISPLAY \"i\" NO ADVANCING END-EVALUATE");
        List<String> behind = List.of("", "EXIT", "CONTINUE", "EXIT CONTINUE", "DISPLAY \"y\" NO ADVANCING EXIT", jump);
        String other = "WHEN OTHER DISPLAY \"o\" NO ADVANCING";
        List<String> whens = List.of("", other, "WHEN 1 DISPLAY \"1\" NO ADVANCING",
                "WHEN 1 DISPLAY \"1\" NO ADVANCING\n" + other, "WHEN 2 DISPLAY \"2\" NO ADVANCING\n" + other,
                "WHEN 2 WHEN 1 DISPLAY \"3\" NO ADVANCING EXIT\nWHEN ANY DISPLAY \"4\" NO ADVANCING\n" + other);
        List<Check> checks = new ArrayList<>();
        for (String statement : statements) {
            for (String next : behind) {
                for (String when : whens) {
                    for (int target = 0; target <= 1; target++) {
                        checks.add(new Check(
                                "EVALUATE A#\nWHEN 1\n" + statement + "\n" + next + "\n" + when + "\nEND-EVALUATE\n"
                                        + "DISPLAY \"e\" NO ADVANCING GO TO E#.\n"
                                        + "@Q#.\nDISPLAY \"q\" NO ADVANCING.\n@E#.\nCONTINUE.",
                                List.of("01 A# PIC 9 VALUE 1", "01 B# PIC 9 VALUE " + target)));
                    }
                }
            }
        }
        return checks;
    }

    /**
     * Four paragraphs in a row, with something in one of them that happens when it runs for the first time. The fifth
     * stops what runs past the fourth.
     */
    private static Check paragraphs(String start, int special, String statement) {
        StringBuilder text = new StringBuilder(start + "\nDISPLAY \"M\" NO ADVANCING GO TO E#.\n");
        for (int i = 1; i <= 4; i++) {
            text.append("@P").append(i).append("-#.\nDISPLAY \"").append(i).append("\" NO ADVANCING\n");
            if (i == special) {
                text.append("ADD 1 TO N#\nIF N# = 1 ").append(statement).append(" END-IF\n");
            }
            text.append("DISPLAY \"").append((char) ('a' + i - 1)).append("\" NO ADVANCING.\n");
        }
        return new Check(text + "@E#.\nDISPLAY \"E\" NO ADVANCING.", List.of(COUNTER));
    }

    private static List<String> ranges() {
        List<String> ranges = new ArrayList<>();
        for (int first = 1; first <= 4; first++) {
            for (int last = 1; last <= 4; last++) {
                ranges.add("P" + first + "-# THRU P" + last + "-#");
            }
        }
        return ranges;
    }

    /** Every range from inside of every other one. */
    private static List<Check> performInRanges() {
        List<Check> checks = new ArrayList<>();
        for (String outer : ranges()) {
            for (String inner : ranges()) {
                for (int special = 1; special <= 4; special++) {
                    checks.add(paragraphs("PERFORM " + outer, special, "PERFORM " + inner));
                }
            }
        }
        return checks;
    }

    /** Every jump out of, inside of and into every range, and then the same or another range once more. */
    private static List<Check> goToInRanges() {
        List<Check> checks = new ArrayList<>();
        for (String range : ranges()) {
            for (int target = 1; target <= 4; target++) {
                for (int special = 1; special <= 4; special++) {
                    for (String start : List.of(
                            "PERFORM " + range,
                            "PERFORM " + range + " 3 TIMES",
                            "PERFORM " + range + "\nPERFORM P2-# THRU P3-#",
                            "PERFORM 2 TIMES PERFORM " + range + "\nDISPLAY \"+\" NO ADVANCING END-PERFORM")) {
                        checks.add(paragraphs(start, special, "GO TO P" + target + "-#"));
                    }
                }
            }
        }
        return checks;
    }

    /** Every way to leave, in every loop inside of every other one, in the first and in the second pass. */
    private static List<Check> exits() {
        List<String> loops = List.of("", "2 TIMES", "UNTIL @ > 2", "TEST AFTER UNTIL @ > 2",
                "VARYING @ FROM 1 BY 1 UNTIL @ > 2", "TEST AFTER VARYING @ FROM 1 BY 1 UNTIL @ > 2",
                "VARYING @ FROM 1 BY 1 UNTIL @ > 2\nAFTER C# FROM 1 BY 1 UNTIL C# > 2");
        List<String> exits = List.of("EXIT PERFORM", "EXIT PERFORM CYCLE", "EXIT PARAGRAPH", "EXIT SECTION",
                "GO TO Q#");
        List<Check> checks = new ArrayList<>();
        for (String outer : loops) {
            for (String other : loops) {
                String inner = other.replace("@", "B#").replace("C#", "D#");
                for (String exit : exits) {
                    for (int pass = 1; pass <= 2; pass++) {
                        String leaves = "ADD 1 TO N# IF N# = " + pass + " " + exit + " END-IF\n";
                        checks.add(nested(outer.replace("@", "A#"), inner, leaves, ""));
                        checks.add(nested(outer.replace("@", "A#"), inner, "", leaves));
                    }
                }
            }
        }
        return checks;
    }

    /** One loop inside of another one, in a section that runs twice. Every pass of UNTIL comes closer to its end. */
    private static Check nested(String outer, String inner, String inside, String behind) {
        return new Check(
                "PERFORM S#. DISPLAY \"M\" NO ADVANCING.\nPERFORM S#. GO TO E#.\n@S# SECTION.\n@P#.\n"
                        + "PERFORM " + outer + "\nADD 1 TO A# DISPLAY \"(\" A# C# NO ADVANCING\n"
                        + "PERFORM " + inner + "\nADD 1 TO B#\n" + inside + "DISPLAY B# D# NO ADVANCING\nEND-PERFORM\n"
                        + behind + "DISPLAY \")\" NO ADVANCING\nEND-PERFORM\nDISPLAY \"P\" NO ADVANCING.\n"
                        + "@Q#.\nDISPLAY \"Q\" NO ADVANCING.\n@E# SECTION.\nCONTINUE.",
                List.of(COUNTER, "01 A# PIC 9 VALUE 0", "01 B# PIC 9 VALUE 0", "01 C# PIC 9 VALUE 0",
                        "01 D# PIC 9 VALUE 0"));
    }

    private static List<Check> mostOpen() {
        return List.of(new Check(
                "PERFORM P#. GO TO E#.\n@P#.\nADD 1 TO D#\nIF D# < " + MOST_OPEN + " PERFORM P# END-IF\n"
                        + "IF D# > 250 DISPLAY D# \",\" NO ADVANCING END-IF\nSUBTRACT 1 FROM D#.\n@E#.\nCONTINUE.",
                List.of("01 D# PIC 9(3) VALUE 0")));
    }

    // Both sides

    private static void requireSameResults(Oracle oracle, List<Check> checks) throws Exception {
        List<List<Check>> programs = new ArrayList<>();
        for (int from = 0; from < checks.size(); from += CHECKS_PER_PROGRAM) {
            List<Check> part = new ArrayList<>();
            for (int i = from; i < Math.min(checks.size(), from + CHECKS_PER_PROGRAM); i++) {
                part.add(checks.get(i).numbered(i - from));
            }
            programs.add(part);
        }
        List<BatchResult> references =
                oracle.compileAndRunAll(programs.stream().map(part -> source(part, true)).toList());
        List<String> differences = new ArrayList<>();
        for (int i = 0; i < programs.size(); i++) {
            BatchResult reference = references.get(i);
            ProgramResult expected = reference.run().orElseGet(() -> fail(reference.compilerMessages()));
            assertEquals(List.of(), reference.cCompilerWarnings());
            assertEquals(0, expected.exitCode());
            differences.addAll(differences(programs.get(i), expected.stdout(), ours(programs.get(i))));
        }
        if (!differences.isEmpty()) {
            fail(differences.size() + " of " + checks.size() + " checks differ. The first ones:\n"
                    + String.join("\n", differences.subList(0, Math.min(10, differences.size()))));
        }
    }

    /** The output of cobol-parity, followed by the bytes of every item. */
    private static byte[] ours(List<Check> checks) throws Exception {
        Program program = Frontend.compile(source(checks, false));
        ByteArrayOutputStream ours = new ByteArrayOutputStream();
        ours.write(Interpreter.observe(program, ours, RunObserver.NONE, MOST_STEPS).workingStorage());
        return ours.toByteArray();
    }

    private static List<String> differences(List<Check> checks, byte[] expected, byte[] actual) {
        List<String> reference = results(checks, expected);
        List<String> ours = results(checks, actual);
        List<String> differences = new ArrayList<>();
        if (expected.length != actual.length) {
            differences.add("GnuCOBOL wrote " + expected.length + " bytes and cobol-parity " + actual.length);
        }
        for (int i = 0; i < checks.size(); i++) {
            if (!reference.get(i).equals(ours.get(i))) {
                differences.add(checks.get(i).statements().lines().collect(Collectors.joining(" "))
                        + " with " + checks.get(i).entries() + ": GnuCOBOL " + reference.get(i) + ", cobol-parity "
                        + ours.get(i));
            }
        }
        return differences;
    }

    /** An output is one line for each check, and then the items of one check after the other. */
    private static List<String> results(List<Check> checks, byte[] output) {
        String text = new String(output, StandardCharsets.ISO_8859_1);
        String[] lines = Arrays.copyOf(text.split("\n", checks.size() + 1), checks.size() + 1);
        String storage = lines[checks.size()] == null ? "" : lines[checks.size()];
        List<String> results = new ArrayList<>();
        int offset = 0;
        for (int i = 0; i < checks.size(); i++) {
            int end = offset;
            for (String entry : checks.get(i).entries()) {
                end += entry.startsWith("01 ") ? length(entry) : 0;
            }
            results.add(lines[i] + " and ["
                    + storage.substring(Math.min(offset, storage.length()), Math.min(end, storage.length())) + "]");
            offset = end;
        }
        return results;
    }

    private static int length(String entry) {
        return Frontend.compile(program(described(entry), "STOP RUN.\n")).workingStorage().getFirst().type().length();
    }

    /** A long value needs a line of its own. */
    private static String described(String entry) {
        return entry.replace(" VALUE ", "\n    VALUE\n") + ".\n";
    }

    /**
     * A program with all the checks. Each one gets a section behind it that ends the line. GnuCOBOL's program also
     * shows the bytes of every item at the end. The REDEFINES for that stands behind the condition names of the item.
     */
    private static byte[] source(List<Check> checks, boolean showsStorage) {
        StringBuilder data = new StringBuilder();
        StringBuilder statements = new StringBuilder();
        StringBuilder storage = new StringBuilder();
        for (int i = 0; i < checks.size(); i++) {
            String redefinition = "";
            for (String entry : checks.get(i).entries()) {
                if (showsStorage && entry.startsWith("01 ")) {
                    data.append(redefinition);
                    String item = entry.split(" ")[1];
                    redefinition = "01 S-" + item + " REDEFINES " + item + " PIC X(" + length(entry) + ").\n";
                    storage.append("DISPLAY S-").append(item).append(" NO ADVANCING.\n");
                }
                data.append(described(entry));
            }
            data.append(redefinition);
            statements.append(checks.get(i).statements()).append("\n@L-").append(i).append(" SECTION.\n")
                    .append("DISPLAY \" \".\n");
        }
        return program(data.toString(), statements.toString() + storage);
    }

    private static byte[] program(String data, String statements) {
        String procedures = statements.lines()
                .map(line -> line.startsWith("@") ? line.substring(1).indent(7) : line.indent(11))
                .collect(Collectors.joining());
        String source = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. EDGES.\n"
                + "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n"
                + data.indent(7)
                + "       PROCEDURE DIVISION.\n"
                + procedures;
        source.lines().filter(line -> line.length() > 72).findFirst().ifPresent(line -> {
            throw new IllegalArgumentException("a line of the program is too long: " + line);
        });
        return source.getBytes(StandardCharsets.ISO_8859_1);
    }
}
