package cobolparity.ir;

/** A PROCEDURE DIVISION statement. */
public sealed interface Statement permits Display, Move, ArithmeticStatement, StopRun {
    /** The 1-based source line of the statement's verb. */
    int line();
}
