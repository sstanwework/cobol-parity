package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Passages with records of their own, so that the rules about groups, redefinitions, tables, reference modification,
 * {@code INITIALIZE} and qualified names make a difference. Each passage gives its records the bytes it needs before
 * it uses them, so it can run more than once, and shows what it changed.
 *
 * <p>The passages stay in the subset by the way they are written: every subscript, start and length keeps its place
 * inside its record, and no {@code MOVE} with a number on either side has a sender and a receiver that share bytes.
 */
final class RecordPassages extends PassageWriter {
    /** The names of the records of the passage that is being written, by the names in their description. */
    private Map<String, String> names = Map.of();

    RecordPassages(Choices choices, NumberChoices literals, Stock stock) {
        super(choices, literals, stock);
    }

    /** Each passage writes two of them, one after the other, so that each counts as much as two passages elsewhere. */
    @Override
    List<Supplier<String>> families() {
        List<Supplier<String>> single = List.of(
                this::groupCompared, this::groupMoved, this::literalToGroup, this::overlapText,
                this::binaryZeros, this::outsideTable, this::badSubscript, this::elementSubscript,
                this::receiversInOrder, this::elementToSeveral, this::partOfNumber, this::lengthZero,
                this::overlapParts, this::initialized, this::tableInitialized, this::qualified,
                this::textAsNumber, this::textAsNumber, this::signRepaired, this::signs, this::comparisons,
                this::compareExpression, this::evaluateTrue);
        return single.stream()
                .<Supplier<String>>map(first -> () -> lines(first.get(), choices.pick(single).get()))
                .toList();
    }

    /** Declares the records of the passage. {@link #n} gives the new name of each name in the description. */
    private void declare(String... description) {
        names = records(lines(description));
    }

    private String n(String name) {
        return Objects.requireNonNull(names.get(name), name);
    }

    private static String element(String table, Object subscript) {
        return table + "(" + subscript + ")";
    }

    /** As many letters as asked for, no two of them the same. */
    private String distinctLetters(int count) {
        List<Character> letters = new ArrayList<>();
        for (char letter = 'A'; letter <= 'Z'; letter++) {
            letters.add(letter);
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(letters.remove(choices.below(letters.size())));
        }
        return text.toString();
    }

    /** Two items of text, one behind the other, as long as asked for in all. */
    private static String[] twoItems(String first, String second, int length, int split) {
        return split == 0 || split == length
                ? new String[] {"05 " + first + " PIC X(" + length + ")."}
                : new String[] {"05 " + first + " PIC X(" + split + ").", "05 " + second + " PIC X(" + (length - split)
                        + ")."};
    }

    private String[] group(String name, int length) {
        List<String> lines = new ArrayList<>(List.of("01 " + name + "."));
        lines.addAll(List.of(twoItems(name + "A", name + "B", length, choices.below(length))));
        return lines.toArray(String[]::new);
    }

    private static String[] joined(String[] first, String... more) {
        List<String> lines = new ArrayList<>(List.of(first));
        lines.addAll(List.of(more));
        return lines.toArray(String[]::new);
    }

    // Groups

    /** A group holds a number in one way of writing it: as text it equals the literal, or as a number it would. */
    private String groupCompared() {
        int length = choices.between(2, 4);
        declare(group("G1", length));
        String number = choices.between(1, 9) + digits(choices.between(0, length - 2));
        boolean asText = choices.oneIn(2);
        String held = asText
                ? oneOf(quoted(number + " ".repeat(length - number.length())), number)
                : quoted("0".repeat(length - number.length()) + number);
        String group = n("G1");
        return lines(
                "MOVE", held, "TO", group,
                oneOf(
                        shown(group + " = " + number),
                        shown(group + " NOT = " + number),
                        shown(number + " = " + group)),
                "DISPLAY", group);
    }

    /** A negative number keeps its sign byte in a group, which as text would get the digits alone. */
    private String groupMoved() {
        int digits = choices.between(2, 5);
        declare(joined(new String[] {"01 S1 PIC S9(" + digits + ")."}, group("G1", digits + choices.between(0, 2))));
        String number = n("S1");
        return lines(
                "MOVE", "-" + choices.between(1, 9) + digits(choices.between(0, digits - 1)), "TO", number,
                "MOVE", number, "TO", n("G1"),
                "DISPLAY", n("G1"));
    }

