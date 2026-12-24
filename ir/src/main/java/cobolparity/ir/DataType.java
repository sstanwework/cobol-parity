package cobolparity.ir;

/**
 * What an item is: text or a number, as its picture says, or a group. It says how many bytes the item has and how to
 * read them.
 */
public sealed interface DataType permits AlphanumericType, NumericType, GroupType {
    /** The number of bytes an item of this type takes in storage. */
    int length();
}
