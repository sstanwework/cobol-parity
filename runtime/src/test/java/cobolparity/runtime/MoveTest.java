package cobolparity.runtime;

import static cobolparity.runtime.Fields.holding;
import static cobolparity.runtime.Fields.literal;
import static cobolparity.runtime.Fields.receiver;
import static cobolparity.runtime.Fields.stored;
import static cobolparity.runtime.Fields.type;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.ir.AlphanumericType;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Bytes after a move. Every expected value was read back from GnuCOBOL's storage. A row gives the
 * sender's picture and bytes, the receiver's picture, and the receiver's bytes afterwards.
 */
class MoveTest {

    private static String moved(String senderPicture, String senderBytes, String receiverPicture) {
        Field to = receiver(receiverPicture);
        Move.move(holding(senderPicture, senderBytes), to);
        return stored(to);
    }

    private static String movedLiteral(String source, String receiverPicture) {
        Field to = receiver(receiverPicture);
        Move.moveLiteral(literal(source), to);
        return stored(to);
    }

    @ParameterizedTest
    @CsvSource({
        "XXX, ABC, X, A",
        "XXX, ABC, XXX, ABC",
        "XXX, ABC, XXXXX, 'ABC  '",
        "XXX, ' A ', XXXXX, ' A   '",
    })
    void alphanumericToAlphanumeric(String from, String bytes, String to, String expected) {
        assertEquals(expected, moved(from, bytes, to));
    }

    @ParameterizedTest
    @CsvSource({
        "999, 123, XX, 12",
        "999, 007, XXX, 007",
        "999, 123, XXXXX, '123  '",
        "999, '1 2', XXX, '1 2'",
        "S999, 12s, XXX, 123",
        "S999, 12s, XX, 12",
        "S999, 00p, XXX, 000",
        "S999, 12A, XXX, 120",
        "S999, '12 ', XXX, '12 '",
    })
    void numericToAlphanumericWritesTheDigitsWithoutTheSign(String from, String bytes, String to, String expected) {
        assertEquals(expected, moved(from, bytes, to));
    }

    @ParameterizedTest
    @CsvSource({
        "999, 123, 99, 23",
        "999, 123, 999, 123",
        "999, 123, 99999, 00123",
        "999, 123, 9V9, 30",
        "999, 123, 999V99, 12300",
        "999, 123, V99, 00",
        "999, 123, S999, 123",
        "99V99, 1234, 99, 12",
        "99V99, 1234, 9, 2",
        "99V99, 1234, 99V9, 123",
        "99V99, 1234, 999V999, 012340",
        "99V99, 1234, V9, 3",
        "99V99, 1234, V9999, 3400",
        "99V99, 0005, 99V9, 000",
    })
    void numbersLineUpAtTheDecimalPoint(String from, String bytes, String to, String expected) {
        assertEquals(expected, moved(from, bytes, to));
    }

    @ParameterizedTest
    @CsvSource({
        "S999, 12s, 99, 23",
        "S999, 12s, 999, 123",
        "S999, 12s, S99, 2s",
        "S999, 12s, S999, 12s",
        "S999, 12s, S99999, 0012s",
        "S999, 12s, S999V99, 1230p",
        "S999, 12s, SV99, 0p",
        "S999, 00p, S99, 0p",
        "S999, 00p, S99999, 0000p",
        "S999, 10p, S99, 0p",
        "S99V99, 123t, S99, 1r",
        "S99V99, 123t, S99V9, 12s",
        "S99V99, 000u, S99, 0p",
        "S99V99, 123t, 99V99, 1234",
    })
    void theSignMovesToTheLastDigitOfASignedReceiver(String from, String bytes, String to, String expected) {
        assertEquals(expected, moved(from, bytes, to));
    }

    @ParameterizedTest
    @CsvSource({
        "999, '1 2', 999, '1 2'",
        "999, '1 2', 99999, 00102",
        "999, '1 2', S999, 102",
        "999, 'AB ', 99, B0",
        "999, '   ', 999, '   '",
        "999, '   ', 99, 00",
        "999, 12s, S99999, 0012s",
        "999, -12, 99999, 00-12",
        "S999, 12A, S999, 12A",
        "S999, 12A, S99999, 00120",
        "S999, ABC, 999, AB0",
        "S99V9, 1As, S99, 1A",
        "S99V9, 1-s, S99, 1m",
        "S99V9, '1 s', S99, 1p",
        "S99V9, 1{s, S99, 1{",
    })
    void bytesThatAreNotDigits(String from, String bytes, String to, String expected) {
        assertEquals(expected, moved(from, bytes, to));
    }

