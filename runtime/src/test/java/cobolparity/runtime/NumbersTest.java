package cobolparity.runtime;

import static cobolparity.runtime.Fields.holding;
import static cobolparity.runtime.Fields.literal;
import static cobolparity.runtime.Fields.stored;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * What arithmetic takes the bytes of a field for. Every expected number was calculated by GnuCOBOL from an
 * item with these bytes.
 */
class NumbersTest {

    private static Field digits(int count, String bytes) {
        return holding("9".repeat(count), bytes);
    }

    @ParameterizedTest
    @CsvSource({
        "999, 123, 123",
        "999, 000, 0",
        "S999, 12s, -123",
        "S999, 00p, 0",
        "99V9, 125, 12.5",
        "SV99, 2u, -0.25",
    })
    void digitsAndSigns(String picture, String bytes, BigDecimal expected) {
        assertEquals(0, expected.compareTo(Numbers.read(holding(picture, bytes))));
    }

    @Test
    void theScaleIsThatOfThePicture() {
        assertEquals(new BigDecimal("12.50"), Numbers.read(holding("99V99", "1250")));
        assertEquals(new BigDecimal("0.00"), Numbers.read(holding("99V99", "0000")));
        assertEquals(new BigDecimal("2.50"), Numbers.read(literal("2.50")));
        assertEquals(new BigDecimal("-5"), Numbers.read(literal("-005")));
    }

    @ParameterizedTest
    @CsvSource({
        "999, '  5', 5",
        "999, '12 ', 104",
        "999, A12, 1712",
        "999, @12, 12",
        "999, z12, 7412",
        "S999, A1q, -1711",
        "S999, '  q', -1",
    })
    void aByteThatIsNoDigitCountsAsItsDistanceFromZero(String picture, String bytes, BigDecimal expected) {
        assertEquals(expected, Numbers.read(holding(picture, bytes)));
    }

    @ParameterizedTest
    @CsvSource({
        "999, '1 2', 18446744073709551558",
        "999, -12, 18446744073709551328",
        "999, ' - ', 18446744073709551570",
        "999, 00-, 18446744073709551613",
        "9999999999999999999, 1111111111111111-11, 1111111111111110711",
        "9999999999999999999, z111111111111111111, 324134816272904647",
    })
    void aNumberBelowZeroWrapsAroundIn64Bits(String picture, String bytes, BigDecimal expected) {
        assertEquals(expected, Numbers.read(holding(picture, bytes)));
    }

    @Test
    void aLongNumberTakesTheLowerHalfOfEachByte() {
        assertEquals(new BigDecimal("11111111111111111111"), Numbers.read(digits(20, "11111A11111111111111")));
        assertEquals(new BigDecimal("11111111110111111111"), Numbers.read(digits(20, "1111111111 111111111")));
        assertEquals(new BigDecimal("9".repeat(38)), Numbers.read(digits(38, "9".repeat(38))));
    }

    /** GnuCOBOL has no result of its own for these. The front end keeps them from getting here. */
    @Test
    void aLongNumberWithAnyOtherByteCannotBeRead() {
        assertThrows(IllegalStateException.class, () -> Numbers.read(digits(20, "1111111111-111111111")));
        assertThrows(IllegalStateException.class, () -> Numbers.read(digits(21, "0-1111111111111111111")));
        assertEquals(
                new BigDecimal("15557855184820662727"), Numbers.read(digits(20, "0-111111111111111111")),
                "zeros in front do not count as digits");
    }

    @ParameterizedTest
    @CsvSource({
        "999, '1 2', 102",
        "999, A12, 12",
        "999, z1-, 10",
        "S999, '1 2', -58",
        "S999, '  q', 1759",
        "S999, 12A, 120",
        "999999999, 999999999, 999999999",
        "S999999999, zzzzzzzzq, 367712451",
        "S999999999, 99999999y, -999999999",
    })
    void theShortcutReadsBytesInItsOwnWay(String picture, String bytes, int expected) {
        assertEquals(expected, Numbers.readWhole(holding(picture, bytes)));
    }

    @ParameterizedTest
    @CsvSource({
        "999, 012, 12",
        "S999, 00s, -3",
        "999, 1A3, 273",
        "999, '3  ', 124",
        "999, '  3', -1757",
        "S999, ' 1 ', -1606",
    })
    void aCountIsReadAsAnInteger(String picture, String bytes, long expected) {
        assertEquals(expected, Numbers.readInteger(holding(picture, bytes)));
    }

    @Test
    void aCountIsCutTo64Bits() {
        assertEquals(2, Numbers.readInteger(digits(20, "18446744073709551618")));
        assertEquals(-9223372036854775807L, Numbers.readInteger(digits(20, "09223372036854775809")));
        assertEquals(27, Numbers.readInteger(digits(20, "0000000000000000003-")));
        assertEquals(-2, Numbers.readInteger(holding("S" + "9".repeat(20), "1844674407370955161x")));
    }

