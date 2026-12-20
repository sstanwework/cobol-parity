package cobolparity.ir;

/**
 * Something that is true or false at the moment a statement asks. Everything that a program can leave out is in its
 * place: {@code A = 5 OR 6} has two complete relations.
 */
public sealed interface Condition permits Relation, ClassCondition, Not, AllOf, AnyOf, Constant {}