    /** A signed literal keeps its sign in a long group, and loses it in a short one. */
    private String literalToGroup() {
        String digits = choices.between(1, 9) + digits(choices.between(0, 2));
        int length = choices.oneIn(2)
                ? digits.length() + choices.between(16, 19)
                : choices.between(digits.length(), 15);
        declare(group("G1", length));
        return lines("MOVE", oneOf("-", "-", "+") + digits, "TO", n("G1"), "DISPLAY", n("G1"));
    }

    /** Text moved a few bytes further on, over itself: copied one byte at a time, it would read what it wrote. */
    private String overlapText() {
        int shift = choices.between(1, 3);
        int length = shift + choices.between(1, 3);
        String text = distinctLetters(shift + length);
        if (choices.oneIn(2)) {
            declare("01 G1.", "05 A1 PIC X(" + shift + ").", "05 B1 PIC X(" + length + ").");
            String group = n("G1");
            return lines("MOVE", quoted(text), "TO", group, "MOVE", group, "TO", n("B1"), "DISPLAY", group);
        }
        declare(
                "01 R1 PIC X(" + (shift + length) + ").",
                "01 R2 REDEFINES R1.", "05 C1 PIC X(" + length + ").",
                "01 R3 REDEFINES R1.", "05 FILLER PIC X(" + shift + ").", "05 B1 PIC X(" + length + ").");
        return lines("MOVE", quoted(text), "TO", n("R1"), "MOVE", n("C1"), "TO", n("B1"), "DISPLAY", n("R1"));
    }

    // Redefinitions

    /** A number behind the end of the item that its larger redefinition redefines starts with a binary zero. */
    private String binaryZeros() {
        int front = choices.between(1, 3);
        declare(
                "01 A1 PIC X(" + front + ").",
                "01 B1 REDEFINES A1.", "05 FILLER PIC X(" + front + ").",
                "05 N1 PIC " + oneOf("S9(", "9(") + choices.between(2, 5) + ").",
                "01 R1 PIC S9(7).");
        String number = n("N1");
        String result = n("R1");
        String other = String.valueOf(choices.between(1, 9));
        if (choices.oneIn(5)) {
            return shown(number + " + " + other + " < 0");
        }
        return lines(
                oneOf(
                        "COMPUTE " + result + " = " + number + " + " + other,
                        "ADD " + number + " " + other + " GIVING " + result,
                        "SUBTRACT " + other + " FROM " + number + " GIVING " + result,
                        "SUBTRACT " + number + " " + other + " FROM " + choices.between(1, 99) + " GIVING " + result,
                        "MULTIPLY " + number + " BY " + other + " GIVING " + result),
                "DISPLAY", result);
    }

    // Tables

    /** A subscript past the count of its table, or 0, which still points into the record. */
    private String outsideTable() {
        int length = choices.between(1, 3);
        int count = choices.between(2, 4);
        int behind = choices.between(1, 2);
        declare(
                "01 R1.", "05 H1 PIC X(" + length + ").", "05 T1 PIC X(" + length + ") OCCURS " + count + ".",
                "05 U1 PIC X(" + behind * length + ").", "01 I1 PIC 99.");
        int subscript = choices.oneIn(3) ? 0 : count + choices.between(1, behind);
        String index = n("I1");
        String[] forms = subscript == 0
                ? new String[] {index, index + " - 1"}
                : new String[] {index, index + " + 1", index + " - 1"};
        String form = choices.pick(List.of(forms));
        int held = form.endsWith("+ 1") ? subscript - 1 : form.endsWith("- 1") ? subscript + 1 : subscript;
        String place = element(n("T1"), form);
        return lines(
                "MOVE", quoted(distinctLetters(length * (count + 1 + behind))), "TO", n("R1"),
                "MOVE", String.valueOf(held), "TO", index,
                choices.oneIn(2)
                        ? lines("DISPLAY", place)
                        : lines("MOVE", quoted(letters(length).toLowerCase(java.util.Locale.ROOT)), "TO", place,
                                "DISPLAY", n("R1")));
    }

