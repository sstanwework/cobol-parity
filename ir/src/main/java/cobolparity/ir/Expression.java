package cobolparity.ir;

/** Something that arithmetic works out. */
public sealed interface Expression permits NumericLiteral, DataReference, Negation, Operation {}
