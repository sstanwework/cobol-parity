package cobolparity.oracle.fuzz;

import cobolparity.engine.FinishedRun;
import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.engine.RunStoppedException;
import cobolparity.frontend.Frontend;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.oracle.BatchResult;
import cobolparity.oracle.HexDiff;
import cobolparity.oracle.LimitedOutput;
import cobolparity.oracle.Oracle;
import cobolparity.oracle.ProgramResult;
import cobolparity.oracle.fuzz.Finding.Kind;
import cobolparity.oracle.generator.ProgramGenerator;
import cobolparity.oracle.generator.SourceProgram;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/** Runs programs on our side and on GnuCOBOL, and compares everything that can be seen. */
final class SideBySide implements Judge {
    private static final BatchResult NOT_RUN = new BatchResult("not given to GnuCOBOL\n", Optional.empty());

    private final Oracle oracle;

    SideBySide(Oracle oracle) {
        this.oracle = oracle;
    }

    @Override
    public List<Optional<Finding>> judge(List<SourceProgram> programs) {
        return run(programs).stream().map(Trial::finding).toList();
    }

    /**
     * Runs the programs on our side first, and then all that our side did not stop in one batch with GnuCOBOL, each in
     * its two builds.
     */
    List<Trial> run(List<SourceProgram> programs) {
        List<OurRun> ours = programs.stream().map(program -> runOurs(program.source())).toList();
        List<byte[]> sources = new ArrayList<>();
        for (int i = 0; i < programs.size(); i++) {
            if (!ours.get(i).isStopped()) {
                sources.add(programs.get(i).source());
                sources.add(programs.get(i).sourceWithStorageShown());
            }
        }
        Iterator<BatchResult> results = oracle.compileAndRunAll(sources).iterator();
        List<Trial> trials = new ArrayList<>();
        for (int i = 0; i < programs.size(); i++) {
            OurRun run = ours.get(i);
            BatchResult reference = run.isStopped() ? NOT_RUN : results.next();
            BatchResult withStorage = run.isStopped() ? NOT_RUN : results.next();
            Optional<Finding> finding =
                    run.finding().or(() -> compare(run.ended().orElseThrow(), reference, withStorage));
            trials.add(new Trial(programs.get(i), run.ended(), reference, withStorage, finding));
        }
        return trials;
    }

    /**
     * A run on our side.
     *
     * @param ended what it did, if it got to its end
     * @param finding why it did not, otherwise
     */
    record OurRun(Optional<Trial.Ours> ended, Optional<Finding> finding) {
        boolean isStopped() {
            return finding.filter(reason -> reason.kind() == Kind.STOPPED_ON_OUR_SIDE).isPresent();
        }
    }

    static OurRun runOurs(byte[] source) {
        LimitedOutput stdout = new LimitedOutput();
        try {
            FinishedRun run = Interpreter.observe(
                    Frontend.compile(source), stdout, RunObserver.NONE, ProgramGenerator.MOST_STEPS);
            ProgramResult result = new ProgramResult(stdout.toByteArray(), run.exitCode());
            return new OurRun(Optional.of(new Trial.Ours(result, run.workingStorage())), Optional.empty());
        } catch (UnsupportedFeatureException e) {
            return failed(Kind.REJECTED_BY_FRONT_END, withoutDetails(e.diagnostic().construct()), e.getMessage());
        } catch (RunStoppedException | LimitedOutput.Exceeded e) {
            return failed(Kind.STOPPED_ON_OUR_SIDE, withoutDetails(e.getMessage()), e.getMessage());
        } catch (RuntimeException e) {
            StackTraceElement origin = e.getStackTrace()[0];
            String signature = e.getClass().getName() + " in " + origin.getClassName() + "." + origin.getMethodName();
            return failed(Kind.FAILED_ON_OUR_SIDE, signature, e + "\nat " + origin);
        } catch (IOException e) {
            throw new UncheckedIOException("writing to memory failed", e);
        }
    }

    private static OurRun failed(Kind kind, String signature, String explanation) {
        return new OurRun(Optional.empty(), finding(kind, signature, explanation));
    }

    /** Compares our side with GnuCOBOL's two builds. */
    static Optional<Finding> compare(Trial.Ours ours, BatchResult reference, BatchResult withStorage) {
        for (BatchResult result : List.of(reference, withStorage)) {
            if (result.run().isEmpty() && !result.stopped()) {
                String error = firstError(result.compilerMessages());
                return finding(Kind.NOT_COMPILED_BY_GNUCOBOL, withoutDetails(error), result.compilerMessages());
            }
        }
        if (reference.stopped() || withStorage.stopped()) {
            return finding(Kind.NOT_ENDED_BY_GNUCOBOL, "", "cobol-parity ends with exit code "
                    + ours.result().exitCode() + " after " + ours.result().stdout().length + " bytes of output");
        }
        for (BatchResult result : List.of(reference, withStorage)) {
            Optional<String> warning = result.cCompilerWarnings().stream().findFirst();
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

    /** Drops names, numbers, file names and quoted text, which change from one program to the next. */
    private static String withoutDetails(String message) {
        return message.replaceAll("^\\S+: (?=error:|warning:)", "")
                .replaceAll("'[^']*'|\"[^\"]*\"|\u2018[^\u2019]*\u2019", "'?'")
                .replaceAll("[A-Za-z()-]*[0-9][A-Za-z0-9()-]*", "#");
    }
}