    /** A subscript with a byte that is no digit counts the byte as its distance from {@code 0}. */
    private String badSubscript() {
        declare("01 R1.", "05 T1 PIC X OCCURS 25.", "01 I1 PIC 99.", "01 J1 REDEFINES I1 PIC XX.");
        return lines(
                "MOVE", quoted(distinctLetters(25)), "TO", n("R1"),
                "MOVE", quoted("1" + choices.pick(":;<=>?")), "TO", n("J1"),
                "DISPLAY", element(n("T1"), n("I1")));
    }

    /** An element as a subscript is read as if it had a sign: a last byte that is no digit becomes {@code 0}. */
    private String elementSubscript() {
        declare("01 R1.", "05 T1 PIC X OCCURS 12.", "01 R2.", "05 E1 PIC 99 OCCURS 2.", "01 R3 REDEFINES R2 PIC X(4).");
        int element = choices.between(1, 2);
        String bytes = "1" + choices.pick("*+,-./");
        String other = digits(2);
        return lines(
                "MOVE", quoted(distinctLetters(12)), "TO", n("R1"),
                "MOVE", quoted(element == 1 ? bytes + other : other + bytes), "TO", n("R3"),
                "DISPLAY", element(n("T1"), element(n("E1"), element)), n("R3"));
    }

    /** The subscript of the second receiver is read after the first receiver has been stored. */
    private String receiversInOrder() {
        int count = choices.between(3, 5);
        declare("01 R1.", "05 T1 PIC 9 OCCURS " + count + ".", "01 I1 PIC 9.");
        int before = choices.between(1, count);
        int after = (before + choices.between(0, count - 2)) % count + 1;
        String index = n("I1");
        return lines(
                "MOVE ZERO TO", n("R1"),
                "MOVE", String.valueOf(before), "TO", index,
                "MOVE", String.valueOf(after), "TO", index, element(n("T1"), index),
                "DISPLAY", n("R1"));
    }

    /** An element moved to the group around it and to another item: the other item gets what the element held. */
    private String elementToSeveral() {
        int length = choices.between(1, 3);
        int count = choices.between(2, 4);
        declare("01 R1.", "05 T1 PIC X(" + length + ") OCCURS " + count + ".", "01 B1 PIC X(" + length + ").");
        int element = choices.between(2, count);
        String sender = choices.oneIn(3)
                ? n("R1") + "(" + ((element - 1) * length + 1) + ":" + length + ")"
                : element(n("T1"), element);
        return lines(
                "MOVE", quoted(distinctLetters(length * count)), "TO", n("R1"),
                "MOVE", sender, "TO", n("R1"), n("B1"),
                "DISPLAY", n("B1"), n("R1"));
    }

    // Reference modification

    /** A number moved to a part of a number goes in as text, from the left. */
    private String partOfNumber() {
        declare("01 N1 PIC 9(3).", "01 M1 PIC 9(3).");
        String number = n("N1");
        String other = n("M1");
        return lines(
                "MOVE", String.valueOf(choices.between(100, 999)), "TO", number,
                "MOVE", String.valueOf(choices.between(100, 999)), "TO", other,
                oneOf(
                        "MOVE " + other + " TO " + number + "(1:2)",
                        "MOVE " + other + " TO " + number + "(2:)",
                        "MOVE " + choices.between(1, 9) + " TO " + number + "(2:2)",
                        "MOVE " + choices.between(1, 9) + " TO " + number + "(" + choices.between(1, 2) + ":2)"),
                "DISPLAY", number);
    }

    /** A part of length 0 takes no byte, except for a literal moved to an item of one byte. */
    private String lengthZero() {
        int length = choices.between(2, 5);
        boolean text = choices.oneIn(2);
        declare("01 X1 PIC X(" + length + ").", "01 B1 PIC " + (text ? "X" : "9") + ".", "01 L1 PIC 9.");
        String size = n("L1");
        String first = text ? letter() : String.valueOf(choices.between(0, 4));
        String second = text ? quoted(letters(1).toLowerCase(java.util.Locale.ROOT)) : String.valueOf(
                choices.between(5, 9));
        return lines(
                "MOVE", quoted(letters(length)), "TO", n("X1"),
                "MOVE", first, "TO", n("B1"),
                "MOVE 0 TO", size,
                "DISPLAY", letter(), n("X1") + "(" + choices.between(1, length) + ":" + size + ")",
                "MOVE", second, "TO", n("B1") + "(1:" + size + ")",
                "DISPLAY", n("B1"));
    }

