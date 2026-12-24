package cobolparity.runtime;

import static cobolparity.runtime.Fields.holding;
import static cobolparity.runtime.Fields.literal;
import static cobolparity.runtime.Fields.number;
import static cobolparity.runtime.Fields.stored;
import static org.junit.jupiter.api.Assertions.assertEquals;

import cobolparity.ir.AlphanumericType;
import cobolparity.ir.GroupType;
import cobolparity.ir.NumericLiteral;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Every expected result was observed: GnuCOBOL 3.1.2 compared two items, or an item and a literal, with these bytes.
 */
class ComparisonTest {

    private static String operator(int result) {
        return result < 0 ? "<" : result > 0 ? ">" : "=";
    }

    /** Compares two items and checks what is in them afterwards. */
    private static void check(Field left, Field right, String expected, String leftAfter, String rightAfter) {
        assertEquals(expected, operator(Comparison.compare(left, right)));
        assertEquals(leftAfter, stored(left), "left item afterwards");
        assertEquals(rightAfter, stored(right), "right item afterwards");
    }

    private static void checkUnchanged(
            String left, String leftBytes, String right, String rightBytes, String expected) {
        check(holding(left, leftBytes), holding(right, rightBytes), expected, leftBytes, rightBytes);
    }

    @ParameterizedTest
    @CsvSource({
        "999, 005, 99, 05, =",
        "999, 005, 99, 06, <",
        "999V9, 0050, 99, 05, =",
        "99V99, 0050, V9, 5, =",
        "S999, 00u, 99, 05, <",
        "S999, 00p, 999, 000, =",
        "S999, 00p, S99, 00, =",
        "S9V9, 0u, S9V99, 04u, <",
        "999, 100, 99, 99, >",
        "9999999999999999999, 1111111111111111111, 9999999999999999999, 1111111111111111112, <",
        "9999999999999999999, 1111111111111111111, 99999999999999999999, 01111111111111111111, =",
        "S9999999999999999999V9, 1111111111111111111q, 9, 1, <",
    })
    void numbersAreComparedByTheirValue(
            String left, String leftBytes, String right, String rightBytes, String expected) {
        checkUnchanged(left, leftBytes, right, rightBytes, expected);
    }

    /**
     * Decimal places, or more than 18 digits, make GnuCOBOL read both sides as arithmetic does, and there a binary zero
     * in front stands for minus ten to the power of the length. The sign is not read, so nothing is repaired.
     */
    @Test
    void aBinaryZeroInFrontIsTheLowestValueBesideDecimalPlaces() {
        checkUnchanged("S99V99", "\0\0\0\0", "S999999999V99", "0000001000p", "=");
        checkUnchanged("S9V9", "\0\0", "S9V9", "9y", "<");
        Field longest = holding("S" + "9".repeat(20), "\0".repeat(20));
        assertEquals("<", operator(Comparison.compare(longest, number("0"))));
        assertEquals("\0".repeat(20), stored(longest));
    }

    /** With other lengths on the two sides, {@code A05} is 1705. */
    @ParameterizedTest
    @CsvSource({
        "999, '  5', 999, 005, <",
        "999, A05, 999, B05, <",
        "999, A05, 9999, 1705, =",
    })
    void unsignedItemsOfTheSamePictureAreComparedByteByByte(
            String left, String leftBytes, String right, String rightBytes, String expected) {
        checkUnchanged(left, leftBytes, right, rightBytes, expected);
    }

    @ParameterizedTest
    @CsvSource({
        "999, '  5', 9999, 0005, <",
        "9999, '   5', 999, 005, <",
        "S999, '  5', S999, 005, <",
        "S999, 005, S999, '  5', >",
        "999, '   ', S9, 1, <",
        "999, '   ', S9, q, >",
        "999, '   ', 9, 0, <",
        "999V9, '    ', 9, 0, >",
        "99, -1, 9, 1, <",
        "99, -1, 9V9, 10, >",
        "99V9, -10, 9, 1, >",
    })
    void aByteThatIsNoDigitCountsInTwoWays(
            String left, String leftBytes, String right, String rightBytes, String expected) {
        checkUnchanged(left, leftBytes, right, rightBytes, expected);
    }

    @Test
    void onlyTheLeftOfTwoWholeItemsKeepsItsBadSign() {
        check(holding("S999", "12A"), holding("S999", "120"), "=", "12A", "120");
        check(holding("S999", "120"), holding("S999", "12A"), "=", "120", "120");
        check(holding("S999V9", "120A"), holding("S999", "120"), "=", "1200", "120");
        check(holding("S999", "120"), holding("S999V9", "120A"), "=", "120", "1200");
        check(holding("S9V9", "0u"), holding("S9V99", "04z"), "<", "0u", "040");
    }

    @Test
    void aSpaceInThePlaceOfTheSignCountsAsZeroOnTheLeftOnly() {
        checkUnchanged("S999", "12 ", "S999", "120", "=");
        checkUnchanged("S999", "120", "S999", "12 ", ">");
        checkUnchanged("S999", "120", "S9999", "012 ", ">");
    }

