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
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

/**
 * Conditions at their edges: the smallest and largest values, empty and full fields, bytes that are no digits, and
 * literals that are too long. Every kind of value meets every other, on both sides.
 *
 * <p>The generator finds combinations nobody thought of. This test is about the ones that somebody did think of, so
 * that none of them depends on chance.
 */
@Tag("oracle")
class ConditionEdgeCasesTest {
    private static final int CHECKS_PER_PROGRAM = 250;

    /**
     * Something that writes one character. Each check has items of its own, because reading an item can change it.
     *
     * @param statement the statement, with # where the number of the check belongs
     * @param entries its data descriptions, in the same way
     */
    private record Check(String statement, List<String> entries) {
        Check numbered(int number) {
            String n = Integer.toString(number);
            return new Check(statement.replace("#", n), entries.stream().map(entry -> entry.replace("#", n)).toList());
        }
    }

    /** An operand: the name of an item with its description, or a literal, for which there is no description. */
    private record Side(String text, List<String> entries) {
        static Side item(String name, String picture, String value) {
            return new Side(name + "#", List.of("01 " + name + "# PIC " + picture + " VALUE " + value));
        }

        static Side literal(String text) {
            return new Side(text, List.of());
        }
    }

    private static final List<String> OPERATORS = List.of("<", "=");

    /** Numbers of every size and scale: the smallest, the largest, and some in between. */
    private static final List<List<String>> NUMBERS = List.of(
            List.of("9", "0", "9"),
            List.of("9(3)", "0", "5", "999"),
            List.of("S9(3)", "-999", "-0", "+5"),
            List.of("9V9", "0.1", "9.9"),
            List.of("S9(3)V99", "-999.99", "-0.01", "5.00"),
            List.of("SV99", "-.99", ".05"),
            List.of("9(18)", "5", "999999999999999999"),
            List.of("S9(18)", "-999999999999999999"),
            List.of("9(19)", "5", "9999999999999999999"),
            List.of("S9(10)V9(9)", "-9999999999.999999999", "5"),
            List.of("9(20)", "5", "99999999999999999999"),
            List.of("S9(30)V9(8)", "-5", "999999999999999999999999999999.99999999"));

    /** Behind an item, this number is not in the subset. */
    private static final String SMALLEST_LONG = "-9223372036854775808";

    /** Around the largest numbers of 32 and 64 bits. GnuCOBOL compares some of them in one way and some in another. */
    private static final List<List<String>> LONG_NUMBERS = List.of(
            List.of("9(10)", "2147483647", "2147483648", "4294967295", "4294967296"),
            List.of("S9(10)", "-2147483648", "-2147483649"),
            List.of("S9(18)", "999999999999999999", "-999999999999999999"),
            List.of("9(19)", "1000000000000000000", "9223372036854775807", "9223372036854775808"),
            List.of("S9(19)", "-9223372036854775807", SMALLEST_LONG, "-9223372036854775809"),
            List.of("9(20)", "18446744073709551615", "18446744073709551616"),
            List.of("S9(19)V9", "-9223372036854775807.9", "-9223372036854775808.1"));

    private static final List<String> NUMERIC_LITERALS = List.of(
            "0", "-0", "0.0", "5", "+5", "005", "5.00", "999", "1000", "-999", "-1000", "0999", "9.9", "999.9", ".05",
            "-.009", "99999999999999999999");

    /** Texts for a field of three characters that are no number, or not one of three digits. */
    private static final List<String> BAD_DIGITS =
            List.of("   ", "  5", "5  ", "12 ", "1A3", "12A", "12}", "-12", "1.2", "~~~", "12p", "00p");

    private static final List<String> TEXTS =
            List.of(" ", "A", "AB", "AB ", "ABC", "ABCD", " AB", "a", "~", "5", "005", "5  ", "-5", "-99", "999", "0");

