package cobolparity.ir;

/** What a picture says about an elementary item: how many bytes it has and how to read them. */
public sealed interface DataType permits AlphanumericType, NumericType {
    /** The number of bytes an item of this type takes in storage. */
    int length();
}