    @ParameterizedTest
    @CsvSource({
        "9, 2, 2",
        "99V9, 029, 2",
        "V99, 25, 0",
        "S99V9, 02y, -2",
        "999, ' B2', 2",
        "S999, ' 92', -1508",
        "9999999999, 4294967298, 2",
        "S9999999999, 429496729x, -2",
        "9999999999, ' 12      1', 1282091425",
        "9999999999V99, ' 12      125', 1282091425",
        "999999999V99, ' /   0/ 21r', 2",
        "999, '1;3', 103",
        "999, '1A3', 103",
        "999, ' 13', 13",
        "999, '5\u00003', 503",
        "S999, '1A3', 273",
        "S999, '2 3', 43",
        "S999, '5\u00003', 23",
    })
    void aChoiceIsReadWithoutDecimalPlacesIn32Bits(String picture, String bytes, int expected) {
        assertEquals(expected, Numbers.readChoice(holding(picture, bytes)));
    }

    @ParameterizedTest
    @CsvSource({
        "999, 213, 213",
        "999, '1;3', 213",
        "999, '1A3', 273",
        "999, '5\u00003', 23",
        "999, ' 13', -1587",
        "99, ' 3', -157",
        "S99, ' 3', -157",
        "S999, '2 3', 43",
        "S999, 04u, -45",
        "999999999999, 004294967298, 2",
        "99999999999999999999, 18446744073709552115, 499",
        "S999999999999, 00429496700p, 296",
    })
    void aSubscriptCountsEachByteAsItsDistanceFromZeroIn32Bits(String picture, String bytes, int expected) {
        assertEquals(expected, Numbers.readSubscript(holding(picture, bytes)));
    }

    @Test
    void aSubscriptRepairsALastByteToo() {
        Field subscript = holding("S999", "12A");
        assertEquals(120, Numbers.readSubscript(subscript));
        assertEquals("120", stored(subscript));
    }

    /**
     * An element of a table on its own reads as if it had a sign. A last byte that is no digit, no digit with a negative
     * sign and no space becomes 0, in the element too. The other bytes count as their distance from 0.
     */
    @ParameterizedTest
    @CsvSource({
        "99, 12, 12, 12",
        "99, '1)', 10, 10",
        "99, '1:', 10, 10",
        "99, 1q, -11, 1q",
        "99, 0r, -2, 0r",
        "99, ')1', -69, ')1'",
        "99, '1 ', -6, '1 '",
        "9, ':', 0, 0",
        "9, p, 0, p",
        "9, ' ', -16, ' '",
        "S99, 1r, -12, 1r",
        "999999999999, 004294967298, 2, 004294967298",
    })
    void anElementCountsAsIfItHadASign(String picture, String bytes, int expected, String afterwards) {
        Field element = holding(picture, bytes);
        assertEquals(expected, Numbers.readElementSubscript(element));
        assertEquals(afterwards, stored(element));
    }

    @Test
    void countsAndChoicesRepairALastByteToo() {
        Field count = holding("S999", "00A");
        assertEquals(0, Numbers.readInteger(count));
        assertEquals("000", stored(count));
        Field choice = holding("S999V9", "002A");
        assertEquals(2, Numbers.readChoice(choice));
        assertEquals("0020", stored(choice));
        Field blank = holding("S999", "00 ");
        assertEquals(-16, Numbers.readChoice(blank));
        assertEquals("00 ", stored(blank));
    }

    /** A binary zero in front stands for the lowest value, and 0xFF for the highest. No sign is read then. */
    @ParameterizedTest
    @CsvSource({
        "9999, '\0\0\0\0', -10000",
        "S9999, '\0\0\0\0', -10000",
        "9999, '\0\0\09', -10000",
        "S9999, '\0\0\0p', -10000",
        "S99V99, '\0\0\0\0', -100.00",
        "S9V9999, '\0\0\0\0\0', -10.0000",
        "9999, '\u00ff123', 10000",
        "S99V99, '\u00ff\0\0\0', 100.00",
    })
    void aFirstByteOfBinaryZeroIsTheLowestValue(String picture, String bytes, BigDecimal expected) {
        Field field = holding(picture, bytes);
        assertEquals(expected, Numbers.read(field));
        assertEquals(bytes, stored(field));
        assertEquals(BigDecimal.TEN.pow(20).negate(), Numbers.read(digits(20, "\0".repeat(20))));
    }

    /** The shortcut reads the same bytes one by one, and repairs the last one. */
    @Test
    void theShortcutReadsABinaryZeroInFrontLikeAnyOtherByte() {
        Field field = holding("S9999", "\0\0\0\0");
        assertEquals(-53280, Numbers.readWhole(field));
        assertEquals("\0\0\0" + "0", stored(field));
    }

    @Test
    void readingRepairsALastByteThatCannotBeASign() {
        Field read = holding("S999", "12A");
        assertEquals(new BigDecimal("120"), Numbers.read(read));
        assertEquals("120", stored(read));
        Field readWhole = holding("S999", "12A");
        assertEquals(120, Numbers.readWhole(readWhole));
        assertEquals("120", stored(readWhole));
    }
}
