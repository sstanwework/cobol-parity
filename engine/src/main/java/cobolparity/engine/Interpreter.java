package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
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

/** Runs a program by walking its statements in order. */
public final class Interpreter {
    /** The exit code of a run that ends normally, with or without STOP RUN. */
    private static final int NORMAL_EXIT = 0;

    private final Program program;
    private final WorkingStorage storage;
    private final OutputStream stdout;

    private Interpreter(Program program, OutputStream stdout) {
        this.program = program;
        this.storage = new WorkingStorage(program.workingStorage());
        this.stdout = stdout;
    }

    /**
     * Runs a program to its end and flushes its output.
     *
     * @param stdout receives exactly the bytes the program writes to standard output
     * @return the exit code of the run
     * @throws IOException if {@code stdout} cannot be written
     */
    public static int run(Program program, OutputStream stdout) throws IOException {
        int exitCode = new Interpreter(program, stdout).execute();
        stdout.flush();
        return exitCode;
    }

    /**
     * Runs a program like {@link #run}, for a caller that wants to see its WORKING-STORAGE. A program
     * can only show its items through DISPLAY, which does not show every byte as it is stored.
     *
     * @return the bytes of the items as the run left them, one item after the other in source order
     * @throws IOException if {@code stdout} cannot be written
     */
    public static byte[] workingStorageAfter(Program program, OutputStream stdout) throws IOException {
        Interpreter run = new Interpreter(program, stdout);
        run.execute();
        stdout.flush();
        return run.storage.bytes();
    }

    private int execute() throws IOException {
        for (Statement statement : program.statements()) {
            switch (statement) {
                case Display display -> display(display);
                case Move move -> move(move);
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
            stdout.write(DisplayText.of(field(operand)));
        }
        if (display.advancing()) {
            stdout.write('\n');
        }
    }

    /** Stores into the receivers from left to right. One of them can be the sender. */
    private void move(Move move) {
        for (DataReference receiver : move.receivers()) {
            storage.move(move.sender(), receiver);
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
