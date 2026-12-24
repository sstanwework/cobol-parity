package cobolparity.ir;

/**
 * One side of a comparison. A text stands beside an item only. {@code SPACE} is a text of one space here, and
 * {@code ZERO} is the number 0 or a text of as many zeros as the item beside it has characters. Only beside a reference
 * modification whose length is known when the program runs does {@code ZERO} stand as itself.
 */
public sealed interface Comparand permits Expression, AlphanumericLiteral, FigurativeConstant {}
