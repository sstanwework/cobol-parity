package cobolparity.ir;

/** What DISPLAY can take as an operand. */
public sealed interface Operand permits AlphanumericLiteral, NumericLiteral, DataReference {}
