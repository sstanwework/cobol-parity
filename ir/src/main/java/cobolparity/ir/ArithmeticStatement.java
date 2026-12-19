package cobolparity.ir;

/** A statement that calculates and stores results in numeric items. */
public sealed interface ArithmeticStatement extends Statement permits Update, Compute {
    /** What to do when a result cannot be stored, and when all of them can. */
    SizeErrorPhrases phrases();
}
