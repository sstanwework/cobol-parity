package cobolparity.ir;

/**
 * One side of a comparison. A text stands beside an item only. {@code SPACE} is a text of one space here, and
 * {@code ZERO} is the number 0 or a text of as many zeros as the item beside it has characters.
 */
public sealed interface Comparand permits Expression, AlphanumericLiteral {}
