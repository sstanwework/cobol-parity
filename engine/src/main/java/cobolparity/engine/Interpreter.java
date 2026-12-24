package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Condition;
import cobolparity.ir.Count;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Initialize;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operand;
import cobolparity.ir.ProcedureReference;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Times;
import cobolparity.runtime.DisplayText;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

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
    private final Program program;
    private final LiteralRegisters literals;
    private final OpenPerforms performs;
    /** How many passes are left for each loop with TIMES. */
    private final long[] counters;
    private final long maxSteps;
    /** The step that comes next. */
    private int position;
    /** Where the run goes on, as an observer sees it. */
    private int here;
    /** The line of the last statement that has begun. */
    private int line;

    private Interpreter(Program program, OutputStream stdout, RunObserver observer, long maxSteps) {
        this(
                program,
                Steps.of(program),
                new WorkingStorage(program.workingStorage()),
                new LiteralRegisters(),
                stdout,
                observer,
                maxSteps);
    }

    private Interpreter(
            Program program,
            Steps steps,
            WorkingStorage storage,
            LiteralRegisters literals,
            OutputStream stdout,
            RunObserver observer,
            long maxSteps) {
        this.program = program;
        this.steps = steps;
        this.storage = storage;
        this.literals = literals;
        this.calculator = new Calculator(storage, literals, observer);
        this.conditions = new Conditions(storage, calculator);
        this.performs = new OpenPerforms(List.of());
        this.counters = new long[steps.counters()];
        this.stdout = stdout;
        this.observer = observer;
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
        return start(program, stdout, observer, maxSteps).finish();
    }

    /** A run that has not done anything yet, for an observer that needs to ask it something on the way. */
    public static Interpreter start(Program program, OutputStream stdout, RunObserver observer, long maxSteps) {
        return new Interpreter(program, stdout, observer, maxSteps);
    }

    /**
     * Goes through the program to its end, as {@link #observe} does it.
     *
     * @throws IOException if the output cannot be written
     */
    public FinishedRun finish() throws IOException {
        storage.forEachRecord(observer::started);
        return goToTheEnd();
    }

    private FinishedRun goToTheEnd() throws IOException {
        try {
            goThroughSteps();
            here = position;
        } catch (RunStoppedException e) {
            stdout.flush();
            throw e;
        }
        stdout.flush();
        return new FinishedRun(NORMAL_EXIT, storage.bytes());
    }

    // What an observer can ask

    /**
     * How the run goes on from here: with what is about to happen, or behind what has just been done. In the middle of
     * a MOVE, a DISPLAY or a calculation, that is the statement itself.
     */
    public Detour now() {
        return new Detour(
                here, storage.bytes(), performs.all(), Arrays.stream(counters).boxed().toList());
    }

    /**
     * Goes another way from here. This run does not change.
     *
     * @param stdout receives what is written from here on
     * @param maxSteps how many steps this can take
     * @throws IOException if {@code stdout} cannot be written
     * @throws RunStoppedException if it would go on for longer, or if too many PERFORMs are open
     */
    public FinishedRun goOn(Detour detour, OutputStream stdout, long maxSteps) throws IOException {
        Interpreter other = new Interpreter(
                program,
                steps,
                new WorkingStorage(program.workingStorage(), detour.storage()),
                literals.copy(),
                stdout,
                RunObserver.NONE,
                maxSteps);
        detour.performs().forEach(other.performs::open);
        Arrays.setAll(other.counters, counter -> detour.counters().get(counter));
        other.position = detour.position();
        other.line = line;
        return other.goToTheEnd();
    }

    /** The position where a statement of the program starts. */
    public int startOf(Statement statement) {
        return steps.start(statement);
    }

    /** The position behind a statement of the program and everything inside of it. */
    public int behind(Statement statement) {
        return steps.behind(statement);
    }

    /** The position where a paragraph or section starts. */
    public int startOf(ProcedureReference procedure) {
        return steps.start(procedure);
    }

    /** The position where a paragraph or section ends. A PERFORM can return from there. */
    public int endOf(ProcedureReference procedure) {
        return steps.end(procedure);
    }

    /** The position behind the last step, where the run ends. */
    public int end() {
        return steps.end();
    }

    private void goThroughSteps() throws IOException {
        for (long done = 0; position < steps.end(); done++) {
            if (done == maxSteps) {
                throw RunStoppedException.tooManySteps(maxSteps, line);
            }
            Step step = steps.get(position);
            here = position;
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
                case Step.Clear(Initialize statement) -> {
                    begin(statement);
                    statement.items().forEach(storage::initialize);
                }
                case Step.Begin(Statement statement) -> begin(statement);
                case Step.Calculate calculation -> {
                    begin(calculation.statement());
                    boolean sizeError = calculator.execute(calculation.statement());
                    position = sizeError ? calculation.onSizeError() : calculation.notOnSizeError();
                    here = position;
                    observer.calculated(calculation.statement(), sizeError);
                }
                case Step.When test -> {
                    if (holds(test.condition(), test.line())) {
                        position = test.to();
                    }
                }
                case Step.Unless test -> {
                    if (!holds(test.condition(), test.line())) {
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
                case Step.SetCounter(int counter, Times loop) -> {
                    counters[counter] = Numbers.readInteger(field(loop.count()));
                    here = position;
                    observer.counted(loop, counter);
                }
                case Step.CountDown loop -> {
                    observer.beforeTest(loop.loop(), loop.counter());
                    if (counters[loop.counter()] > 0) {
                        counters[loop.counter()]--;
                    } else {
                        position = loop.behind();
                    }
                }
                case Step.Open perform -> {
                    OpenPerform open = new OpenPerform(perform.statement(), perform.to(), perform.end(), position);
                    performs.open(open);
                    position = perform.to();
                    here = position;
                    observer.opened(open);
                }
                case Step.End end -> {
                    observer.atEnd(here);
                    position = performs.next(here);
                }
                case Step.Stop(StopRun statement) -> {
                    begin(statement);
                    position = steps.end();
                }
            }
        }
    }

    private void begin(Statement statement) {
        line = statement.line();
        storage.at(line);
        observer.beforeStatement(statement);
    }

    /** @param line the line of the statement that the condition belongs to */
    private boolean holds(Condition condition, int line) {
        storage.at(line);
        observer.beforeTest(condition);
        return conditions.holds(condition);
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

    /**
     * Stores into the receivers from left to right. The sender is found once, and its bytes are read again for each
     * receiver, which can be the sender too. A receiver is found when the ones in front of it have been stored.
     *
     * <p>Some senders are copied before the first receiver instead, as {@link WorkingStorage#copiesSender} says, and
     * each receiver gets that copy. Then a receiver that shares bytes with the sender does not change what the next one
     * gets, and repairing a sign while reading the copy leaves the sender as it was.
     */
    private void move(Move move) {
        Optional<Field> from = storage.find(move.sender());
        Optional<Field> copy = WorkingStorage.copiesSender(move.sender(), move.receivers().size())
                ? from.map(field -> new Field(field.bytes(), 0, field.type()))
                : Optional.empty();
        for (DataReference receiver : move.receivers()) {
            observer.beforeMove(move.sender(), receiver);
            storage.move(move.sender(), from, copy, receiver);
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
