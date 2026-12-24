package cobolparity.runtime;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataType;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

/**
 * A view over the bytes of one data item or literal. It keeps no value of its own: two fields over
 * the same bytes always agree.
 */
public final class Field {
    private final byte[] storage;
    private final int offset;
    private final DataType type;

    /**
     * @param storage the array the item lives in; the field reads and writes it directly
     * @param offset where the item starts
     * @param type how long the item is and how its bytes are read. Only a reference modification can have length 0
     */
    public Field(byte[] storage, int offset, DataType type) {
        Objects.checkFromIndexSize(offset, type.length(), storage.length);
        this.storage = storage;
        this.offset = offset;
        this.type = type;
    }

    /** The field an alphanumeric literal stands for. The literal has at least one character. */
    public static Field of(AlphanumericLiteral literal) {
        // One char per source byte, so this gives the source bytes back.
        byte[] text = literal.value().getBytes(StandardCharsets.ISO_8859_1);
        return new Field(text, 0, new AlphanumericType(text.length));
    }

    /**
     * The field a numeric literal stands for. It is signed when the literal is written with a sign. Decimal places
     * without a digit get a zero.
     */
    public static Field of(NumericLiteral literal) {
        String all = "0".repeat(Math.max(0, literal.scale() - literal.digits().length())) + literal.digits();
        byte[] digits = all.getBytes(StandardCharsets.ISO_8859_1);
        if (literal.sign() == NumericLiteral.Sign.MINUS) {
            SignedDigits.markNegative(digits);
        }
        boolean signed = literal.sign() != NumericLiteral.Sign.NONE;
        return new Field(digits, 0, new NumericType(digits.length, literal.scale(), signed));
    }

    public DataType type() {
        return type;
    }

    /** A copy of the field's bytes. */
    public byte[] bytes() {
        return Arrays.copyOfRange(storage, offset, offset + type.length());
    }

    /** Whether the two fields share at least one byte. */
    public boolean overlaps(Field other) {
        return storage == other.storage
                && type.length() > 0
                && other.type.length() > 0
                && offset < other.offset + other.type.length()
                && other.offset < offset + type.length();
    }

    /** Whether the two fields are the same item: the same first byte and the same type. */
    public boolean isSameAs(Field other) {
        return storage == other.storage && offset == other.offset && type.equals(other.type);
    }

    /** Replaces all of the field's bytes. Outside the runtime only a copy of storage should be written to. */
    public void store(byte[] bytes) {
        if (bytes.length != type.length()) {
            throw new IllegalArgumentException(bytes.length + " bytes for a field of " + type.length());
        }
        System.arraycopy(bytes, 0, storage, offset, bytes.length);
    }

    /** Replaces the field's last byte. */
    void storeLast(byte last) {
        storage[offset + type.length() - 1] = last;
    }
}
