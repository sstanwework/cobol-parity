package cobolparity.engine;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Condition;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;

/**
 * One entry in the list that a run goes through. It goes on with the next one, unless the step says something else.
 * Numbers such as {@code to} are positions in the list, and one behind the last step ends the run.
 */
sealed interface Step {
    record Show(Display statement) implements Step {}

    record Copy(Move statement) implements Step {}

    /** A statement begins that has other steps behind this one, or that does nothing. */
    record Begin(Statement statement) implements Step {}

    /** Calculates and stores, and goes on with one of the two SIZE ERROR phrases, or behind them. */
    record Calculate(ArithmeticStatement statement, int onSizeError, int notOnSizeError) implements Step {}

    /** Goes on with {@code otherwise} if the condition is false. */
    record Unless(Condition condition, int otherwise) implements Step {}

    record Jump(int to) implements Step {}

    /** Ends the run. */
    record Stop(StopRun statement) implements Step {}
}
