package cobolparity.ir;

/**
 * What can stand in front of {@code TIMES}: a whole literal that is not negative, or an item without decimal places.
 */
public sealed interface Count permits NumericLiteral, DataReference {}
