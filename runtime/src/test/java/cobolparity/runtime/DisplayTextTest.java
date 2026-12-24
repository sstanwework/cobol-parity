package cobolparity.runtime;

import static cobolparity.runtime.Fields.holding;
import static cobolparity.runtime.Fields.literal;
import static cobolparity.runtime.Fields.stored;
import static cobolparity.runtime.Fields.text;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** What DISPLAY shows. Every expected value is GnuCOBOL's output. */
class DisplayTextTest {

    @ParameterizedTest
    @CsvSource({
        "XXXXX, 'AB   ', 'AB   '",
        "99999, 00042, 00042",
        "S999, 042, +042",
        "S999, 04r, -042",
        "S999, 000, +000",
        "S999, 00p, +000",
        "999V99, 00150, 001.50",
        "V99, 50, .50",
        "SV9, u, -.5",
        "S99V99, 000u, -00.05",
    })
    void validItems(String picture, String bytes, String expected) {
        assertEquals(expected, text(DisplayText.of(holding(picture, bytes))));
    }

    @ParameterizedTest
    @CsvSource({
        "5, 5", "-5, -5", "+5, +5", "007, 007", "-007, -007", "-0, +0", "+0, +0", "1.50, 1.50", ".5, .5", "-.5, -.5",
        "0.5, 0.5", "-0.0, +0.0",
    })
    void numericLiteralsAreShownAsWrittenExceptNegativeZero(String source, String expected) {
        assertEquals(expected, text(DisplayText.of(literal(source))));
    }

    @ParameterizedTest
    @CsvSource({
        "99999, '42   ', '42   '",
        "999, ABC, 'A C'",
        "999, 1b2, 1b2",
        "S999, '12 ', '+12 '",
        "S999, 12A, +120",
        "S999, '  p', '-  0'",
        "S999, B0p, '- 00'",
        "9V999, ABCD, 'A. 00'",
        "9V999, '1+,-', '1.+,-'",
        "9V999, '1/b ', '1./00'",
        "S9V99, '0 p', -0.00",
        "S9V99, 0-p, -0.-0",
        "S9V99, 0Bq, '-0. 1'",
        "S9V99, 1AB, +1.00",
    })
    void bytesThatAreNotDigits(String picture, String bytes, String expected) {
        assertEquals(expected, text(DisplayText.of(holding(picture, bytes))));
    }

    @ParameterizedTest
    @CsvSource({
        "999, '\u000023', 23",
        "999, '1\u00003', 13",
        "999, '12\u0000', 12",
        "999, '\u0000\u0000\u0000', ''",
        "S999, '\u000023', +23",
        "S999, '1\u00003', +13",
        "S999, '12\u0000', +120",
        "S999, '\u0000\u0000\u0000', +0",
        "99V9, '\u000023', 2.3",
        "99V9, '12\u0000', 12.0",
        "99V9, '\u0000\u0000\u0000', .0",
        "9V99, '1\u00003', 1.03",
        "9V99, '\u0000\u0000\u0000', .00",
        "S9V99, '12\u0000', +1.20",
        "S9V99, '\u0000\u0000\u0000', +.00",
    })
    void aBinaryZeroIsLeftOutInFrontOfThePointAndShownAsZeroBehindIt(String picture, String bytes, String expected) {
        assertEquals(expected, text(DisplayText.of(holding(picture, bytes))));
    }

    @ParameterizedTest
    @CsvSource({"GGGGG, '04u  '", "GGG, '\u0000AB'", "GGG, 12A"})
    void aGroupIsShownAsItIsStored(String picture, String bytes) {
        Field group = holding(picture, bytes);
        assertEquals(bytes, text(DisplayText.of(group)));
        assertEquals(bytes, stored(group));
    }

    @ParameterizedTest
    @CsvSource({
        "S999, 12A, 120", "S999, '12 ', '12 '", "S999, 12s, 12s", "S9V99, 1AB, 1A0", "999, 12A, 12A",
        "S999, '12\u0000', 120",
    })
    void showingASignedItemCanChangeItsLastByte(String picture, String bytes, String afterwards) {
        Field field = holding(picture, bytes);
        DisplayText.of(field);
        assertEquals(afterwards, stored(field));
    }
}
