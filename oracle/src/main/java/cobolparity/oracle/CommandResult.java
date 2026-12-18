package cobolparity.oracle;

import java.nio.charset.StandardCharsets;

/**
 * What a finished command left behind, byte for byte.
 *
 * @param exitCode 0 to 255; a command killed by signal n reports 128 + n
 * @param stdout everything it wrote to standard output
 * @param stderr everything it wrote to standard error
 */
public record CommandResult(int exitCode, byte[] stdout, byte[] stderr) {

    /** Standard output as text. Only for tools whose output is known to be text. */
    String stdoutText() {
        return new String(stdout, StandardCharsets.UTF_8);
    }

    /** One line for an error message: the exit code and whatever the command said. */
    String describeFailure() {
        String said = (new String(stderr, StandardCharsets.UTF_8) + stdoutText()).strip();
        return "exit code " + exitCode + (said.isEmpty() ? "" : ": " + said);
    }
}
