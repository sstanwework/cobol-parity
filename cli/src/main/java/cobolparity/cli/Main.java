package cobolparity.cli;

import cobolparity.engine.Interpreter;
import cobolparity.engine.RunStoppedException;
import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.ir.Program;
import cobolparity.oracle.Comparison;
import cobolparity.oracle.LimitedOutput;
import cobolparity.oracle.Oracle;
import cobolparity.oracle.OracleException;
import cobolparity.oracle.RejectedByOracleException;
import java.io.BufferedOutputStream;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Entry point of the command line. */
public final class Main {
    private static final String USAGE =
            """
            usage: cobol-parity run <file>    run a COBOL program
                   cobol-parity diff <file>   run it on GnuCOBOL too, and compare byte for byte
                   cobol-parity fuzz --start-seed S --count N
                                              compare N generated programs, from seed S on
                   cobol-parity replay --seed S
                                              compare the generated program of seed S
                   cobol-parity shrink --seed S
                                              reduce it while it still fails in the same way
                   cobol-parity coverage --start-seed S --count N
                                              count the generated programs that exercise each rule

            run and diff also take --max-steps behind the file, and stop a run that needs more steps.
            The last four also take --size, the largest number of statements in a program, and
            --profile realistic for long programs that have no extra weight on rare rules.

            run returns the program's exit code. The others return 0 if both sides are identical and
            1 if they differ. All return 2 if they could not do their job, or had to stop a run.
            """;

    private static final int IDENTICAL = 0;
    private static final int DIFFERENT = 1;
    private static final int FAILED = 2;

    private Main() {}

    public static void main(String[] args) {
        // Not System.out: program output is bytes, and nothing may convert them.
        OutputStream stdout = new BufferedOutputStream(new FileOutputStream(FileDescriptor.out));
        System.exit(execute(args, stdout, System.err));
    }

    /** Carries out one command and returns the exit code. */
    static int execute(String[] args, OutputStream stdout, PrintStream stderr) {
        if (args.length > 0 && GeneratedPrograms.isCommand(args[0])) {
            return generatedPrograms(args, stdout, stderr);
        }
        boolean hasLimit = args.length == 4 && args[2].equals("--max-steps");
        if (!(args.length == 2 || hasLimit) || !(args[0].equals("run") || args[0].equals("diff"))) {
            stderr.print(USAGE);
            return FAILED;
        }
        String file = args[1];
        long maxSteps = Interpreter.DEFAULT_MAX_STEPS;
        if (hasLimit) {
            if (!args[3].matches("[1-9][0-9]{0,17}")) {
                stderr.println("--max-steps needs a whole number of at least 1, not " + args[3]);
                return FAILED;
            }
            maxSteps = Long.parseLong(args[3]);
        }
        byte[] source;
        try {
            source = Files.readAllBytes(Path.of(file));
        } catch (IOException | InvalidPathException e) {
            stderr.println("cannot read " + file + ": " + e);
            return FAILED;
        }
        try {
            return args[0].equals("run") ? run(source, stdout, maxSteps) : diff(source, stdout, maxSteps);
        } catch (UnsupportedFeatureException | RunStoppedException | LimitedOutput.Exceeded e) {
            stderr.println(file + ": " + e.getMessage());
        } catch (OracleException e) {
            stderr.println(e.getMessage());
        } catch (IOException e) {
            stderr.println("cannot write standard output: " + e.getMessage());
        }
        return FAILED;
    }

    private static int generatedPrograms(String[] args, OutputStream stdout, PrintStream stderr) {
        try {
            return GeneratedPrograms.execute(args, stdout) ? DIFFERENT : IDENTICAL;
        } catch (IllegalArgumentException e) {
            stderr.println(e.getMessage());
            stderr.print(USAGE);
        } catch (OracleException e) {
            stderr.println(e.getMessage());
        } catch (IOException e) {
            stderr.println("cannot write: " + e.getMessage());
        }
        return FAILED;
    }

    private static int run(byte[] source, OutputStream stdout, long maxSteps) throws IOException {
        Program program = Frontend.compile(source);
        return Interpreter.run(program, stdout, maxSteps);
    }

    private static int diff(byte[] source, OutputStream stdout, long maxSteps) throws IOException {
        String report;
        int exitCode;
        try {
            Comparison comparison = Comparison.of(Oracle.open(), source, maxSteps);
            report = comparison.report();
            exitCode = comparison.identical() ? IDENTICAL : DIFFERENT;
        } catch (RejectedByOracleException e) {
            // Only we accept the program, which is a difference like any other.
            report = "different\n" + e.getMessage() + "\n";
            exitCode = DIFFERENT;
        }
        stdout.write(report.getBytes(StandardCharsets.UTF_8));
        stdout.flush();
        return exitCode;
    }
}
