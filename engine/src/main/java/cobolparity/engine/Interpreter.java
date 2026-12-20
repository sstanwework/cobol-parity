package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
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
import java.util.List;

/** Runs a program by walking its statements in order. */
public final class Interpreter {
    /** The exit code of a run that ends normally, with or without STOP RUN. */
    private static final int NORMAL_EXIT = 0;

    private final WorkingStorage storage;
    private final Calculator calculator;
    private final Conditions conditions;
    private final OutputStream stdout;
    private final RunObserver observer;

    private Interpreter(Program program, OutputStream stdout, RunObserver observer) {
        this.storage = new WorkingStorage(program.workingStorage());
        this.calculator = new Calculator(storage, observer);
        this.conditions = new Conditions(storage, calculator);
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
        run.execute(program.statements());
        stdout.flush();
        return new FinishedRun(NORMAL_EXIT, run.storage.bytes());
    }

    /** Runs statements one after the other. Returns whether a STOP RUN ended the run on the way. */
    private boolean execute(List<Statement> statements) throws IOException {
        for (Statement statement : statements) {
            observer.beforeStatement(statement);
            boolean stopped = switch (statement) {
                case Display display -> {
                    display(display);
                    yield false;
                }
                case Move move -> {
                    move(move);
                    yield false;
                }
                case ArithmeticStatement arithmetic -> execute(arithmetic);
                case Choice choice -> execute(chosen(choice));
                case Continue nothing -> false;
                case StopRun stop -> true;
            };
            if (stopped) {
                return true;
            }
        }
        return false;
    }

    /** Calculates, then runs the SIZE ERROR phrase that applies, if there is one. */
    private boolean execute(ArithmeticStatement statement) throws IOException {
        boolean sizeError = calculator.execute(statement);
        return execute(sizeError ? statement.phrases().onSizeError() : statement.phrases().notOnSizeError());
    }

    /** The statements of the first branch that applies. The conditions behind it are not looked at. */
    private List<Statement> chosen(Choice choice) {
        for (Branch branch : choice.branches()) {
            if (conditions.holds(branch.condition())) {
                return branch.statements();
            }
        }
        return choice.otherwise();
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
