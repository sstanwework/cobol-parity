package cobolparity.runtime;

import static cobolparity.runtime.Fields.stored;
import static cobolparity.runtime.Fields.text;
import static cobolparity.runtime.Fields.type;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.ir.AlphanumericType;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** A field is a view over bytes, nothing more. */
class FieldTest {

    @Test
    void readsAndWritesOnlyItsOwnBytes() {
        byte[] storage = "aaBBBcc".getBytes(StandardCharsets.ISO_8859_1);
        Field field = new Field(storage, 2, type("XXX"));
        assertEquals("BBB", stored(field));
        Move.move(Fields.holding("XX", "xy"), field);
        assertEquals("aaxy cc", text(storage));
    }

    @Test
    void twoFieldsOverTheSameBytesAgree() {
        byte[] storage = "0000".getBytes(StandardCharsets.ISO_8859_1);
        Field number = new Field(storage, 0, type("S99V99"));
        Field characters = new Field(storage, 0, type("XXXX"));
        Move.moveLiteral(Fields.literal("-1.5"), number);
        assertEquals("015p", stored(characters));
        Move.moveLiteral(Fields.literal("\"0042\""), characters);
        assertEquals("+00.42", text(DisplayText.of(number)));
    }

    @Test
    void changingACopyOfTheBytesDoesNotChangeTheField() {
        Field field = Fields.holding("XX", "AB");
        field.bytes()[0] = 'Z';
        assertEquals("AB", stored(field));
    }

    @Test
    void aFieldMustLieInsideStorage() {
        assertThrows(IndexOutOfBoundsException.class, () -> new Field(new byte[4], 2, type("XXX")));
        assertThrows(IndexOutOfBoundsException.class, () -> new Field(new byte[4], -1, type("X")));
    }

    @Test
    void aFieldCanBeEmptyAnywhereInStorage() {
        byte[] storage = "ABCD".getBytes(StandardCharsets.ISO_8859_1);
        assertEquals("", stored(new Field(storage, 0, new AlphanumericType(0))));
        assertEquals("", stored(new Field(storage, 4, new AlphanumericType(0))));
        assertThrows(IndexOutOfBoundsException.class, () -> new Field(storage, 5, new AlphanumericType(0)));
    }

    @Test
    void fieldsOverlapWhenTheyShareAByte() {
        byte[] storage = new byte[8];
        Field middle = new Field(storage, 2, type("XXXX"));
        assertTrue(middle.overlaps(middle));
        assertTrue(middle.overlaps(new Field(storage, 5, type("XXX"))));
        assertTrue(middle.overlaps(new Field(storage, 0, type("GGG"))));
        assertTrue(middle.overlaps(new Field(storage, 3, type("9"))));
        assertFalse(middle.overlaps(new Field(storage, 6, type("XX"))));
        assertFalse(middle.overlaps(new Field(storage, 0, type("XX"))));
        assertFalse(middle.overlaps(new Field(storage, 3, new AlphanumericType(0))));
        assertFalse(middle.overlaps(new Field(new byte[8], 2, type("XXXX"))));
    }

    @Test
    void aFieldIsTheSameItemOnlyWithTheSameFirstByteAndType() {
        byte[] storage = new byte[8];
        Field number = new Field(storage, 2, type("S99"));
        assertTrue(number.isSameAs(new Field(storage, 2, type("S99"))));
        assertFalse(number.isSameAs(new Field(storage, 2, type("99"))));
        assertFalse(number.isSameAs(new Field(storage, 2, type("XX"))));
        assertFalse(number.isSameAs(new Field(storage, 3, type("S99"))));
        assertFalse(number.isSameAs(new Field(new byte[8], 2, type("S99"))));
    }

    @Test
    void aLiteralIsSignedOnlyWhenWrittenWithASign() {
        assertEquals(new NumericType(3, 2, false), Fields.literal("1.50").type());
        assertEquals(new NumericType(3, 2, true), Fields.literal("+1.50").type());
        assertEquals("150", stored(Fields.literal("+1.50")));
        assertEquals("15p", stored(Fields.literal("-1.50")));
    }

    @Test
    void aLiteralWithFewerDigitsThanPlacesGetsZeros() {
        Field field = Field.of(new NumericLiteral(NumericLiteral.Sign.MINUS, "4", 3));
        assertEquals(new NumericType(3, 3, true), field.type());
        assertEquals("00t", stored(field));
    }
}