    /** A part moved a few bytes further on, over itself. */
    private String overlapParts() {
        int length = choices.between(4, 8);
        int count = choices.between(2, length - 1);
        int shift = choices.between(1, Math.min(count - 1, length - count));
        int start = choices.between(1, length - count - shift + 1);
        declare("01 X1 PIC X(" + length + ").");
        String item = n("X1");
        return lines(
                "MOVE", quoted(distinctLetters(length)), "TO", item,
                "MOVE", item + "(" + start + ":" + count + ")", "TO", item + "(" + (start + shift) + ":" + count + ")",
                "DISPLAY", item);
    }

    // INITIALIZE

    /** INITIALIZE leaves out FILLER and redefinitions. */
    private String initialized() {
        boolean filler = !choices.oneIn(3);
        boolean redefined = !filler || choices.oneIn(2);
        List<String> description = new ArrayList<>(List.of("01 G1.", "05 A1 PIC X(2)."));
        if (filler) {
            description.add("05 FILLER PIC X(2).");
        }
        description.add("05 N1 PIC 9(2).");
        if (redefined) {
            description.addAll(List.of("05 C1 PIC X(2).", "05 D1 REDEFINES C1 PIC 9(2)."));
        }
        declare(description.toArray(String[]::new));
        int length = 4 + (filler ? 2 : 0) + (redefined ? 2 : 0);
        return lines(
                "MOVE", quoted(distinctLetters(length)), "TO", n("G1"),
                "INITIALIZE", n("G1"),
                "DISPLAY", n("G1"));
    }

    /** INITIALIZE of a table sets the first occurrence and copies it over the others, FILLER and all. */
    private String tableInitialized() {
        int count = choices.between(2, 4);
        String item = "10 X1 PIC " + oneOf("X", "9") + ".";
        String filler = "10 FILLER PIC X.";
        boolean fillerFirst = choices.oneIn(2);
        declare("01 G1.", "05 U1 OCCURS " + count + ".", fillerFirst ? filler : item, fillerFirst ? item : filler);
        return lines(
                "MOVE", quoted(distinctLetters(2 * count)), "TO", n("G1"),
                "INITIALIZE", n("G1"),
                "DISPLAY", n("G1"));
    }

    // Names

    /** The same name in two groups, each qualified by its group. */
    private String qualified() {
        declare("01 G1.", "05 A1 PIC X(2).", "05 B1 PIC 9(2).", "01 G2.", "05 C1 PIC X.", "05 A1 PIC X(2).");
        String first = n("A1") + oneOf(" OF ", " IN ") + n("G1");
        String second = n("A1") + oneOf(" OF ", " IN ") + n("G2");
        String letters = distinctLetters(4);
        return lines(
                "MOVE", quoted(letters.substring(0, 2)), "TO", first,
                "MOVE", quoted(letters.substring(2)), "TO", second,
                "DISPLAY", oneOf(first, second),
                maybe(lines("MOVE", second, "TO", first, "DISPLAY", n("G1"))));
    }

    // Rules of plain items, with records of their own so that nothing else changes them

    /**
     * Digits in text move as a whole number, text that spells a number moves as that number, and text with any other
     * character as zero.
     */
    private String textAsNumber() {
        declare("01 X1 PIC X(6).", "01 N1 PIC 9(4).", "01 M1 PIC S9(4)V99.");
        String digit = String.valueOf(choices.between(1, 9));
        String text = choices.oneIn(3)
                ? digit + digits(5)
                : choices.oneIn(2)
                ? oneOf("-" + digit + "." + digits(1), " +" + digit + "," + digits(1), digit + " " + digits(1),
                        "  -" + digit + digits(1), "." + digit, "+" + digit + digits(2))
                : oneOf(digit + choices.pick("AQZ$/-") + digits(1), choices.pick("A$") + digit + digits(1),
                        "-" + digit + "A" + digits(1));
        return lines(
                "MOVE", quoted(text), "TO", n("X1"),
                "MOVE", n("X1"), "TO", n("N1"), n("M1"),
                "DISPLAY", n("N1"), n("M1"));
    }