    /** Only a redefinition larger than its item gives a binary zero. Between other pictures it moves as 0. */
    @Test
    void aBinaryZeroMovesLikeASpace() {
        assertEquals("012000", moved("99999", "12\0\0\0", "999999"));
        assertEquals("00AB00", moved("9999", "AB\0\0", "999999"));
        assertEquals("00", moved("9999", "AB\0\0", "99"));
        assertEquals("12\0\0\0", moved("99999", "12\0\0\0", "99999"));
    }

    @ParameterizedTest
    @CsvSource({
        "123, 999, 123",
        "123, 99999, 00123",
        "12345, 999, 345",
        "' 12', 999, 012",
        "'12 ', 999, 012",
        "'1 2', 999, 012",
        "'   ', 999, 000",
        "-12, S999, 01r",
        "+12, S999, 012",
        "-12, 999, 012",
        "' -12', S99999, 0001r",
        "'- 12', S999, 01r",
        "--12, S999, 000",
        "12-, 999, 012",
        "12-, 999V99, 00000",
        "1.5, 999, 001",
        "1.5, 999V99, 00150",
        "-1.5, S999V99, 0015p",
        "'1,5', 999, 015",
        ".5, 999V99, 00050",
        "1.2.3, 999, 001",
        "1.2.3, 999V99, 00000",
        "ABC, 999, 000",
        "A12, 999, 000",
        "12A, 999, 012",
        "12A, 999V99, 00000",
        "1-2, 99, 00",
        "00r, S999, 000",
    })
    void textMovedToANumberIsReadAsANumber(String bytes, String to, String expected) {
        assertEquals(expected, moved("X".repeat(bytes.length()), bytes, to));
    }

    @ParameterizedTest
    @CsvSource(
            quoteCharacter = '`',
            value = {
                "\"ABC\", 99999, 00ABC",
                "\"ABC\", 99, BC",
                "\"-12\", S99999, 00-12",
                "\"1.5\", S99, .5",
                "\" 12\", 99999, 00 12",
                "\"12A\", S99, 2A",
                "\"1 \", 99, `1 `",
                "\"A\", SV9, 0",
                "\"1.5\", 999V99, 00150",
                "\"-12\", S999V99, 0120p",
                "\"ABC\", 999V99, 00000",
                "\" \", 99999, `     `",
                "\"   \", S9V99, `   `",
                "\" \", XXX, `   `",
                "\"ABC\", XX, AB",
                "\"ABC\", XXXXX, `ABC  `",
            })
    void aLiteralOfTextIsCopiedAsItStandsIntoAWholeNumber(String source, String to, String expected) {
        assertEquals(expected, movedLiteral(source, to));
    }

    @ParameterizedTest
    @CsvSource({
        "5, XX, '5 '",
        "-5, XX, '5 '",
        "007, XX, 00",
        "5, 99, 05",
        "-5, 99, 05",
        "-5, S99, 0u",
        "+5, S99, 05",
        "1234567, 99, 67",
        "1.555, 999V99, 00155",
        "-1.5, S99999, 0000q",
        "-1.5, S999V99, 0015p",
        "-1.50, SV99, 5p",
        "-5, SV9, p",
        "-100, SV99, 0p",
        "-.5, S9, p",
        "-0, S999V99, 0000p",
        "-0.0, S99, 0p",
    })
    void aNumericLiteralMovesLikeANumericItem(String source, String to, String expected) {
        assertEquals(expected, movedLiteral(source, to));
    }

    @ParameterizedTest
    @CsvSource({"-0, S9, 0", "-0, S99, 00", "-100, S99, 00", "-0.00, S999V99, 00000", "-1.00, SV99, 00"})
    void aNumericLiteralLeavesNoNegativeZeroWhenTheScalesAreEqual(String source, String to, String expected) {
        assertEquals(expected, movedLiteral(source, to));
    }

