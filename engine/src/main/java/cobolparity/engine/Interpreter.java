package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Count;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operand;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.runtime.DisplayText;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.io.IOException;
import java.io.OutputStream;

/** Runs a program by going through its steps. */
public final class Interpreter {
    /** How many steps a run can take if the caller does not say it. */
    public static final long DEFAULT_MAX_STEPS = 100_000_000;

    /** The exit code of a run that ends normally, with or without STOP RUN. */
    private static final int NORMAL_EXIT = 0;

    private final WorkingStorage storage;
    private final Calculator calculator;
    private final Conditions conditions;
    private final OutputStream stdout;
    private final RunObserver observer;
    private final Steps steps;
    private final OpenPerforms performs = new OpenPerforms();
    /** How many passes are left for each loop with TIMES. */
    private final long[] counters;
    private final long maxSteps;
    /** The step that comes next. */
    private int position;
    /** The line of the last statement that has begun. */
    private int line;

    private Interpreter(Program program, OutputStream stdout, RunObserver observer, long maxSteps) {
        this.storage = new WorkingStorage(program.workingStorage());
        this.calculator = new Calculator(storage, observer);
        this.conditions = new Conditions(storage, calculator);
        this.stdout = stdout;
        this.observer = observer;
        this.steps = Steps.of(program);
        this.counters = new long[steps.counters()];
        this.maxSteps = maxSteps;
    }

    /** Runs a program with the usual limit for its steps. */
    public static int run(Program program, OutputStream stdout) throws IOException {
        return run(program, stdout, DEFAULT_MAX_STEPS);
    }

    /**
     * Runs a program to its end and flushes its output.
     *
     * @param stdout receives exactly the bytes the program writes to standard output
     * @param maxSteps how many steps the run can take. A statement takes one or a few
     * @return the exit code of the run
     * @throws IOException if {@code stdout} cannot be written
     * @throws RunStoppedException if the run would go on for longer than that, or if too many PERFORMs are open
     */
    public static int run(Program program, OutputStream stdout, long maxSteps) throws IOException {
        return observe(program, stdout, RunObserver.NONE, maxSteps).exitCode();
    }

    /** Watches a run with the usual limit for its steps. */
    public static FinishedRun observe(Program program, OutputStream stdout, RunObserver observer) throws IOException {
        return observe(program, stdout, observer, DEFAULT_MAX_STEPS);
    }

    /**
     * Runs a program like {@link #run}, for a caller that wants to see more than its output.
     *
     * @throws IOException if {@code stdout} cannot be written
     * @throws RunStoppedException if the run would take more steps than {@code maxSteps}, or if too many PERFORMs are
     *     open
     */
    public static FinishedRun observe(Program program, OutputStream stdout, RunObserver observer, long maxSteps)
            throws IOException {
        Interpreter run = new Interpreter(program, stdout, observer, maxSteps);
        for (DataItem item : program.workingStorage()) {
            observer.started(item, run.storage.field(new DataReference(item.name())));
        }
        try {
            run.goThroughSteps();
        } catch (RunStoppedException e) {
            stdout.flush();
            throw e;
        }
        stdout.flush();
        return new FinishedRun(NORMAL_EXIT, run.storage.bytes());
    }

    private void goThroughSteps() throws IOException {
        for (long done = 0; position < steps.end(); done++) {
            if (done == maxSteps) {
                throw RunStoppedException.tooManySteps(maxSteps, line);
            }
            Step step = steps.get(position);
            position++;
            switch (step) {
                case Step.Show(Display statement) -> {
                    begin(statement);
                    display(statement);
                }
                case Step.Copy(Move statement) -> {
                    begin(statement);
                    move(statement);
                }
                case Step.Begin(Statement statement) -> begin(statement);
                case Step.Calculate calculation -> {
                    begin(calculation.statement());
                    boolean sizeError = calculator.execute(calculation.statement());
                    position = sizeError ? calculation.onSizeError() : calculation.notOnSizeError();
                }
                case Step.When test -> {
                    if (conditions.holds(test.condition())) {
                        position = test.to();
                    }
                }
                case Step.Unless test -> {
                    if (!conditions.holds(test.condition())) {
                        position = test.to();
                    }
                }
                case Step.Jump jump -> position = jump.to();
                case Step.Choose choice -> {
                    int number = Numbers.readChoice(storage.field(choice.statement().number()));
                    if (number >= 1 && number <= choice.targets().size()) {
                        position = choice.targets().get(number - 1);
                    }
                }
                case Step.SetCounter loop -> counters[loop.counter()] = Numbers.readInteger(field(loop.count()));
                case Step.CountDown loop -> {
                    if (counters[loop.counter()] > 0) {
                        counters[loop.counter()]--;
                    } else {
                        position = loop.behind();
                    }
                }
                case Step.Open perform -> {
                    performs.open(perform.end(), position, perform.line());
                    position = perform.to();
                }
                case Step.End end -> position = performs.next(position - 1);
                case Step.Stop(StopRun statement) -> {
                    begin(statement);
                    position = steps.end();
                }
            }
        }
    }

    private void begin(Statement statement) {
        line = statement.line();
        observer.beforeStatement(statement);
    }

    /** Writes the operands with nothing between them, then a line feed unless NO ADVANCING. */
    private void display(Display display) throws IOException {
        for (Operand operand : display.operands()) {
            Field field = field(operand);
            observer.beforeDisplay(operand, field);
            byte[] shown = DisplayText.of(field);
            stdout.write(shown);
            observer.afterDisplay(operand, field, shown);
        }
        if (display.advancing()) {
            stdout.write('\n');
        }
    }

    /** Stores into the receivers from left to right. One of them can be the sender. */
    private void move(Move move) {
        for (DataReference receiver : move.receivers()) {
            observer.beforeMove(move.sender(), receiver);
            storage.move(move.sender(), receiver);
            observer.afterMove(move.sender(), receiver);
        }
    }

    private Field field(Operand operand) {
        return switch (operand) {
            case AlphanumericLiteral literal -> Field.of(literal);
            case NumericLiteral literal -> Field.of(literal);
            case DataReference reference -> storage.field(reference);
        };
    }

    private Field field(Count count) {
        return switch (count) {
            case NumericLiteral literal -> Field.of(literal);
            case DataReference reference -> storage.field(reference);
        };
    }
}
