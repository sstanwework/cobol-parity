package cobolparity.oracle;

import cobolparity.engine.Interpreter;
import cobolparity.frontend.Frontend;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;

/**
 * One program run on both sides. Nothing is trimmed or normalised: one different byte is a
 * difference.
 *
 * @param reference what GnuCOBOL produced
 * @param ours what cobol-parity produced
 */
public record Comparison(ProgramResult reference, ProgramResult ours) {

    /**
     * Runs the same source bytes on both sides, on ours first. Both sides stop a run that writes
     * {@link Batch#MOST_OUTPUT} bytes, and GnuCOBOL's side also one that takes too long.
     *
     * @param maxSteps how many steps our side can take
     * @throws cobolparity.frontend.UnsupportedFeatureException if the program is outside the subset
     * @throws cobolparity.engine.RunStoppedException if our side needs more steps. Then nothing has been compared
     * @throws LimitedOutput.Exceeded if our side writes too much. Then nothing has been compared either
     * @throws RejectedByOracleException if only GnuCOBOL refuses to compile the program
     */
    public static Comparison of(Oracle oracle, byte[] source, long maxSteps) throws RejectedByOracleException {
        ProgramResult ours = runOurs(source, maxSteps);
        return new Comparison(oracle.compileAndRun(source), ours);
    }

    private static ProgramResult runOurs(byte[] source, long maxSteps) {
        LimitedOutput stdout = new LimitedOutput();
        try {
            int exitCode = Interpreter.run(Frontend.compile(source), stdout, maxSteps);
            return new ProgramResult(stdout.toByteArray(), exitCode);
        } catch (IOException e) {
            throw new UncheckedIOException("writing to memory failed", e);
        }
    }

    public boolean identical() {
        return reference.exitCode() == ours.exitCode() && Arrays.equals(reference.stdout(), ours.stdout());
    }

    /** One line when both sides agree, otherwise every difference. Ends with a line feed. */
    public String report() {
        if (identical()) {
            return "identical: " + ours.stdout().length + " bytes of standard output, exit code "
                    + ours.exitCode() + "\n";
        }
        StringBuilder text = new StringBuilder("different\n");
        if (reference.exitCode() != ours.exitCode()) {
            text.append("exit code: GnuCOBOL ").append(reference.exitCode())
                    .append(", cobol-parity ").append(ours.exitCode()).append('\n');
        }
        if (!Arrays.equals(reference.stdout(), ours.stdout())) {
            text.append("standard output: ").append(HexDiff.describe(reference.stdout(), ours.stdout()));
        }
        return text.toString();
    }
}