    @Test
    void figurativeConstantsFillTheReceiver() {
        Field text = receiver("XXX");
        Move.moveZeros(text);
        assertEquals("000", stored(text));
        Move.moveSpaces(text);
        assertEquals("   ", stored(text));
        Field number = receiver("S9V9");
        Move.moveZeros(number);
        assertEquals("00", stored(number));
    }

    @ParameterizedTest
    @CsvSource(
            quoteCharacter = '`',
            value = {
                "\"42\", 99999, `42   `",
                "\"ABC\", 99, AB",
                "\"-42\", S99999, `-42  `",
                "\"1.\", 999V99, `1.   `",
                "\"x\", XXX, `x  `",
            })
    void textInAValueClauseStartsAtTheLeft(String source, String to, String expected) {
        Field field = receiver(to);
        Move.placeText(literal(source), field);
        assertEquals(expected, stored(field));
    }

    @ParameterizedTest
    @CsvSource({
        "12A, S99999, 120",
        "ABC, XXXXX, AB0",
        "12}, 99999, 120",
        "12A, S999, 12A",
        "'12 ', S99999, '12 '",
        "12s, S99999, 12s",
    })
    void readingTheSignOfASenderCanChangeItsLastByte(String bytes, String to, String senderAfterwards) {
        Field sender = holding("S999", bytes);
        Move.move(sender, receiver(to));
        assertEquals(senderAfterwards, stored(sender));
    }

    /**
     * A copy that a MOVE took of its sender moves into a number of the same picture as into one of another picture.
     * Each expected value is what GnuCOBOL stores for {@code MOVE E(2) TO F G}, with E an element of a table.
     */
    @ParameterizedTest
    @CsvSource({
        "9, '\0', 9, 0",
        "9, ':', 9, ':'",
        "9, A, 9, A",
        "9, ' ', 9, 0",
        "9, 5, 9, 5",
        "S9, ':', S9, 0",
        "S9, '}', S9, 0",
        "S9, ':', S9V9, 00",
        "99, '1\0', 99, 10",
        "9, ' ', XXX, '   '",
        "99, '\0\0', XXX, '\0\0 '",
    })
    void aCopyMovesIntoTheSamePictureAsIntoAnother(String from, String bytes, String to, String expected) {
        Field receiver = receiver(to);
        Move.moveCopy(holding(from, bytes), receiver);
        assertEquals(expected, stored(receiver));
    }

    @Test
    void anUnsignedSenderNeverChanges() {
        Field sender = holding("999", "12A");
        Move.move(sender, receiver("S99999"));
        assertEquals("12A", stored(sender));
    }

    // Groups

    @ParameterizedTest
    @CsvSource({
        "GGGGG, 12345, 99999, 12345",
        "GGGGG, 12345, S99999, 12345",
        "GGGGG, 12345, 999V99, 12345",
        "GGGGG, 12345, XXXXXXX, '12345  '",
        "GG, 12, 99999, '12   '",
        "GGG, 04u, GGGGG, '04u  '",
        "S99999, 0000w, GGGGG, 0000w",
        "999V99, 01250, GGGGG, 01250",
        "S999, 04u, GGGGG, '04u  '",
        "S999, 12A, GGG, 12A",
        "XX, AB, GGGGG, 'AB   '",
    })
    void aGroupOnEitherSideMovesTheBytesWithoutConvertingThem(String from, String bytes, String to, String expected) {
        assertEquals(expected, moved(from, bytes, to));
    }

    @ParameterizedTest
    @CsvSource({
        "42, '42   '", "-4, '4    '", "+4, '4    '", "007, '007  '", "-0, '0    '", "1234567, 12345", "'\"AB\"', 'AB   '",
    })
    void aLiteralGoesIntoAGroupAsItsDigitsWithoutTheSign(String source, String expected) {
        assertEquals(expected, movedLiteral(source, "GGGGG"));
    }

