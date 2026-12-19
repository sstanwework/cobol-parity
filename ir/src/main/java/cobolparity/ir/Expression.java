package cobolparity.ir;

/** Something that arithmetic works out: a number, a numeric item, or an operation on two expressions. */
public sealed interface Expression permits NumericLiteral, DataReference, Operation {}
