package cobolparity.ir;

/** Something that arithmetic works out. */
public sealed interface Expression extends Comparand permits NumericLiteral, DataReference, Negation, Operation {}
