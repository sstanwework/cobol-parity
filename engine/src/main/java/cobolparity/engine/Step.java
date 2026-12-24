package cobolparity.engine;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Condition;
import cobolparity.ir.Display;
import cobolparity.ir.GoToDepending;
import cobolparity.ir.Initialize;
import cobolparity.ir.Move;
import cobolparity.ir.Perform;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Times;
import java.util.List;

/**
 * One entry in the list that a run goes through. It goes on with the next one, unless the step says something else.
 * Numbers such as {@code to} are positions in the list, and one behind the last step ends the run.
 */
sealed interface Step {
    record Show(Display statement) implements Step {}

    record Copy(Move statement) implements Step {}

    record Clear(Initialize statement) implements Step {}

    /** A statement begins that has other steps behind this one, or that does nothing. */
    record Begin(Statement statement) implements Step {}

    /** Calculates and stores, and goes on with one of the two SIZE ERROR phrases, or behind them. */
    record Calculate(ArithmeticStatement statement, int onSizeError, int notOnSizeError) implements Step {}

    /** Goes on with {@code to} if the condition is true. @param line the line of the statement it belongs to */
    record When(Condition condition, int line, int to) implements Step {}

    /** Goes on with {@code to} if the condition is false. @param line the line of the statement it belongs to */
    record Unless(Condition condition, int line, int to) implements Step {}

    record Jump(int to) implements Step {}

    /** Reads the number and goes on with the target that has it, if there is one. */
    record Choose(GoToDepending statement, List<Integer> targets) implements Step {}

    /** Reads the count of a loop. @param counter the number of the counter that belongs to the loop */
    record SetCounter(int counter, Times loop) implements Step {}

    /** Counts down by one, or goes on with {@code behind} if nothing is left. */
    record CountDown(int counter, Times loop, int behind) implements Step {}

    /**
     * Goes on with {@code to}, and comes back when the run gets to {@code end}.
     *
     * @param end the position of an {@link End}
     */
    record Open(Perform statement, int to, int end) implements Step {}

    /** The end of a paragraph or section. Goes back if the newest open PERFORM waits for it. */
    record End() implements Step {}

    /** Ends the run. */
    record Stop(StopRun statement) implements Step {}
}
