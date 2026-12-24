package cobolparity.ir;

/**
 * An item with items below it. It moves its bytes without converting them, and otherwise counts as text.
 *
 * @param length the number of bytes of one occurrence, at least one
 */
public record GroupType(int length) implements DataType {
    public GroupType {
        if (length < 1) {
            throw new IllegalArgumentException("length " + length);
        }
    }
}
