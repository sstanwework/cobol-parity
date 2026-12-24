package cobolparity.ir;

/** A PROCEDURE DIVISION statement. */
public sealed interface Statement
        permits Display, Move, Initialize, ArithmeticStatement, Choice, ControlStatement, Continue, StopRun {
    /** The 1-based source line of the statement's verb. */
    int line();
}
