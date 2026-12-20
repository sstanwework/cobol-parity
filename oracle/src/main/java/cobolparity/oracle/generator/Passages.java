package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Writes a few statements that belong together, so that a rule makes a difference that statements drawn one by one
 * hardly ever need. The values are random, but they fit to each other: a condition is true for one reason only, or a
 * quotient is rounded where that changes the remainder.
 *
 * <p>Nothing here knows what GnuCOBOL does with the statements. If a guess is wrong, a rule is needed less often.
 */
final class Passages {
    /** Hands out the items of the program. */
    interface Stock {
        /**
         * An item with the picture of {@code wanted}. A new one gets its value as well, if it has one.
         *
         * @param others names of items that will not do
         * @param fresh whether only a new one will do
         * @return nothing if the program has no room for another item
         */
        Optional<SourceItem> item(SourceItem wanted, Set<String> others, boolean fresh);
    }

    /** The program has no room for another item. */
    private static final class NoRoom extends RuntimeException {
        private static final long serialVersionUID = 1;
    }

    /** Bytes that cannot be the last one of a signed number. */
    private static final String NO_LAST_DIGIT = "AJPZ*-/?";
    private static final String LOWEST_INTEGER = "-2147483648";

    private final Choices choices;
    private final NumberChoices literals;
    private final Stock stock;
    /** One that is here twice is drawn twice as often. */
    private final List<Supplier<String>> families;
    /** The families that are still to come before one of them comes again. */
    private final List<Supplier<String>> left = new ArrayList<>();
    private final List<Supplier<String>> endings;
    /** The items of the passage that is being written. */
    private final Set<String> used = new HashSet<>();

    Passages(Choices choices, NumberChoices literals, Stock stock) {
        this.choices = choices;
        this.literals = literals;
        this.stock = stock;
        this.families = List.of(
                this::badSignRead, this::badSignCompared, this::subjectRepaired,
                this::negativeZeros, this::negativeZeros,
                this::badBytesAdded, this::badBytesAdded,
                this::longNumber, this::longNumber,
                this::literalWithMorePlaces, this::literalWithMorePlaces,
                this::formulas, this::remainders, this::severalReceivers,
                this::divisionsByZero, this::divisionsByZero,
                this::spelledNumbers, this::numbersMoved, this::badBytesMoved, this::strangeBytes, this::textsMoved,
                this::severalWhens, this::severalSubjects, this::evaluateInside,
                this::ifInside, this::ifInside, this::phraseInside, this::conditionNames, this::boundaries,
                this::conditions, this::conditions, this::conditions, this::conditions, this::conditions);
        this.endings = List.of(this::stopInPhrase, this::stopInBranch, this::stopAndGoOn, this::openLine);
    }

    /** A passage, or nothing if there is no room for its items. */
    Optional<String> passage() {
        if (left.isEmpty()) {
            left.addAll(families);
        }
        return written(left.remove(choices.below(left.size())));
    }

    /** A passage after which the run ends, or the line stays open. */
    Optional<String> ending() {
        return written(choices.pick(endings));
    }

    private Optional<String> written(Supplier<String> family) {
        used.clear();
        try {
            return Optional.of(family.get());
        } catch (NoRoom e) {
            return Optional.empty();
        }
    }

    // Building blocks

    private String item(String picture) {
        return item("01 X PIC " + picture + ".", false).name();
    }

    /** An item that no other statement has changed so far. */
    private String fresh(String picture, String value) {
        return item("01 X PIC " + picture + " VALUE " + value + ".", true).name();
    }

    private SourceItem item(String description, boolean fresh) {
        SourceItem item = stock.item(SourceReader.item(description), used, fresh).orElseThrow(NoRoom::new);
        used.add(item.name());
        return item;
    }

    private static String lines(String... lines) {
        return String.join(" ", lines);
    }

    private String oneOf(String... texts) {
        return choices.pick(List.of(texts));
    }

    /** The line, or nothing. */
    private String maybe(String line) {
        return choices.oneIn(2) ? line : "";
    }

    private static String quoted(String text) {
        return "\"" + text + "\"";
    }

    private String letter() {
        return quoted(letters(1));
    }

