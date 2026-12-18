package cobolparity.ir;

/** What a VALUE clause can give an item. */
public sealed interface InitialValue permits AlphanumericLiteral, NumericLiteral, FigurativeConstant {}
