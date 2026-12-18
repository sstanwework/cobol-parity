package cobolparity.oracle.fuzz;

import cobolparity.engine.FinishedRun;
import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.oracle.BatchResult;
import cobolparity.oracle.HexDiff;
import cobolparity.oracle.Oracle;
import cobolparity.oracle.ProgramResult;
import cobolparity.oracle.fuzz.Finding.Kind;
import cobolparity.oracle.generator.SourceProgram;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Runs programs on GnuCOBOL and on our side, and compares everything that can be seen. */
final class SideBySide implements Judge {
    private final Oracle oracle;

    SideBySide(Oracle oracle) {
        this.oracle = oracle;
    }

    @Override
    public List<Optional<Finding>> judge(List<SourceProgram> programs) {
        return run(programs).stream().map(Trial::finding).toList();
    }

    /** Runs the programs in one batch, each in its two builds. */
    List<Trial> run(List<SourceProgram> programs) {
        List<byte[]> sources = new ArrayList<>();
        for (SourceProgram program : programs) {
            sources.add(program.source());
            sources.add(program.sourceWithStorageShown());
        }
        List<BatchResult> results = oracle.compileAndRunAll(sources);
        List<Trial> trials = new ArrayList<>();
        for (int i = 0; i < programs.size(); i++) {
            trials.add(trial(programs.get(i), sources.get(2 * i), results.get(2 * i), results.get(2 * i + 1)));
        }
        return trials;
    }

    private static Trial trial(SourceProgram program, byte[] source, BatchResult reference, BatchResult withStorage) {
        Trial.Ours ours;
        try {
            ours = runOurs(source);
        } catch (UnsupportedFeatureException e) {
            Finding finding = new Finding(
                    Kind.REJECTED_BY_FRONT_END, withoutDetails(e.diagnostic().construct()), e.getMessage() + "\n");
            return new Trial(program, Optional.empty(), reference, withStorage, Optional.of(finding));
        } catch (RuntimeException e) {
            StackTraceElement origin = e.getStackTrace()[0];
            String signature = e.getClass().getName() + " in " + origin.getClassName() + "." + origin.getMethodName();
            Finding finding = new Finding(Kind.FAILED_ON_OUR_SIDE, signature, e + "\nat " + origin + "\n");
            return new Trial(program, Optional.empty(), reference, withStorage, Optional.of(finding));
        }
        return new Trial(program, Optional.of(ours), reference, withStorage, compare(ours, reference, withStorage));
    }

    private static Trial.Ours runOurs(byte[] source) {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        try {
            FinishedRun run = Interpreter.observe(Frontend.compile(source), stdout, RunObserver.NONE);
            return new Trial.Ours(new ProgramResult(stdout.toByteArray(), run.exitCode()), run.workingStorage());
        } catch (IOException e) {
            throw new UncheckedIOException("writing to memory failed", e);
        }
    }

    /** Compares our side with GnuCOBOL's two builds. */
    static Optional<Finding> compare(Trial.Ours ours, BatchResult reference, BatchResult withStorage) {
        for (BatchResult result : List.of(reference, withStorage)) {
            if (result.run().isEmpty()) {
                String error = firstError(result.compilerMessages());
                return finding(Kind.NOT_COMPILED_BY_GNUCOBOL, withoutDetails(error), result.compilerMessages());
            }
        }
        for (BatchResult result : List.of(reference, withStorage)) {
            Optional<String> warning = cCompilerWarnings(result.compilerMessages()).stream().findFirst();
            if (warning.isPresent()) {
                return finding(Kind.C_COMPILER_WARNING, withoutDetails(warning.get()), result.compilerMessages());
            }
        }
        ProgramResult expected = reference.run().get();
        ProgramResult shown = withStorage.run().get();
        // The second build writes what the first one writes, and then the storage.
        int length = expected.stdout().length;
        byte[] shownOutput = Arrays.copyOf(shown.stdout(), Math.min(length, shown.stdout().length));
        if (shown.exitCode() != expected.exitCode()
                || !Arrays.equals(shownOutput, expected.stdout())
                || shown.stdout().length != length + ours.storage().length) {
            return finding(Kind.GNUCOBOL_BUILDS_DIFFER, "", "exit codes " + expected.exitCode() + " and "
                    + shown.exitCode() + ", " + length + " and " + shown.stdout().length + " bytes of output, "
                    + ours.storage().length + " bytes of storage\n"
                    + (Arrays.equals(shownOutput, expected.stdout())
                            ? ""
                            : HexDiff.describe(expected.stdout(), shownOutput)));
        }
        if (expected.exitCode() != ours.result().exitCode()) {
            return finding(Kind.EXIT_CODE, "", "GnuCOBOL " + expected.exitCode() + ", cobol-parity "
                    + ours.result().exitCode() + "\n");
        }
        if (!Arrays.equals(expected.stdout(), ours.result().stdout())) {
            return finding(Kind.OUTPUT, "", HexDiff.describe(expected.stdout(), ours.result().stdout()));
        }
        byte[] storage = storage(ours, shown);
        if (!Arrays.equals(storage, ours.storage())) {
            return finding(Kind.STORED_BYTES, "", HexDiff.describe(storage, ours.storage()));
        }
        return Optional.empty();
    }

    /** GnuCOBOL's storage: the end of what the second build writes, as long as our storage is. */
    static byte[] storage(Trial.Ours ours, ProgramResult shown) {
        int from = Math.max(0, shown.stdout().length - ours.storage().length);
        return Arrays.copyOfRange(shown.stdout(), from, shown.stdout().length);
    }

    private static Optional<Finding> finding(Kind kind, String signature, String explanation) {
        return Optional.of(new Finding(
                kind, signature, explanation.endsWith("\n") ? explanation : explanation + "\n"));
    }

    private static String firstError(String messages) {
        return messages.lines().filter(line -> line.contains("error:")).findFirst().orElse("no error message");
    }

    /**
     * The warnings that are about generated C code, not about the COBOL program. The one about
     * _FORTIFY_SOURCE comes with every build and means nothing.
     */
    static List<String> cCompilerWarnings(String messages) {
        return messages.lines()
                .filter(line -> line.contains("warning:"))
                .filter(line -> !line.startsWith("prog.cbl:"))
                .filter(line -> !line.contains("\"_FORTIFY_SOURCE\" redefined"))
                .toList();
    }

    /** Drops names, numbers, file names and quoted text, which change from one program to the next. */
    private static String withoutDetails(String message) {
        return message.replaceAll("^\\S+: (?=error:|warning:)", "")
                .replaceAll("'[^']*'|\"[^\"]*\"|\u2018[^\u2019]*\u2019", "'?'")
                .replaceAll("[A-Za-z()-]*[0-9][A-Za-z0-9()-]*", "#");
    }
}