    private String letters(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(choices.pick("ABCDEFGHIJKLMNOPQRSTUVWXYZ"));
        }
        return text.toString();
    }

    /** An IF that shows whether the condition is true. */
    private String shown(String condition) {
        return lines(
                "IF", condition, "DISPLAY", letter(), choices.oneIn(3) ? "ELSE DISPLAY " + letter() : "", "END-IF");
    }

    private String digits(int count) {
        return literals.digits(count);
    }

    /** Digits and other bytes, at least one of each, with a digit at the end. */
    private String badDigits(int count) {
        StringBuilder text = new StringBuilder(digits(count));
        for (int i = choices.between(1, 2); i > 0; i--) {
            text.setCharAt(choices.below(count - 1), choices.pick(" ABCQRXYp"));
        }
        return text.toString();
    }

    // Bytes that are no digits, and negative zeros

    private String badSignRead() {
        int length = choices.between(2, 4);
        String picture = "S9(" + length + ")";
        String shown = item(picture);
        String moved = item(picture);
        String added = item(picture);
        // In a signed item, what was no digit would be shown as a zero all the same.
        String to = item("9(" + (length + choices.between(1, 3)) + ")");
        String sum = item(oneOf("S9(7)", "S9(6)V9", "9(8)"));
        return lines(
                "MOVE", quoted(digits(length - 1) + choices.pick(NO_LAST_DIGIT)), "TO", shown, moved, added,
                "DISPLAY", shown,
                "MOVE", moved, "TO", to,
                oneOf("ADD " + added + " TO", "SUBTRACT " + added + " FROM"), sum,
                "DISPLAY", to, sum);
    }

    private String badSignCompared() {
        int length = choices.between(2, 4);
        String digits = digits(length - 1);
        String number = item("S9(" + length + ")");
        String same = digits + "0";
        return lines(
                "MOVE", quoted(digits + choices.pick(NO_LAST_DIGIT + " ")), "TO", number,
                oneOf(
                        shown(number + " NOT ALPHABETIC OR 0 < " + number),
                        shown(number + " ALPHABETIC AND 0 < " + number)),
                shown(number + " NUMERIC"),
                shown(number + " " + oneOf("=", ">", "<", "NOT =") + " " + oneOf(same, same, number, quoted(same))),
                shown(number + " NUMERIC"));
    }

    private String subjectRepaired() {
        int length = choices.between(2, 4);
        String number = item("S9(" + length + ")");
        String digits = choices.between(1, 9) + digits(length - 2);
        return lines(
                "MOVE", quoted(digits + choices.pick(NO_LAST_DIGIT)), "TO", number,
                "EVALUATE", number, "NUMERIC ALSO", number,
                "WHEN TRUE ALSO ANY DISPLAY", letter(),
                "WHEN FALSE ALSO", oneOf("0 THRU 1", "-5 THRU 5", digits + "5 THRU 9999"), "DISPLAY", letter(),
                "WHEN TRUE ALSO", oneOf("ANY", "0 THRU " + digits + "9"), "DISPLAY", letter(),
                maybe("WHEN OTHER DISPLAY " + letter()),
                "END-EVALUATE");
    }

    /** What is stored here looks the same as a plain zero, whatever displays it. */
    private String negativeZeros() {
        List<Supplier<String>> ways = new ArrayList<>(List.of(
                () -> {
                    String zero = fresh("S9(2)", "1");
                    return lines("MOVE -0.0 TO", zero, oneOf("ADD 0 TO " + zero, "SUBTRACT 0 FROM " + zero));
                },
                () -> {
                    String zero = fresh("S9(2)", "1");
                    return lines("MOVE -0.0 TO", zero, "ADD 0 TO", zero, "SIZE ERROR DISPLAY", zero, "END-ADD");
                },
                () -> lines("MOVE -0.0 TO", fresh("S9(2)", "1"), "DISPLAY", oneOf("-0", "-0.0", "-0.00")),
                () -> {
                    String zero = fresh("S9(2)", "1");
                    return lines("MOVE", oneOf("-0.0", "-0.00"), "TO", zero);
                },
                () -> {
                    String from = item("S9(4)");
                    String zero = fresh("S9(2)", "-1");
                    return lines("MOVE", "-" + choices.between(1, 9) + "00 TO", from, "MOVE", from, "TO", zero);
                },
                () -> {
                    String zero = fresh("S9(2)", "-99");
                    return lines(oneOf("SUBTRACT 1 FROM " + zero, "ADD -1 TO " + zero, "MULTIPLY 100 BY " + zero));
                }));
        ways.remove(choices.below(ways.size()));
        ways.remove(choices.below(ways.size()));
        return lines(ways.stream().map(Supplier::get).toArray(String[]::new));
    }

    private String badBytesAdded() {
        int length = choices.between(3, 6);
        String number = item(oneOf("9(", "S9(") + length + ")");
        String sum = item("S9(8)");
        String other = item("S9(9)V9");
        return lines(
                "MOVE", quoted(badDigits(length)), "TO", number,
                "MOVE", digits(2), "TO", sum, other,
                "ADD", number, "TO", sum,
                oneOf("COMPUTE " + other + " = " + other + " + " + number,
                        "ADD " + number + " " + other + " GIVING " + other),
                oneOf("ADD 0 TO " + number,
                        "ADD 0 TO " + number + " NOT SIZE ERROR DISPLAY " + number + " END-ADD",
                        "ADD " + number + " TO " + sum + " SIZE ERROR CONTINUE END-ADD"),
                "DISPLAY", number, sum, other,
                choices.oneIn(3) ? lines("SUBTRACT", LOWEST_INTEGER, "FROM", other, "DISPLAY", other) : "");
    }

    /** Only the lower halves of the bytes count, so they must not be more than 9. */
    private String longNumber() {
        StringBuilder bytes = new StringBuilder(choices.pick("ABCQR") + digits(choices.between(20, 25)));
        for (int i = 0; i < 3; i++) {
            bytes.setCharAt(choices.below(bytes.length() - 1), choices.pick("ABCDEFGHIPQRSTUVWXY"));
        }
        String number = fresh(oneOf("9(", "S9(") + bytes.length() + ")", quoted(bytes.toString()));
        String result = item(oneOf("S9(30)", "S9(28)V9"));
        return lines(
                oneOf("ADD 1 " + number + " GIVING", "SUBTRACT 1 FROM " + number + " GIVING"), result,
                "DISPLAY", result,
                oneOf("SUBTRACT " + LOWEST_INTEGER + " FROM " + result,
                        "SUBTRACT " + LOWEST_INTEGER + " FROM " + result,
                        "SUBTRACT " + LOWEST_INTEGER + " FROM " + result + " SIZE ERROR CONTINUE END-SUBTRACT"),
                "DISPLAY", result);
    }

    // Calculations

    /** A picture with as many places as a quotient has at least. */
    private String manyPlaces() {
        return oneOf("V9(38)", "SV9(38)");
    }

    /** Every place of the quotient is at least a 5. So rounding changes it if there are more places than that. */
    private String literalWithMorePlaces() {
        boolean three = choices.oneIn(2);
        int dividendNumber = three
                ? 3 * choices.between(0, 32) + 2
                : 9 * choices.between(0, 10) + choices.between(5, 8);
        String quotient = item(manyPlaces());
        String dividend = item(oneOf("9V99", "9(2)V99"));
        String places = item(oneOf("9V99", "S9(2)V9(3)", "9V9(3)"));
        String any = item("S9(8)");
        String divisor = (three ? "3" : "9") + oneOf("", "", "0", "00");
        String formula = dividend + " / " + divisor;
        return lines(
                "MOVE 0." + String.format(Locale.ROOT, "%02d", dividendNumber), "TO", dividend,
                "COMPUTE", quotient, "=", formula,
                "COMPUTE", any, "=", places, oneOf("+", "-"), divisor,
                shown(quotient + " = " + formula),
                "COMPUTE", quotient, "ROUNDED =", formula,
                "DISPLAY", quotient);
    }

    private String formulas() {
        String quotient = item(manyPlaces());
        String first = item("9(3)");
        String second = item("S9(5)");
        String number = item("9(2)");
        int tenths = choices.between(1, 9);
        int whole = choices.pick(List.of(1, 4, 7));
        return lines(
                "COMPUTE", quotient, "ROUNDED = (0." + tenths, "+", whole + "." + (10 - tenths) + ") /",
                oneOf("3", "30", "300"),
                "MOVE", choices.between(1, 33) * 3 - choices.between(1, 2) + "", "TO", number,
                "COMPUTE", first, "=", number, "/ 3 * 3",
                "COMPUTE", second, "=", number, oneOf("+", "-"), choices.between(2, 9) + "", "*", number,
                maybe("ADD " + number + " TO " + number + " " + first),
                "DISPLAY", quotient, first, second);
    }

    /** Both quotients end in a fraction of at least a half, and so do the remainders. */
    private String remainders() {
        int divisor = choices.between(3, 9);
        int rest = choices.between((divisor + 1) / 2, divisor - 1);
        String quotient = item(oneOf("9", "S9"));
        String remainder = item(oneOf("9(2)", "S9(3)"));
        String other = item(oneOf("9(2)V9", "S9(3)"));
        String tenths = "." + choices.between(5, 9);
        return lines(
                "DIVIDE", divisor * choices.between(1, 8) + rest + tenths, "BY", divisor + "",
                "GIVING", quotient, "ROUNDED REMAINDER", remainder, "ROUNDED",
                "DISPLAY", quotient, remainder,
                "DIVIDE", divisor + "", "INTO", divisor * choices.between(11, 19) + rest + tenths,
                "GIVING", quotient, maybe("ROUNDED"), "REMAINDER", other,
                oneOf("", "SIZE ERROR DISPLAY " + letter() + " END-DIVIDE"),
                "DISPLAY", quotient, other);
    }

    private String severalReceivers() {
        String small = item("9(2)");
        String large = item(oneOf("9(4)", "S9(3)V9"));
        return lines(
                "MOVE", choices.between(30, 99) + "", "TO", small, large,
                "ADD", choices.between(71, 99) + "", "TO", small, large, "SIZE ERROR CONTINUE END-ADD",
                "DISPLAY", small, large,
                "MOVE", choices.between(1, 9) + "", "TO", small,
                "ADD", small, "TO", small, large,
                "DISPLAY", small, large,
                "SUBTRACT", oneOf("99", "100", "65.4"), "FROM", small,
                "DISPLAY", small);
    }

    private String divisionsByZero() {
        String zero = item("9(2)");
        String result = item("S9(4)");
        String number = item("9(2)");
        String dividend = oneOf(number, choices.between(1, 9) + "");
        return lines(
                "MOVE 0 TO", zero,
                "MOVE", choices.between(1, 99) + "", "TO", number, result,
                "COMPUTE", result, "=", dividend, "/", zero, oneOf("+", "*", "-"), choices.between(2, 9) + "",
                "DISPLAY", result,
                shown(dividend + " / " + zero + " " + oneOf(">", "NOT <", "NOT =") + " " + oneOf("9", number, "0")),
                "ADD 99 TO", number,
                "SIZE ERROR ADD 1 TO", zero, "SIZE ERROR DISPLAY", letter(), "NOT SIZE ERROR DISPLAY", letter(),
                "END-ADD");
    }

    // Moves

    private String spelledNumbers() {
        String text = item("X(" + choices.between(5, 8) + ")");
        String small = item("9(2)");
        String large = item(oneOf("S9(4)V9", "S9(5)V99"));
        String start = digits(2);
        String unread = start + choices.pick("AXz*?") + maybe(letters(1));
        String spelled = oneOf("-" + choices.between(1, 9) + "." + digits(1), " +" + digits(1) + ",5",
                choices.between(1, 9) + " " + digits(1), " " + choices.between(1, 9) + "-");
        return lines(
                "MOVE", quoted(unread), "TO", text,
                "MOVE", text, "TO", small, large,
                "DISPLAY", small, large,
                "MOVE", quoted(oneOf(spelled, spelled, choices.between(1, 9) + digits(2))), "TO", text,
                "MOVE", text, "TO", small, large,
                "DISPLAY", small, large);
    }

    private String numbersMoved() {
        String sender = item("S9(4)V99");
        String small = item(oneOf("S9(2)", "S9(2)V9"));
        String unsigned = item(oneOf("9(3)V9", "9(3)"));
        return lines(
                "MOVE", "-" + choices.between(1000, 9999) + "." + choices.between(5, 9) + choices.between(5, 9),
                "TO", sender,
                "MOVE", sender, "TO", small, unsigned,
                "MOVE", small, "TO", sender,
                "DISPLAY", small, unsigned, sender,
                "MOVE", quoted(oneOf("-", "+", " ") + choices.between(1, 99) + "." + digits(1)), "TO", sender,
                "DISPLAY", sender);
    }

    private String badBytesMoved() {
        int length = choices.between(3, 5);
        String picture = oneOf("9(", "S9(") + length + ")";
        String sender = item(picture);
        String equal = item(picture);
        String longer = item("9(" + (length + choices.between(1, 3)) + ")");
        String signed = item("S9(3)");
        String text = item("X(" + choices.between(3, 5) + ")");
        return lines(
                "MOVE", quoted(" " + badDigits(length - 1)), "TO", sender,
                "MOVE", sender, "TO", equal, longer,
                choices.oneIn(3) ? lines("MOVE", equal, "TO", equal) : "",
                "MOVE", "-" + choices.between(1, 999), "TO", signed,
                "MOVE", signed, "TO", text,
                "DISPLAY", equal, longer, text);
    }

    private String strangeBytes() {
        String from = fresh(
                "S9(2)V9(2)",
                quoted(digits(1) + choices.pick("-.!*/+") + choices.pick(" A.?p5") + choices.pick("pqrs")));
        // Displaying it would show a zero, whatever happens to the byte.
        String to = item("S9");
        int length = choices.between(2, 4);
        String zero = item(oneOf("S9(", "S9(") + length + ")");
        String zeros = "0".repeat(length - 1);
        return lines(
                "MOVE", from, "TO", to,
                shown(to + oneOf(" ALPHABETIC", " ALPHABETIC OR 0 < " + to, " ALPHABETIC OR 0 < " + to)),
                "DISPLAY", from,
                "MOVE", quoted(" " + zeros.substring(1) + "p"), "TO", zero,
                "DISPLAY", zero);
    }

    private String textsMoved() {
        String text = item("X(4)");
        String start = item("9(2)");
        String other = item("X(" + oneOf("2", "3", "6", "7") + ")");
        String number = item(oneOf("9(4)", "S9(3)", "9(2)V9"));
        String result = item("S9(6)");
        return lines(
                "MOVE", quoted(digits(2) + letters(2)), "TO", text, number,
                "MOVE", text, "TO", other, start,
                "SUBTRACT", digits(2), digits(2), "FROM", digits(3), "GIVING", result,
                "DISPLAY", other, start, number, result,
                "MOVE", quoted(digits(4)), "TO", text,
                "MOVE", text, "TO", result,
                "MOVE", oneOf("0", "-", "-0", "") + choices.between(10, 99), "TO", other,
                "DISPLAY", result, other,
                "MOVE", quoted(" ".repeat(choices.between(1, 6))), "TO", number,
                "DISPLAY", number);
    }

    // IF and EVALUATE

    private String severalWhens() {
        String number = item("9(2)");
        int value = choices.between(5, 80);
        int high = value + (choices.oneIn(2) ? 0 : choices.between(1, 9));
        int far = value + choices.between(10, 19);
        return lines(
                "MOVE", value + "", "TO", number,
                "EVALUATE", oneOf(number, "(" + number + ")"),
                "WHEN NOT", value - choices.between(1, 5) + "", "THRU", high + "",
                "DISPLAY", letter(),
                maybe("WHEN -" + choices.between(100, 999) + " THRU " + high + " DISPLAY " + letter()),
                oneOf("WHEN " + value + " WHEN " + far, "WHEN " + (value - 1) + " THRU " + far + " WHEN 0"),
                "DISPLAY", letter(),
                oneOf("WHEN ANY", "WHEN 0 THRU 99", "WHEN NOT 0"), "DISPLAY", letter(),
                maybe("WHEN OTHER DISPLAY " + letter()),
                "END-EVALUATE");
    }

    private String severalSubjects() {
        String first = item("9(2)");
        String second = item("S9(3)");
        int value = choices.between(1, 80);
        int other = choices.between(1, 80);
        return lines(
                "MOVE", value + "", "TO", first,
                "MOVE", other + "", "TO", second,
                "EVALUATE", first, "=", value + "", "ALSO", oneOf("FALSE", "FALSE", "TRUE"), "ALSO", second,
                "WHEN TRUE ALSO", second, "=", other + "", "ALSO", other + 1 + "", "DISPLAY", letter(),
                "WHEN TRUE ALSO", second, "=", other + 1 + "", "ALSO", other + "", "DISPLAY", letter(),
                "WHEN FALSE ALSO ANY ALSO ANY DISPLAY", letter(),
                maybe("WHEN OTHER DISPLAY " + letter()),
                "END-EVALUATE");
    }

    /** The second WHEN of the inner EVALUATE could belong to the outer one, if it did not come too late for that. */
    private String evaluateInside() {
        String outer = item("9(2)");
        String inner = item("9(2)");
        int value = choices.between(1, 49);
        int other = choices.between(50, 89);
        return lines(
                "MOVE", value + "", "TO", outer,
                "MOVE", other + "", "TO", inner,
                "EVALUATE", outer,
                "WHEN", value + "",
                "EVALUATE", inner,
                "WHEN", other + 1 + "", "DISPLAY", letter(),
                oneOf("WHEN " + other, "WHEN OTHER"), "DISPLAY", letter(),
                oneOf("END-EVALUATE.", "."));
    }

    private String ifInside() {
        String number = item("9(2)");
        int value = choices.between(1, 80);
        return lines(
                "MOVE", value + "", "TO", number,
                "IF", number, oneOf("= " + (value + 1), "< " + value, "= " + value),
                "IF", number, oneOf("= " + value, "> " + value), "DISPLAY", letter(), "ELSE DISPLAY", letter(),
                oneOf("END-IF.", "."),
                "DISPLAY", number);
    }

    private String phraseInside() {
        String number = item("9(2)");
        String small = item("9(2)");
        int value = choices.between(1, 80);
        String error = lines("SIZE ERROR DISPLAY", letter());
        return lines(
                "MOVE", value + "", "TO", number, small,
                oneOf(
                        lines("IF", number, oneOf("=", ">", "<"), value + "", "ADD 99 TO", small, error,
                                "ELSE DISPLAY", letter(), "END-IF"),
                        lines("IF", number, "=", value + "", "ADD", choices.between(1, 19) + "", "TO", small, error,
                                "END-IF", "DISPLAY", small),
                        lines("ADD 99 TO", small, "SIZE ERROR IF", number, "=", value + "", "DISPLAY", letter(),
                                "NOT SIZE ERROR DISPLAY", letter(), "END-ADD", "DISPLAY", small)));
    }

    private String conditionNames() {
        int first = choices.between(1, 20);
        int low = choices.between(30, 50);
        int high = low + choices.between(5, 20);
        SourceItem item = item(
                "01 X PIC " + oneOf("9(2)", "S9(3)", "9(3)V9") + ". 88 N VALUES " + first + " " + low + " THRU " + high
                        + " WHEN SET TO FALSE " + choices.between(21, 29) + ".",
                true);
        String name = item.conditionNames().getFirst().name();
        return lines(
                "MOVE", choices.pick(List.of(low, high, choices.between(low + 1, high))) + "", "TO", item.name(),
                shown(oneOf(name, "NOT " + name)),
                "SET", name, "TO TRUE",
                "DISPLAY", item.name(),
                "SET", name, "TO FALSE",
                "DISPLAY", item.name());
    }

    /** A condition and the statements that make it true. */
    private record Known(String before, String condition) {}

    /**
     * Several conditions that are all true, joined by AND. If one of them were read in another way, it would be false,
     * and so would the whole.
     */
    private String conditions() {
        int value = choices.between(1, 98);
        String number = item(oneOf("9(3)", "9(3)", "S9(3)"));
        String other = item(oneOf("S9(4)V9", "9(5)", "9(2)V99"));
        String tenths = choices.between(1, 99) + "." + choices.between(1, 9);
        List<Supplier<Known>> all = new ArrayList<>(List.of(
                () -> new Known("", number + " = " + other),
                () -> new Known("", number + oneOf(" NOT = " + (value + 1), " NOT > " + value, " >= " + value)),
                () -> new Known("", number + oneOf(" = ", " = ") + quoted(String.format(Locale.ROOT, "%03d", value))),
                () -> text("X(2)", "\"AB\"", quoted("AB") + " = %s"),
                () -> text("X(6)", "\"AB\"", "%s = " + quoted("AB" + maybe(" "))),
                () -> text("X(3)", quoted("-" + digits(2)), "%s = %s"),
                () -> text("X(4)", quoted(tenths.replace(".", "")), "%s = " + tenths),
                () -> text("X(" + choices.between(2, 5) + ")", "ZERO", "%s = ZERO"),
                () -> new Known("", number + oneOf(" < ", " NOT > ") + "-" + choices.between(1000, 9999)),
                () -> new Known("", number + " / 99 > 0"),
                () -> new Known("", number + " / 0 > " + oneOf("9", number)),
                this::equalPictures,
                this::equalPictures,
                this::spacesInFront,
                () -> text("X(4)", "\"ab\"", "%s " + oneOf("ALPHABETIC", "ALPHABETIC-LOWER", "NOT ALPHABETIC-UPPER")),
                () -> new Known("", number + oneOf(" POSITIVE", " IS NOT NEGATIVE", " NOT ZERO")),
                () -> new Known("", "(" + number + " = " + value + " OR " + other + " = " + (value + 1) + " AND "
                        + number + " = " + (value + 1) + ")"),
                () -> new Known("", "(" + number + " = " + value + " OR " + number + " > 0 AND " + other + " = 0)"),
                () -> new Known("", "(" + number + " = " + (value + 1) + oneOf(" OR ", " OR = ") + value + ")"),
                () -> new Known("", "(" + number + " NOT = " + value + " OR " + (value + 1) + ")"),
                () -> new Known("", "NOT (NOT " + number + " = " + value + " OR " + (value + 1) + ")"),
                () -> comparedInParentheses(number, value),
                () -> comparedInParentheses(number, value)));
        return lines("MOVE", value + "", "TO", number, other, allTrue(choices.between(3, 6), all));
    }

    /** Conditions about values that are zero, as long as they can be, or no number by a single byte. */
    private String boundaries() {
        int value = choices.between(1, 98);
        String number = item("9(3)");
        List<Supplier<Known>> all = new ArrayList<>(List.of(
                () -> given("-0.0", "S9(3)", oneOf("%s = 0", "%s NOT < 0", "%s NOT NEGATIVE")),
                () -> given("0", oneOf("9(3)", "S9(3)", "9V9"), oneOf("%s NOT POSITIVE", "%s NOT > 0")),
                () -> given("-" + choices.between(1, 999), "S9(3)", "%s NUMERIC"),
                () -> given(quoted(digits(2) + choices.pick("pqrstuvwxy")), "9(3)", "%s NOT NUMERIC"),
                () -> given(quoted(" " + digits(2)), oneOf("9(3)", "S9(3)", "X(3)"), "%s NOT NUMERIC"),
                () -> given(quoted("  " + digits(1)), "9(3)", "%s > -" + choices.between(1, 99)),
                () -> given(choices.between(200, 999) + "", "9(3)", "%s < " + quoted("1000")),
                () -> given(choices.between(200, 999) + "", "9(3)",
                        oneOf("(%s) NOT < \"1000\"", "%s NOT < (\"1000\")", "(%s) > -1000")),
                () -> given(quoted(digits(2) + choices.pick(NO_LAST_DIGIT)), "S9(3)",
                        "%s NOT = 5.5 AND %s NOT NUMERIC"),
                () -> given(quoted(digits(2) + choices.pick(NO_LAST_DIGIT)), "S9(3)",
                        oneOf("(%s) < 9223372036854775807 AND %s NOT NUMERIC",
                                "(%s) < 9223372036854775808 AND %s NUMERIC")),
                () -> text("X", quoted(choices.between(1, 9) + ""), "%s = -%s"),
                () -> text("X(" + choices.between(4, 5) + ")", quoted("-" + choices.between(10, 99)), "%s = %s"),
                () -> given(value + 1 + "", "9(3)", "%s / 0 > " + number + " / 0"),
                () -> new Known("", "- (" + number + " / 0) = 0"),
                () -> new Known("", number + " < " + value + ".5 + 0"),
                () -> new Known("", number + " / 99 > 0"),
                () -> new Known("", number + " / 0 * 0 > " + choices.between(1, 9))));
        return lines("MOVE", value + "", "TO", number, allTrue(choices.between(3, 4), all));
    }

    /** An IF with some of the conditions, joined by AND, behind the statements that make them true. */
    private String allTrue(int count, List<Supplier<Known>> all) {
        StringBuilder before = new StringBuilder();
        StringBuilder condition = new StringBuilder();
        for (int i = 0; i < count; i++) {
            Known known = all.remove(choices.below(all.size())).get();
            before.append(known.before()).append(' ');
            condition.append(condition.isEmpty() ? "" : " AND ").append(known.condition());
        }
        return lines(
                before + "IF", condition.toString(), "DISPLAY", letter(), "ELSE DISPLAY", letter(), "END-IF");
    }

    /** @param condition with {@code %s} for the item, once or twice */
    private Known given(String value, String picture, String condition) {
        String item = item(picture);
        return new Known(lines("MOVE", value, "TO", item), condition.formatted(item, item));
    }

    /** @param condition with {@code %s} for the item, and once more for a number with the same characters */
    private Known text(String picture, String value, String condition) {
        String item = item(picture);
        // The sign pushes out the last digit of a number that is as long as the item.
        String number = value.replace("\"", "") + (picture.equals("X(3)") ? digits(1) : "");
        return new Known(lines("MOVE", value, "TO", item), condition.formatted(item, number));
    }

    /**
     * Two items with the same picture. The first one has a smaller first digit, but the letter behind it would make the
     * number larger. Or they have the same number, if spaces in front do not count.
     */
    private Known equalPictures() {
        if (choices.oneIn(4)) {
            String picture = oneOf("9(2)V9", "9V99");
            int number = choices.between(1, 99);
            String left = fresh(picture, quoted(String.format(Locale.ROOT, "%3d", number)));
            String right = fresh(picture, quoted(String.format(Locale.ROOT, "%03d", number)));
            return new Known("", left + oneOf(" < ", " NOT = ") + right);
        }
        String left = item("9(3)");
        String right = item("9(3)");
        int first = choices.between(0, 8);
        return new Known(
                lines(
                        "MOVE", quoted("" + first + choices.pick("DEFGQRXYZ") + digits(1)), "TO", left,
                        "MOVE", first + 1 + digits(2), "TO", right),
                left + " < " + right);
    }

    /** Two items with the same number if spaces in front do not count. */
    private Known spacesInFront() {
        String left = item("9(3)");
        String right = item("9(5)");
        int number = choices.between(1, 99);
        return new Known(
                lines(
                        "MOVE", quoted(String.format(Locale.ROOT, "%3d", number)), "TO", left,
                        "MOVE", number + "", "TO", right),
                left + " < " + right);
    }

    /** The value in front is compared with what stands behind it. */
    private Known comparedInParentheses(String number, int value) {
        String behind = item("9(2)");
        int other = value > 50 ? value - choices.between(1, 9) : value + choices.between(1, 9);
        return new Known(
                lines("MOVE", other + "", "TO", behind),
                oneOf("(" + number + " = (" + other + " OR " + behind + " = " + value + "))",
                        "(" + number + " = 0 OR (" + (other - 1) + " AND " + behind + " > 0))"));
    }

    // Ends of the run

    private String stopInPhrase() {
        String number = item("9(2)");
        String stop = lines("SIZE ERROR", maybe("DISPLAY " + letter() + " NO ADVANCING"), "STOP RUN END-ADD");
        String add = lines("ADD", choices.between(50, 99) + "", "TO", number);
        return lines(
                "MOVE", choices.between(50, 99) + "", "TO", number,
                add, choices.oneIn(2) ? stop : lines("SIZE ERROR", add, stop, "END-ADD"),
                "DISPLAY", letter());
    }

    private String stopInBranch() {
        String number = item("9(2)");
        int value = choices.between(1, 99);
        return lines(
                "MOVE", value + "", "TO", number,
                "IF", number, "=", value + "", maybe("DISPLAY " + number + " NO ADVANCING"), "STOP RUN",
                maybe("ELSE DISPLAY " + letter()), "END-IF",
                "DISPLAY", letter());
    }

    private String stopAndGoOn() {
        return lines(maybe("DISPLAY " + letter() + " NO ADVANCING"), "STOP RUN", "DISPLAY", letter());
    }

    private String openLine() {
        return lines("DISPLAY", letter(), "NO ADVANCING");
    }
}