    @TestFactory
    List<DynamicTest> conditionsMatchGnuCobol() {
        Oracle oracle = Oracle.open();
        return Stream.of(
                        group("operators", operators()),
                        group("numbers with numbers", pairs(numbers("A"), numbers("B"))),
                        group("numbers with texts", bothWays(numbers("A"), texts("X"))),
                        group("texts with texts", pairs(texts("X"), texts("Y"))),
                        group("items with numeric literals", bothWays(items(), literals(NUMERIC_LITERALS))),
                        group("numbers of 32 and 64 bits", longNumbers()),
                        group("items with texts as literals", bothWays(items(), literals(quoted(TEXTS)))),
                        group("items with SPACE and ZERO", bothWays(items(), literals(List.of("SPACE", "ZERO")))),
                        group("parentheses around one side or both", parentheses()),
                        group("bad digits with bad digits", pairs(badDigits("A"), badDigits("B"))),
                        group("bad digits with numbers", bothWays(badDigits("A"), numbers("B"))),
                        group("bad digits with literals", bothWays(badDigits("A"), literals(NUMERIC_LITERALS))),
                        group("every character as a digit", everyCharacterAsADigit()),
                        group("class conditions", classConditions()),
                        group("sign conditions", signConditions()),
                        group("expressions", expressions()),
                        group("division by zero", divisionsByZero()),
                        group("conditions of several parts", severalParts()),
                        group("parts that are not looked at", partsNotLookedAt()),
                        group("condition names", conditionNames()),
                        group("SET", set()),
                        group("EVALUATE with one subject", evaluateValue()),
                        group("EVALUATE of every other form", evaluateForms()))
                .map(g -> dynamicTest(g.name(), () -> requireSameResults(oracle, g.checks())))
                .toList();
    }

    private record Group(String name, List<Check> checks) {}

    private static Group group(String name, List<Check> checks) {
        return new Group(name, checks);
    }

    // The operands

    private static List<Side> numbers(String name) {
        return numbers(name, NUMBERS);
    }

    private static List<Side> numbers(String name, List<List<String>> numbers) {
        List<Side> sides = new ArrayList<>();
        for (List<String> number : numbers) {
            for (String value : number.subList(1, number.size())) {
                sides.add(Side.item(name, number.getFirst(), value));
            }
        }
        return sides;
    }

    private static List<Side> texts(String name) {
        List<Side> sides = new ArrayList<>();
        for (String text : TEXTS) {
            sides.add(Side.item(name, "X(" + text.length() + ")", quoted(text)));
            if (text.length() < 3) {
                sides.add(Side.item(name, "X(3)", quoted(text)));
            }
        }
        return sides;
    }

    private static List<Side> items() {
        List<Side> sides = new ArrayList<>(numbers("A"));
        sides.addAll(texts("A"));
        return sides;
    }

    private static List<Side> badDigits(String name) {
        List<Side> sides = new ArrayList<>();
        for (String picture : List.of("9(3)", "S9(3)", "9V99", "S9(2)V9")) {
            for (String text : BAD_DIGITS) {
                sides.add(Side.item(name, picture, quoted(text)));
            }
        }
        return sides;
    }

    private static List<Side> literals(List<String> literals) {
        return literals.stream().map(Side::literal).toList();
    }

    private static List<String> quoted(List<String> texts) {
        return texts.stream().map(ConditionEdgeCasesTest::quoted).toList();
    }

    private static String quoted(String text) {
        return "\"" + text + "\"";
    }

    // The checks

    private static List<Check> pairs(List<Side> left, List<Side> right) {
        List<Check> checks = new ArrayList<>();
        for (Side a : left) {
            for (Side b : right) {
                for (String operator : OPERATORS) {
                    checks.add(compared(a, operator, b));
                }
            }
        }
        return checks;
    }

    private static List<Check> bothWays(List<Side> some, List<Side> others) {
        List<Check> checks = pairs(some, others);
        checks.addAll(pairs(others, some));
        return checks;
    }

    private static Check compared(Side left, String operator, Side right) {
        List<String> entries = new ArrayList<>(left.entries());
        entries.addAll(right.entries());
        return condition(left.text() + " " + operator + " " + right.text(), entries);
    }

    private static Check condition(String condition, List<String> entries) {
        return new Check("IF " + condition + "\n    DISPLAY \"T\" NO ADVANCING\nELSE\n    DISPLAY \"F\" NO ADVANCING.",
                entries);
    }

