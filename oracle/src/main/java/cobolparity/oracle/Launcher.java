package cobolparity.oracle;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Runs commands on the Linux system that has GnuCOBOL. Standard input goes in, and standard
 * output, standard error and the exit code come out, unchanged.
 *
 * <p>Every launcher gives the same result for the same command, so nothing above this
 * interface knows which one is in use.
 */
public interface Launcher {

    /**
     * Runs a command and waits for it to finish.
     *
     * @param command the program and its arguments. Arguments are restricted to characters
     *     that no command line between here and the program can change; pass anything else
     *     through standard input or a file
     * @param stdin the bytes the command reads from standard input
     * @throws OracleException if the command cannot be started or does not finish
     */
    CommandResult run(List<String> command, byte[] stdin);

    /** Names the system this launcher runs commands on, for messages. */
    String target();

    /** The launcher for the operating system this JVM runs on. */
    static Launcher forThisMachine() {
        String os = System.getProperty("os.name");
        if (os.startsWith("Windows")) {
            return new WslLauncher("Ubuntu-24.04");
        }
        if (os.equals("Linux")) {
            return new DirectLauncher();
        }
        throw new OracleException("the oracle runs on Linux, or on Windows through WSL; this is " + os);
    }

    /** Rejects a command with an argument that a command line could change. */
    static void requirePlainArguments(List<String> command) {
        for (String argument : command) {
            if (!PlainArgument.PATTERN.matcher(argument).matches()) {
                throw new IllegalArgumentException("argument is not plain enough to pass safely: [" + argument + "]");
            }
        }
    }

    /** Holds the pattern, because interface fields would be public. */
    final class PlainArgument {
        private static final Pattern PATTERN = Pattern.compile("[A-Za-z0-9_./:=,%+@${}-]+");

        private PlainArgument() {}
    }
}
