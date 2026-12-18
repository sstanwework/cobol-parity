package cobolparity.ir;

/** What MOVE can take as its sending operand. */
public sealed interface Sender permits AlphanumericLiteral, NumericLiteral, FigurativeConstant, DataReference {}