    @ParameterizedTest
    @CsvSource({
        "999, 123, XXX, 123, =",
        "999, 123, XX, 12, >",
        "999, 005, X, 5, <",
        "999, 005, XXXXX, '005  ', =",
        "XXXXX, '005  ', 999, 005, =",
        "99V9, 125, XXX, 125, =",
        "S999, 12s, XXX, 123, =",
        "S999, '12 ', XXX, '12 ', =",
    })
    void besideATextANumberIsItsDigits(
            String left, String leftBytes, String right, String rightBytes, String expected) {
        checkUnchanged(left, leftBytes, right, rightBytes, expected);
    }

    @Test
    void besideATextABadSignIsRepaired() {
        check(holding("S999", "12A"), holding("XXX", "120"), "=", "120", "120");
        check(holding("XXX", "120"), holding("S999", "12A"), "=", "120", "120");
        check(holding("S999", "12A"), literal("\"12A\""), "<", "120", "12A");
    }

    /**
     * While a number is compared with a text, its sign is out of its last byte in storage, and a bad one has become 0.
     * A text that holds that byte holds the digit then, on either side. Afterwards the sign is back.
     */
    @Test
    void aTextThatSharesTheSignOfTheNumberSeesTheDigit() {
        byte[] storage = "AB1r".getBytes(StandardCharsets.ISO_8859_1);
        Field number = new Field(storage, 2, Fields.type("S99"));
        Field part = new Field(storage, 2, new AlphanumericType(2));
        Field group = new Field(storage, 2, new GroupType(2));
        check(part, number, "=", "1r", "1r");
        check(number, part, "=", "1r", "1r");
        check(group, number, "=", "1r", "1r");
        assertEquals("AB1r", Fields.text(storage));
        byte[] bad = "1A".getBytes(StandardCharsets.ISO_8859_1);
        check(new Field(bad, 0, new AlphanumericType(2)), new Field(bad, 0, Fields.type("S99")), "=", "10", "10");
    }

    @ParameterizedTest
    @CsvSource({
        "XX, AB, 'AB ', =",
        "XX, AB, ABC, <",
        "XXX, AB!, AB, >",
        "XX, aB, AB, >",
        "XX, 'A ', A, =",
        "X, A, 'A  ', =",
        "XXX, '   ', ' ', =",
        "99, 99, 99, =",
        "99, ' 5', ' 5', =",
    })
    void theShorterTextCountsAsFilledUpWithSpaces(String item, String bytes, String text, String expected) {
        check(holding(item, bytes), literal('"' + text + '"'), expected, bytes, text);
    }

    @Test
    void charactersAreComparedWithoutASign() {
        check(holding("X", "\u00e4"), holding("X", "z"), ">", "\u00e4", "z");
    }

    private static void checkLiteralBehind(Field item, NumericLiteral literal, String expected, String after) {
        assertEquals(expected, operator(Comparison.compare(item, literal)));
        assertEquals(after, stored(item), "item afterwards");
    }

    private static void checkLiteralInFront(NumericLiteral literal, Field item, String expected, String after) {
        assertEquals(expected, operator(Comparison.compare(literal, item)));
        assertEquals(after, stored(item), "item afterwards");
    }

    @ParameterizedTest
    @CsvSource({
        "999, 005, 5, =",
        "999, 005, 5.0, =",
        "999V9, 0055, 5.5, =",
        "999V9, 0055, 5, >",
        "S99, 0u, -5, =",
        "S99, 0p, 0, =",
        "99, ' 5', 5, <",
        "99, ' 5', 5.0, =",
        "99, -5, 0, <",
        "99, -5, -30, >",
        "99, -5, -20.0, >",
        "S99, 1A, 10, =",
        "S99, '1 ', 10, =",
        "S99, '1 ', 10.0, >",
        "999999999999999999, 999999999999999999, 999999999999999999, =",
        "9999999999999999999, 9999999999999999999, 9999999999999999999, =",
        "99999999999999999999, 1111111111A111111111, 11111111111111111111, =",
    })
    void aLiteralBehindAnItem(String item, String bytes, String literal, String expected) {
        checkLiteralBehind(holding(item, bytes), number(literal), expected, bytes);
    }

    @ParameterizedTest
    @CsvSource({
        "10, S99, '1 ', >",
        "10.0, S99, '1 ', >",
        "5, 99, ' 5', >",
        "5, S99, 0u, >",
        "5.5, 999V9, 0055, =",
        "-20, 99, -5, >",
        "-40, 99, -5, <",
    })
    void aLiteralInFrontOfAnItem(String literal, String item, String bytes, String expected) {
        checkLiteralInFront(number(literal), holding(item, bytes), expected, bytes);
    }

    @Test
    void aLiteralWithDecimalPlacesOrInFrontRepairsABadSign() {
        checkLiteralBehind(holding("S99", "1A"), number("10"), "=", "1A");
        checkLiteralBehind(holding("S99", "1A"), number("10.0"), "=", "10");
        checkLiteralInFront(number("10"), holding("S99", "1A"), "=", "10");
    }

    /** Parentheses around the item leave such a comparison to the program. */
    @Test
    void aLiteralOfMoreThan64BitsRepairsABadSign() {
        checkLiteralBehind(holding("S99", "1A"), number("9223372036854775807"), "<", "1A");
        checkLiteralBehind(holding("S99", "1A"), number("9223372036854775808"), "<", "10");
        checkLiteralBehind(holding("S99", "1A"), number("-9223372036854775807"), ">", "1A");
        checkLiteralBehind(holding("S99", "1A"), number("-9223372036854775809"), ">", "10");
    }
}
