package cobolparity.ir;

/** An operand of a statement. */
public sealed interface Operand permits AlphanumericLiteral, NumericLiteral, DataReference {}
