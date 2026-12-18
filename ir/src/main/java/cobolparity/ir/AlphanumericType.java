package cobolparity.ir;

/**
 * {@code PIC X(length)}.
 *
 * @param length the number of characters, at least one
 */
public record AlphanumericType(int length) implements DataType {
    public AlphanumericType {
        if (length < 1) {
            throw new IllegalArgumentException("length " + length);
        }
    }
}