    /** ZERO beside text is zeros as long as the text, and SPACE beside a number is spaces. */
    private String figurativeCompared() {
        int length = choices.between(2, 5);
        declare("01 X1 PIC X(" + length + ").", "01 N1 PIC 9(" + length + ").");
        String text = n("X1");
        String number = n("N1");
        return lines(
                "MOVE", oneOf("ZERO", "ZEROS", quoted("0".repeat(length))), "TO", text,
                "MOVE 0 TO", number,
                oneOf(
                        shown(text + oneOf(" = ZERO", " = ZEROS", " NOT = ZEROES")),
                        shown(oneOf("ZERO = ", "ZEROS NOT = ") + text),
                        shown(number + oneOf(" = SPACE", " NOT = SPACES"))));
    }

    /**
     * A byte that is no digit counts as its distance from {@code 0} when a whole item is compared with a whole item of
     * another picture.
     */
    private String badBytesCompared() {
        declare("01 N1 PIC 9(3).", "01 X1 REDEFINES N1 PIC X(3).", "01 M1 PIC 9(4).");
        int first = choices.between(1, 8);
        // Counted as 0, the bad byte gives less than the other item, counted by its distance much more.
        return lines(
                "MOVE", quoted(first + "" + choices.pick("ABCQRXY") + digits(1)), "TO", n("X1"),
                "MOVE", String.valueOf(first * 100 + choices.between(10, 99)), "TO", n("M1"),
                shown(choices.oneIn(2)
                        ? n("N1") + oneOf(" > ", " NOT < ") + n("M1")
                        : n("M1") + oneOf(" < ", " NOT > ") + n("N1")));
    }

    /**
     * Arithmetic repairs the sign of a signed operand, which then shows. As the only operand of an ADD or SUBTRACT
     * without a phrase, an unsigned item counts a byte that is no digit as 0.
     */
    private String signRepaired() {
        int length = choices.between(2, 4);
        boolean signed = choices.oneIn(2);
        declare("01 S1 PIC " + (signed ? "S" : "") + "9(" + length + ").", "01 X1 REDEFINES S1 PIC X(" + length + ").",
                "01 R1 PIC S9(6).");
        String bytes = signed
                ? digits(length - 1) + choices.pick("AJPZ*-/?")
                : badDigits(length);
        return lines(
                "MOVE", quoted(bytes), "TO", n("X1"),
                "MOVE 0 TO", n("R1"),
                oneOf("ADD " + n("S1") + " TO " + n("R1"), "SUBTRACT " + n("S1") + " FROM " + n("R1"),
                        signed
                                ? oneOf("COMPUTE " + n("R1") + " = " + n("S1") + " + 1",
                                        "SUBTRACT 1 " + n("S1") + " FROM 0 GIVING " + n("R1"))
                                : "ADD " + n("S1") + " TO " + n("R1")),
                "DISPLAY", n("X1"), n("R1"));
    }

    /** A negative result or move that keeps only zeros keeps its sign. */
    private String negativeZero() {
        declare("01 S1 PIC S9(2).", "01 X1 REDEFINES S1 PIC X(2).", "01 B1 PIC S9(4).");
        String number = n("S1");
        return lines(
                oneOf(
                        lines("MOVE -99 TO", number, oneOf("SUBTRACT 1 FROM ", "ADD -1 TO ") + number),
                        lines("MOVE", "-" + choices.between(1, 99), "TO", number, "MULTIPLY 100 BY", number),
                        lines("MOVE", "-" + choices.between(1, 99) + "00", "TO", n("B1"), "MOVE", n("B1"), "TO",
                                number)),
                "DISPLAY", n("X1"));
    }

