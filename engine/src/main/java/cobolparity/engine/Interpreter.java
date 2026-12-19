package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Compute;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operand;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Update;
import cobolparity.runtime.DisplayText;
import cobolparity.runtime.Field;
import java.io.IOException;
import java.io.OutputStream;

/** Runs a program by walking its statements in order. */
public final class Interpreter {
    /** The exit code of a run that ends normally, with or without STOP RUN. */
    private static final int NORMAL_EXIT = 0;

    private final Program program;
    private final WorkingStorage storage;
    private final Calculator calculator;
    private final OutputStream stdout;
    private final RunObserver observer;

    private Interpreter(Program program, OutputStream stdout, RunObserver observer) {
        this.program = program;
        this.storage = new WorkingStorage(program.workingStorage());
        this.calculator = new Calculator(storage);
        this.stdout = stdout;
        this.observer = observer;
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
        int exitCode = run.execute();
        stdout.flush();
        return new FinishedRun(exitCode, run.storage.bytes());
    }

    private int execute() throws IOException {
        for (Statement statement : program.statements()) {
            switch (statement) {
                case Display display -> display(display);
                case Move move -> move(move);
                case Compute compute -> calculator.compute(compute);
                case Update update -> calculator.update(update);
                case StopRun stop -> {
                    return NORMAL_EXIT;
                }
            }
        }
        return NORMAL_EXIT;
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
