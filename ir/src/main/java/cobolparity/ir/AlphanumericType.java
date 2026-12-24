package cobolparity.ir;

/**
 * {@code PIC X(length)}, or a reference modification.
 *
 * @param length the number of characters. At least one for an item; a reference modification can have none
 */
public record AlphanumericType(int length) implements DataType {
    public AlphanumericType {
        if (length < 0) {
            throw new IllegalArgumentException("length " + length);
        }
    }
}