    /** What a narrow item lost on the way does not come back when it moves on to a wide one. */
    private String moveChain() {
        declare("01 S1 PIC S9(4)V99.", "01 T1 PIC " + oneOf("S9(2)", "9(2)V9", "S9V9") + ".", "01 U1 PIC S9(4)V99.");
        return lines(
                "MOVE", oneOf("-", "") + choices.between(1000, 9999) + "." + choices.between(10, 99), "TO", n("S1"),
                "MOVE", n("S1"), "TO", n("T1"),
                "MOVE", n("T1"), "TO", n("U1"),
                "DISPLAY", n("U1"));
    }

    /** A minus stored into a last byte that is no digit sets a bit of it all the same. */
    private String signBit() {
        declare("01 S1 PIC S9(2)V9.", "01 X1 REDEFINES S1 PIC X(3).", "01 T1 PIC S9(2).",
                "01 Y1 REDEFINES T1 PIC X(2).");
        return lines(
                "MOVE", quoted(choices.between(1, 9) + "" + choices.pick("-/*+") + choices.pick("pqrstuvwxy")), "TO",
                n("X1"),
                "MOVE", n("S1"), "TO", n("T1"),
                "DISPLAY", n("Y1"));
    }

    /** One of the rules about signs, which other passages make matter as well. */
    private String signs() {
        return switch (choices.below(4)) {
            case 0, 1 -> negativeZero();
            case 2 -> moveChain();
            default -> signBit();
        };
    }

    /** One of the rules about comparisons, which other passages make matter as well. */
    private String comparisons() {
        return switch (choices.below(3)) {
            case 0 -> figurativeCompared();
            case 1 -> badBytesCompared();
            default -> ownSign();
        };
    }

    // Comparisons

    /**
     * Beside an expression, a quotient keeps its decimal places, and an item is read as arithmetic reads it, where
     * spaces in front do not count.
     */
    private String compareExpression() {
        if (choices.oneIn(2)) {
            declare("01 N1 PIC 9(2).");
            int divisor = choices.between(2, 9);
            int quotient = choices.between(1, 9);
            int number = divisor * quotient + choices.between(1, divisor - 1);
            return lines(
                    "MOVE", String.valueOf(number), "TO", n("N1"),
                    shown(n("N1") + " / " + divisor + oneOf(" > ", " NOT = ", " = ") + quotient));
        }
        declare("01 N1 PIC 9(3).", "01 X1 REDEFINES N1 PIC X(3).");
        String number = choices.between(1, 9) + digits(1);
        return lines(
                "MOVE", quoted(" " + number), "TO", n("X1"),
                shown(n("N1") + " = " + number + oneOf(" + 0", " - 0", " * 1")));
    }

    /** With FALSE as the subject, the first WHEN whose condition is false matches. */
    private String evaluateTrue() {
        declare("01 N1 PIC 9(2).");
        String number = n("N1");
        int value = choices.between(10, 89);
        boolean subject = choices.oneIn(2);
        String isTrue = number + oneOf(" = ", " NOT < ", " < " + (value + 1) + " AND " + number + " = ") + value;
        String isFalse = number + oneOf(" > ", " = ", " NOT < ") + (value + choices.between(1, 9));
        String letters = distinctLetters(3);
        return lines(
                "MOVE", String.valueOf(value), "TO", number,
                "EVALUATE", subject ? "TRUE" : "FALSE",
                "WHEN", subject ? isFalse : isTrue, "DISPLAY", quoted(letters.substring(0, 1)),
                "WHEN", subject ? isTrue : isFalse, "DISPLAY", quoted(letters.substring(1, 2)),
                maybe("WHEN OTHER DISPLAY " + quoted(letters.substring(2))),
                "END-EVALUATE");
    }

    /** Text that holds the sign byte of a number holds its digit while the two are compared. */
    private String ownSign() {
        int digits = choices.between(1, 3);
        declare("01 G1.", "05 N1 PIC S9(" + digits + ").");
        String number = n("N1");
        String text = choices.oneIn(2) ? n("G1") : number + "(" + digits + ":)";
        return lines(
                "MOVE", "-" + choices.between(1, 9) + digits(digits - 1), "TO", number,
                shown(choices.oneIn(2) ? text + " = " + number : number + oneOf(" = ", " NOT < ") + text),
                "DISPLAY", n("G1"));
    }
}
