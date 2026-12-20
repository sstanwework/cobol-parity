package cobolparity.oracle.coverage;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataType;
import cobolparity.ir.NumericType;
import cobolparity.runtime.Arithmetic;
import cobolparity.runtime.Field;
import cobolparity.runtime.Move;
import cobolparity.runtime.Numbers;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/** What an item would hold if something were stored in another way. */
final class Otherwise {
    private Otherwise() {}

    private static Field empty(DataType type) {
        return new Field(new byte[type.length()], 0, type);
    }

    static byte[] filled(DataType type, char c) {
        byte[] bytes = new byte[type.length()];
        Arrays.fill(bytes, (byte) c);
        return bytes;
    }

    /** What MOVE stores for an item with the content of {@code from}. */
    static byte[] moved(Field from, DataType to) {
        Field field = empty(to);
        Move.move(State.copy(from), field);
        return field.bytes();
    }

    /** What MOVE stores for a literal. */
    static byte[] movedLiteral(Field literal, DataType to) {
        Field field = empty(to);
        Move.moveLiteral(literal, field);
        return field.bytes();
    }

    /** The text from the left, cut or filled up with spaces, as VALUE does it. */
    static byte[] fromTheLeft(byte[] text, DataType to) {
        Field field = empty(to);
        Move.placeText(Field.of(new AlphanumericLiteral(Bytes.ascii(text))), field);
        return field.bytes();
    }

    /** The text up to the right end, cut or filled up in front. */
    static byte[] upToTheRight(byte[] text, DataType to, char filler) {
        byte[] bytes = filled(to, filler);
        int count = Math.min(text.length, bytes.length);
        System.arraycopy(text, text.length - count, bytes, bytes.length - count, count);
        return bytes;
    }

    /** The number, rounded to the decimal places of the item. */
    static byte[] rounded(Field from, NumericType to) {
        Field field = empty(to);
        Arithmetic.store(Optional.of(Numbers.read(State.copy(from))), field, true, false);
        return field.bytes();
    }

    /** What arrives when the pictures are not equal. A picture with one more digit in front is on the way. */
    static byte[] throughAnotherPicture(Field from, NumericType type) {
        NumericType longer = new NumericType(type.digits() + 1, type.scale(), type.signed());
        return moved(new Field(moved(from, longer), 0, longer), type);
    }

    /** The same bytes with another one in the last place. */
    static byte[] withLast(byte[] bytes, int last) {
        byte[] changed = bytes.clone();
        changed[changed.length - 1] = (byte) last;
        return changed;
    }

    static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    static boolean isText(DataType type) {
        return type instanceof AlphanumericType;
    }
}
