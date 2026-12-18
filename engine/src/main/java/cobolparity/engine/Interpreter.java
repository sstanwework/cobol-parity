package cobolparity.engine;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Display;
import cobolparity.ir.Operand;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Runs a program by walking its statements in order. */
public final class Interpreter {
    /** The exit code of a run that ends normally, with or without STOP RUN. */
    private static final int NORMAL_EXIT = 0;

    private final OutputStream stdout;

    private Interpreter(OutputStream stdout) {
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
        int exitCode = new Interpreter(stdout).execute(program);
        stdout.flush();
        return exitCode;
    }

    private int execute(Program program) throws IOException {
        for (Statement statement : program.statements()) {
            switch (statement) {
                case Display display -> display(display);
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
            stdout.write(bytes(operand));
        }
        if (display.advancing()) {
            stdout.write('\n');
        }
    }

    private static byte[] bytes(Operand operand) {
        return switch (operand) {
            // One char per source byte, so this gives the source bytes back.
            case AlphanumericLiteral literal -> literal.value().getBytes(StandardCharsets.ISO_8859_1);
        };
    }
}