    private static List<String> numbersFrom(String... values) {
        List<String> entries = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            entries.add("01 " + (char) ('A' + i) + "# PIC S9(3) VALUE " + values[i]);
        }
        return entries;
    }

    /** What the compiler settles depends on them. So these are the literals that it can settle something for. */
    private static List<Check> parentheses() {
        List<Side> items = new ArrayList<>(numbers("A"));
        items.addAll(badDigits("A"));
        List<Check> checks = new ArrayList<>();
        for (String literal : List.of("5", "-1000", "1000", "5.55", "9223372036854775807",
                "9223372036854775808", "-18446744073709551616", "\"005\"", "\"1000\"", "\"5.5\"")) {
            for (Side item : items) {
                for (String operator : OPERATORS) {
                    for (String form : List.of("(A#) ? L", "A# ? (L)", "(A#) ? (L)", "L ? (A#)", "(L) ? A#")) {
                        checks.add(condition(form.replace("?", operator).replace("L", literal), item.entries()));
                    }
                }
                for (String form :
                        List.of("(A#) WHEN L", "(A#) WHEN NOT (L)", "A# WHEN (L) THRU 5", "(A#) WHEN 5 THRU (L)")) {
                    checks.add(new Check("EVALUATE " + form.replace("L", literal).replace(" WHEN", "\n    WHEN")
                            + "\n    DISPLAY \"1\" NO ADVANCING\n    WHEN OTHER DISPLAY \"0\" NO ADVANCING\n"
                            + "END-EVALUATE.", item.entries()));
                }
            }
        }
        return checks;
    }

    private static List<Check> longNumbers() {
        List<Side> items = numbers("A", LONG_NUMBERS);
        List<Check> checks = pairs(items, numbers("B", LONG_NUMBERS));
        for (List<String> literals : LONG_NUMBERS) {
            for (String literal : literals.subList(1, literals.size())) {
                List<String> forms = new ArrayList<>(List.of("L ? A#", "A# * 1 ? L", "L ? A# + 0"));
                if (!literal.equals(SMALLEST_LONG)) {
                    forms.addAll(List.of("A# ? L", "(A#) ? L"));
                }
                for (Side item : items) {
                    for (String operator : OPERATORS) {
                        for (String form : forms) {
                            checks.add(condition(
                                    form.replace("?", operator).replace("L", literal), item.entries()));
                        }
                    }
                    checks.add(new Check("EVALUATE A#\n    WHEN " + literal + " THRU 5\n    DISPLAY \"1\" NO ADVANCING"
                            + "\n    WHEN OTHER DISPLAY \"0\" NO ADVANCING\nEND-EVALUATE.", item.entries()));
                }
            }
        }
        return checks;
    }

    private static List<Check> operators() {
        List<Check> checks = new ArrayList<>();
        List<String> operators = List.of("=", "<>", "<", "<=", ">", ">=", "EQUAL", "EQUALS TO", "LESS THAN", "GREATER",
                "LESS THAN OR EQUAL TO", "GREATER OR EQUALS", "< OR =", "> OR EQUAL TO");
        for (String operator : operators) {
            for (String not : operator.contains(" OR ") && operator.length() < 15 ? List.of("") : List.of("", "NOT ")) {
                for (String b : List.of("4", "5", "6")) {
                    checks.add(condition("A# " + not + operator + " B#", numbersFrom("5", b)));
                    checks.add(condition("A# IS " + not + operator + " " + b, numbersFrom("5")));
                }
            }
        }
        return checks;
    }

    /** Each character that a program can hold, as the first and as the last digit. */
    private static List<Check> everyCharacterAsADigit() {
        List<Check> checks = new ArrayList<>();
        for (char c = ' '; c <= '~'; c++) {
            if (c == '"') {
                continue;
            }
            for (String text : List.of(c + "3", "3" + c)) {
                for (String picture : List.of("9(2)", "S9(2)", "S9V9")) {
                    List<String> entries = List.of("01 A# PIC " + picture + " VALUE " + quoted(text),
                            "01 B# PIC S9(3) VALUE 30");
                    for (String condition : List.of("A# < B#", "B# < A#", "A# < 30", "A# IS POSITIVE", "A# + 0 < B#")) {
                        checks.add(condition(condition, entries));
                    }
                }
            }
        }
        return checks;
    }

    private static List<Check> classConditions() {
        List<Check> checks = new ArrayList<>();
        List<String> classes = List.of("NUMERIC", "ALPHABETIC", "ALPHABETIC-LOWER", "ALPHABETIC-UPPER");
        for (String picture : List.of("X(2)", "9(2)", "S9(2)", "S9V9")) {
            for (char c = ' '; c <= '~'; c++) {
                if (c == '"') {
                    continue;
                }
                // Beside a digit and a letter, so that each class can be true.
                for (String text : List.of(c + "3", "3" + c, c + "b", "B" + c)) {
                    for (String name : classes) {
                        boolean decides = name.equals("NUMERIC") == text.contains("3");
                        if (decides) {
                            List<String> entries = List.of("01 A# PIC " + picture + " VALUE " + quoted(text));
                            checks.add(condition("A# " + name, entries));
                        }
                    }
                }
            }
        }
        for (Side number : numbers("A")) {
            checks.add(condition("A# NUMERIC", number.entries()));
            checks.add(condition("A# IS NOT NUMERIC", number.entries()));
            checks.add(condition("A# ALPHABETIC", number.entries()));
        }
        return checks;
    }

    private static List<Check> signConditions() {
        List<Check> checks = new ArrayList<>();
        List<Side> sides = new ArrayList<>(items());
        sides.addAll(badDigits("A"));
        for (Side side : sides) {
            for (String sign : List.of("POSITIVE", "NEGATIVE", "ZERO")) {
                checks.add(condition("A# IS " + sign, side.entries()));
                checks.add(condition("A# NOT " + sign, side.entries()));
            }
        }
        return checks;
    }

    private static List<Check> expressions() {
        List<Check> checks = new ArrayList<>();
        List<Side> sides = new ArrayList<>(numbers("A"));
        sides.addAll(badDigits("A"));
        for (Side side : sides) {
            for (String other : List.of("5", "-999.99", "0")) {
                List<String> entries = new ArrayList<>(side.entries());
                entries.add("01 B# PIC S9(3)V99 VALUE " + other);
                for (String condition :
                        List.of("A# + B# < 5", "A# - B# = 0", "B# < A# * 1", "- A# < B#", "A# / 3 < B#")) {
                    checks.add(condition(condition, entries));
                }
            }
        }
        return checks;
    }

    private static List<Check> divisionsByZero() {
        List<String> comparisons = List.of("A# / Z# ? B#", "B# ? A# / Z#", "A# / Z# ? B# / Z#",
                "A# / Z# + 1 ? B# / Z#", "1 - A# / Z# ? B#", "A# / Z# * 2 ? B# / Z# * 2", "- (A# / Z#) ? B#",
                "A# / Z# / Z# ? B# / Z#");
        List<Check> checks = new ArrayList<>();
        List<String> dividends = List.of("5", "-5", "0", "1.5", "15");
        for (String a : dividends) {
            for (String b : dividends) {
                List<String> entries = List.of("01 A# PIC S9(3)V9 VALUE " + a,
                        "01 B# PIC S9(4) VALUE " + b.replace(".", ""), "01 Z# PIC 9 VALUE 0");
                for (String operator : OPERATORS) {
                    for (String comparison : comparisons) {
                        checks.add(condition(comparison.replace("?", operator), entries));
                    }
                }
            }
        }
        return checks;
    }

    /** Every form of a condition with parts left out, with all values of its items. */
    private static List<Check> severalParts() {
        List<String> conditions = List.of(
                "A = 1 AND B = 2 OR C = 1", "A = 1 OR B = 2 AND C = 1", "(A = 1 OR B = 2) AND C = 1",
                "NOT A = 1 AND B = 2", "NOT (A = 1 AND B = 2)", "A = 1 AND NOT (B = 2 OR C = 1)", "NOT NOT A = 1",
                "A = B OR C", "A = B AND C", "A > B OR C", "A < B AND < C", "A > B OR = C", "A NOT = B OR C",
                "A NOT = B AND C", "NOT A = B OR C", "A = B OR NOT C", "A = B AND NOT C", "A = B AND NOT > C",
                "A NOT > B AND NOT C", "A = B OR C = 1 OR 2", "A = B OR C AND 2", "A = (B OR C)", "A = (B AND C)",
                "A NOT = (B OR C)", "A = B OR (C AND 2)", "(A = B OR C) AND 2", "A = (B = C)", "A = (B OR C = 1)",
                "A = B OR (C AND A > B)", "A = B OR (C > B AND A) OR C", "A + 1 = B OR C", "A = B + 1 OR C - 1",
                "A = B OR C IS POSITIVE OR 2", "B = 1 AND A IS ZERO", "A IS NOT ZERO AND B = 1", "A = ZERO OR B",
                "A NUMERIC AND B = 1 OR 2", "N OR A = 1 OR 2", "A = 1 AND NOT N", "A = (N)", "A = NOT N",
                "NOT N AND C = 1", "A = B OR N OR C", "(N OR A = B) AND C = 1", "1 = A OR B", "A = 2 OR < B");
        List<Check> checks = new ArrayList<>();
        for (String condition : conditions) {
            String numbered = condition.replaceAll("\\b([ABCN])\\b", "$1#");
            for (int i = 0; i < 27; i++) {
                List<String> entries = numbersFrom("" + i / 9, "" + i / 3 % 3, "" + i % 3);
                entries.add("88 N# VALUE 1 THRU 2");
                checks.add(condition(numbered, entries));
            }
        }
        return checks;
    }

    /** Reading A changes its last byte, so the bytes at the end tell whether the second part was looked at. */
    private static List<Check> partsNotLookedAt() {
        List<Check> checks = new ArrayList<>();
        List<String> seconds = List.of("B# < A#", "A# < 5.5", "A# = 5.5", "A# < 1000", "A# + 1 > B#", "A# NUMERIC");
        for (String first : List.of("B# = 1", "B# = 2", "NOT B# = 1")) {
            for (String joined : List.of(" AND ", " OR ")) {
                for (String second : seconds) {
                    List<String> entries = List.of("01 A# PIC S9(3) VALUE \"12A\"", "01 B# PIC S9(3) VALUE 1");
                    checks.add(condition(first + joined + second, entries));
                    checks.add(condition(second + joined + first, entries));
                }
            }
        }
        return checks;
    }

    private static List<Check> conditionNames() {
        List<Check> checks = new ArrayList<>();
        List<String> values = List.of("5", "-5", "0 5 999", "1 THRU 5", "5 THRU 1", "-0", "999", "1000", "-1000",
                "5 THRU 1000", "-1000 THRU 5", "5.0", "4.9 THRU 5.1", "ZERO", "ZERO THRU 5", "SPACE THRU 5", "\"005\"",
                "\"5\"", "\"1000\"", "\"A\"", "\" \" THRU \"~\"");
        for (String value : values) {
            for (Side side : items()) {
                List<String> entries = new ArrayList<>(side.entries());
                entries.add("88 N# VALUES " + value);
                checks.add(condition("N#", entries));
                checks.add(condition("NOT N#", entries));
            }
        }
        return checks;
    }

    private static List<Check> set() {
        List<Check> checks = new ArrayList<>();
        List<String> values = List.of("5", "-5", "0", "-0", "999", "1000", "-1234", "5.0", "4.99", ".05", "ZERO",
                "\"5\"", "\"005\"", "\"1234\"", "\"A\"", "\"1A\"", "\"-5\"", "\" \"", "\"4.9\"");
        for (String picture : List.of("9", "9(3)", "S9(3)", "9V9", "S9(3)V99", "SV99", "X", "X(3)", "X(5)")) {
            for (String value : values) {
                if (picture.startsWith("X") && value.matches("[0-9]*\\.[0-9]+")) {
                    continue; // GnuCOBOL does not compile this MOVE.
                }
                for (String truth : List.of("TRUE", "FALSE")) {
                    List<String> entries = List.of("01 A# PIC " + picture + " VALUE ZERO",
                            "88 N# VALUE " + (truth.equals("TRUE") ? value : "7 FALSE " + value),
                            "88 M# VALUE " + value);
                    String afterwards = condition("M#", List.of()).statement();
                    checks.add(new Check("SET N# TO " + truth + ".\n" + afterwards, entries));
                }
            }
        }
        for (String value : List.of("1 2", "1 THRU 5", "5 THRU 1 3", "\"7\" 8", "ZERO 1")) {
            checks.add(new Check("SET N# TO TRUE.\n" + condition("N#", List.of()).statement(),
                    List.of("01 A# PIC 9(3) VALUE 999", "88 N# VALUES " + value)));
        }
        return checks;
    }

    private static List<Check> evaluateValue() {
        List<String> objects = List.of("5", "NOT 5", "-5", "NOT -5", "1 THRU 5", "NOT 1 THRU 5", "5 THRU 1",
                "-1000 THRU 5", "5 THRU 1000", "NOT 5 THRU 1000", "4.99 THRU 5.01", "ZERO", "NOT ZERO", "ZERO THRU 5",
                "SPACE", "NOT SPACE", "SPACE THRU \"~\"", "\"005\"", "NOT \"005\"", "\"005\" THRU \"5\"", "B#",
                "NOT B#", "B# THRU 999", "1 THRU B#", "X#", "X# THRU \"5\"", "ANY");
        List<Side> subjects = new ArrayList<>(items());
        subjects.addAll(badDigits("A"));
        List<Check> checks = new ArrayList<>();
        for (Side subject : subjects) {
            for (String object : objects) {
                List<String> entries = new ArrayList<>(subject.entries());
                entries.add("01 B# PIC S9(3) VALUE 5");
                entries.add("01 X# PIC X(3) VALUE \"005\"");
                checks.add(new Check("EVALUATE A#\n    WHEN " + object + "\n    DISPLAY \"1\" NO ADVANCING\n"
                        + "    WHEN OTHER DISPLAY \"0\" NO ADVANCING\nEND-EVALUATE.", entries));
            }
        }
        return checks;
    }

    /** Statements of every form, with all values of their items. The number in braces is what a branch displays. */
    private static List<Check> evaluateForms() {
        List<String> forms = List.of(
                "A WHEN 0 {1} WHEN 1 {2} WHEN 1 {3} WHEN OTHER {4}",
                "A WHEN 0 WHEN 1 {1} WHEN 2 {2} WHEN OTHER {4}",
                "A WHEN 2 {1} WHEN B {2} WHEN C {3} WHEN ANY {4}",
                "A ALSO B WHEN 1 ALSO 1 {1} WHEN ANY ALSO 2 {2} WHEN 0 ALSO ANY {3} WHEN OTHER {4}",
                "A ALSO B WHEN 1 ALSO 1 WHEN 2 ALSO NOT 0 {1} WHEN NOT 0 ALSO 0 THRU 1 {2} WHEN OTHER {4}",
                "A ALSO B ALSO C WHEN B ALSO C ALSO A {1} WHEN ANY ALSO ANY ALSO 2 {2} WHEN OTHER {4}",
                "TRUE WHEN A = 1 {1} WHEN A > B {2} WHEN N OR C = 0 {3} WHEN OTHER {4}",
                "FALSE WHEN A = 1 OR 2 {1} WHEN NOT A > B {2} WHEN N {3} WHEN OTHER {4}",
                "TRUE WHEN FALSE {1} WHEN TRUE {2}",
                "FALSE WHEN TRUE {1} WHEN FALSE {2}",
                "TRUE ALSO A WHEN B = 1 ALSO 1 {1} WHEN N ALSO 2 {2} WHEN ANY ALSO ANY {3}",
                "TRUE ALSO FALSE WHEN A = B ALSO B = C {1} WHEN FALSE ALSO ANY {2} WHEN TRUE ALSO N {3} WHEN OTHER {4}",
                "A = B WHEN TRUE {1} WHEN FALSE {2}",
                "A = 1 OR 2 WHEN FALSE {1} WHEN ANY {2}",
                "N WHEN FALSE {1} WHEN TRUE {2}",
                "NOT N ALSO A > 1 WHEN TRUE ALSO TRUE {1} WHEN FALSE ALSO FALSE {2} WHEN OTHER {4}",
                "A + B WHEN 1 {1} WHEN C {2} WHEN C + 1 {3} WHEN OTHER {4}",
                "A WHEN B + C {1} WHEN B - C THRU B {2} WHEN NOT (B * C) {3} WHEN OTHER {4}",
                "1 WHEN A {1} WHEN B {2} WHEN OTHER {4}",
                "A WHEN 1 EVALUATE B WHEN 1 {1} WHEN OTHER {2} WHEN 2 {3} WHEN OTHER {4}",
                "A WHEN 1 IF B = 1 {1} ELSE {2} WHEN 2 {3} WHEN OTHER {4}");
        List<Check> checks = new ArrayList<>();
        for (String form : forms) {
            String statement = form.replaceAll("\\{([0-9])\\}", "\nDISPLAY \"$1\" NO ADVANCING\n")
                    .replace(" WHEN ", "\nWHEN ")
                    .replaceAll("\\b([ABCN])\\b", "$1#");
            for (int i = 0; i < 27; i++) {
                List<String> entries = numbersFrom("" + i / 9, "" + i / 3 % 3, "" + i % 3);
                entries.add("88 N# VALUE 2");
                checks.add(new Check("EVALUATE " + statement + "\n.", entries));
            }
        }
        return checks;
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
        ours.write(Interpreter.observe(program, ours, RunObserver.NONE).workingStorage());
        return ours.toByteArray();
    }

    /** Both outputs are one character for each check, and then the items of one check after the other. */
    private static List<String> differences(List<Check> checks, byte[] expected, byte[] actual) throws Exception {
        List<String> differences = new ArrayList<>();
        if (expected.length != actual.length) {
            differences.add("GnuCOBOL wrote " + expected.length + " bytes and cobol-parity " + actual.length);
        }
        int offset = checks.size();
        for (int i = 0; i < checks.size(); i++) {
            Check check = checks.get(i);
            int length = Frontend.compile(source(List.of(check), false)).workingStorage().stream()
                    .mapToInt(item -> item.type().length())
                    .sum();
            String reference = result(expected, i, offset, length);
            String ours = result(actual, i, offset, length);
            if (!reference.equals(ours)) {
                String statement = String.join(" ", check.statement().lines().map(String::strip).toList());
                differences.add(statement + " with " + check.entries() + ": GnuCOBOL " + reference
                        + ", cobol-parity " + ours);
            }
            offset += length;
        }
        return differences;
    }

    private static String result(byte[] output, int index, int offset, int length) {
        byte[] padded = Arrays.copyOf(output, Math.max(output.length, offset + length));
        return (char) padded[index] + " and [" + new String(padded, offset, length, StandardCharsets.ISO_8859_1) + "]";
    }

    /** A program with all the checks. GnuCOBOL's one also shows the bytes of every item at the end. */
    private static byte[] source(List<Check> checks, boolean showsStorage) {
        StringBuilder data = new StringBuilder();
        StringBuilder statements = new StringBuilder();
        StringBuilder storage = new StringBuilder();
        int bytes = 0;
        for (Check check : checks) {
            String item = "";
            String length = "";
            for (String entry : check.entries()) {
                if (entry.startsWith("01 ")) {
                    bytes = redefine(showsStorage, item, length, data, storage, bytes);
                    item = entry.split(" ")[1];
                    length = Integer.toString(
                            Frontend.compile(program(described(entry), "STOP RUN.\n"))
                                    .workingStorage().getFirst().type().length());
                }
                data.append(described(entry));
            }
            bytes = redefine(showsStorage, item, length, data, storage, bytes);
            statements.append(check.statement()).append('\n');
        }
        return program(data.toString(), statements.toString() + storage);
    }

    /** A long value needs a line of its own. */
    private static String described(String entry) {
        return entry.replaceFirst(" VALUE(S?) ", "\n    VALUE$1\n") + ".\n";
    }

    private static int redefine(
            boolean shows, String item, String length, StringBuilder data, StringBuilder storage, int n) {
        if (shows && !item.isEmpty()) {
            data.append("01 BYTES-" + n + " REDEFINES " + item + " PIC X(" + length + ").\n");
            storage.append("DISPLAY BYTES-" + n + " NO ADVANCING.\n");
        }
        return n + 1;
    }

    private static byte[] program(String data, String statements) {
        String source = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. EDGES.\n"
                + "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n"
                + data.indent(7)
                + "       PROCEDURE DIVISION.\n"
                + statements.indent(11);
        return source.getBytes(StandardCharsets.ISO_8859_1);
    }
}
