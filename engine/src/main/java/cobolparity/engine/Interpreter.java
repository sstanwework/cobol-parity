package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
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
import java.io.IOException;
import java.io.OutputStream;

/** Runs a program by going through its steps. */
public final class Interpreter {
    /** The exit code of a run that ends normally, with or without STOP RUN. */
    private static final int NORMAL_EXIT = 0;

    private final WorkingStorage storage;
    private final Calculator calculator;
    private final Conditions conditions;
    private final OutputStream stdout;
    private final RunObserver observer;
    private final Steps steps;
    /** The step that comes next. */
    private int position;

    private Interpreter(Program program, OutputStream stdout, RunObserver observer) {
        this.storage = new WorkingStorage(program.workingStorage());
        this.calculator = new Calculator(storage, observer);
        this.conditions = new Conditions(storage, calculator);
        this.stdout = stdout;
        this.observer = observer;
        this.steps = Steps.of(program);
    }

    /**
     * Runs a program to its end and flushes its output.
     *
     * @param stdout receives exactly the bytes the program writes to standard output
     * @return the exit code of the run
     * @throws IOException if {@code stdout} cannot be written
     */
    public static int run(Program program, OutputStream stdout) throws IOException {
        return observe(program, stdout, RunObserver.NONE).exitCode();
    }

    /**
     * Runs a program like {@link #run}, for a caller that wants to see more than its output.
     *
     * @throws IOException if {@code stdout} cannot be written
     */
    public static FinishedRun observe(Program program, OutputStream stdout, RunObserver observer)
            throws IOException {
        Interpreter run = new Interpreter(program, stdout, observer);
        for (DataItem item : program.workingStorage()) {
            observer.started(item, run.storage.field(new DataReference(item.name())));
        }
        run.goThroughSteps();
        stdout.flush();
        return new FinishedRun(NORMAL_EXIT, run.storage.bytes());
    }

    private void goThroughSteps() throws IOException {
        while (position < steps.end()) {
            Step step = steps.get(position);
            position++;
            switch (step) {
                case Step.Show(Display statement) -> {
                    observer.beforeStatement(statement);
                    display(statement);
                }
                case Step.Copy(Move statement) -> {
                    observer.beforeStatement(statement);
                    move(statement);
                }
                case Step.Begin(Statement statement) -> observer.beforeStatement(statement);
                case Step.Calculate calculation -> {
                    observer.beforeStatement(calculation.statement());
                    boolean sizeError = calculator.execute(calculation.statement());
                    position = sizeError ? calculation.onSizeError() : calculation.notOnSizeError();
                }
                case Step.Unless test -> {
                    if (!conditions.holds(test.condition())) {
                        position = test.otherwise();
                    }
                }
                case Step.Jump jump -> position = jump.to();
                case Step.Stop(StopRun statement) -> {
                    observer.beforeStatement(statement);
                    position = steps.end();
                }
            }
        }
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
}