    /** The group's length, and what it holds afterwards up to the spaces at its end. */
    @ParameterizedTest
    @CsvSource({
        "-4, 16, 4",
        "-4, 17, -4",
        "+4, 17, +4",
        "4, 17, 4",
        "-0, 17, -0",
        "-12, 17, 12",
        "-12, 18, -12",
        "-0004, 19, 0004",
        "-0004, 20, -0004",
        "-123456789012345678, 33, 123456789012345678",
        "-123456789012345678, 34, -123456789012345678",
    })
    void aSignedLiteralKeepsItsSignInAGroupSixteenLongerThanItsDigits(String source, int length, String expected) {
        assertEquals(expected + " ".repeat(length - expected.length()), movedLiteral(source, "G".repeat(length)));
    }

    @Test
    void aGroupSenderNeverChanges() {
        Field sender = holding("GGG", "12A");
        Move.move(sender, receiver("S999"));
        assertEquals("12A", stored(sender));
    }

    // Parts of length 0

    @ParameterizedTest
    @CsvSource({"99999, 00000", "S99999, 00000", "GGGGG, '     '", "XXXXX, '     '"})
    void anEmptySenderMovesLikeSpaces(String to, String expected) {
        Field empty = new Field("ABCDE".getBytes(StandardCharsets.ISO_8859_1), 1, new AlphanumericType(0));
        Field receiver = receiver(to);
        Move.move(empty, receiver);
        assertEquals(expected, stored(receiver));
    }

    @Test
    void nothingIsStoredIntoAnEmptyReceiver() {
        byte[] storage = "ABCDE".getBytes(StandardCharsets.ISO_8859_1);
        Move.move(holding("XXX", "xyz"), new Field(storage, 2, new AlphanumericType(0)));
        Move.moveLiteral(literal("7"), new Field(storage, 5, new AlphanumericType(0)));
        Move.moveSpaces(new Field(storage, 0, new AlphanumericType(0)));
        assertEquals("ABCDE", Fields.text(storage));
    }

    // Overlapping moves

    @Test
    void textThatOverlapsMovesAsIfItWereCopiedFirst() {
        byte[] storage = "ABCDEFGH".getBytes(StandardCharsets.ISO_8859_1);
        Move.move(new Field(storage, 0, type("XXXXX")), new Field(storage, 2, type("GGGGGG")));
        assertEquals("ABABCDE ", Fields.text(storage));
        Move.move(new Field(storage, 3, type("GGGGG")), new Field(storage, 0, type("XXXX")));
        assertEquals("BCDECDE ", Fields.text(storage));
    }

    @Test
    void anOverlapWithANumberIsNotCertainUnlessItIsTheSameItem() {
        byte[] storage = "12345678".getBytes(StandardCharsets.ISO_8859_1);
        Field m5 = new Field(storage, 0, type("99999"));
        Field n4 = new Field(storage, 1, type("9999"));
        Field x5 = new Field(storage, 0, type("XXXXX"));
        assertFalse(Move.overlapsWithANumber(m5, m5));
        assertFalse(Move.overlapsWithANumber(m5, new Field(storage, 0, type("99999"))));
        assertTrue(Move.overlapsWithANumber(m5, new Field(storage, 0, type("S99999"))));
        assertTrue(Move.overlapsWithANumber(m5, new Field(storage, 0, type("999V99"))));
        assertTrue(Move.overlapsWithANumber(m5, new Field(storage, 0, type("999"))));
        assertTrue(Move.overlapsWithANumber(n4, m5));
        assertTrue(Move.overlapsWithANumber(n4, x5));
        assertTrue(Move.overlapsWithANumber(x5, n4));
        assertTrue(Move.overlapsWithANumber(new Field(storage, 0, type("GGGGGGGG")), m5));
        assertTrue(Move.overlapsWithANumber(new Field(storage, 2, type("XX")), n4));
        assertFalse(Move.overlapsWithANumber(x5, new Field(storage, 2, type("XXXXX"))));
        assertFalse(Move.overlapsWithANumber(m5, new Field(storage, 5, type("XXX"))));
        assertFalse(Move.overlapsWithANumber(m5, new Field(storage, 5, type("999"))));
        assertFalse(Move.overlapsWithANumber(n4, new Field(storage, 3, new AlphanumericType(0))));
        assertFalse(Move.overlapsWithANumber(m5, holding("99999", "12345")));
    }
}
