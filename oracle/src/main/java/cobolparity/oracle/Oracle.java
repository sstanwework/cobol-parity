package cobolparity.oracle;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * GnuCOBOL at the pinned version. The only way to get an instance is {@link #open()}, which
 * checks the installation against oracle/oracle.lock first.
 */
public final class Oracle {
    /** The flags that define the reference. ADR-0002 explains each one. */
    private static final List<String> COMPILE =
            List.of("cobc", "-x", "-std=default", "-fixed", "-o", "prog", "prog.cbl");

    /** Time limits enforced on the Linux side, where killing wsl.exe might not reach. */
    private static final String COMPILE_SECONDS = "60";
    private static final String RUN_SECONDS = "20";

    /**
     * Runs the program, read by sh from standard input. The program's output goes to a file first, where ulimit stops it
     * at {@link Batch#MOST_OUTPUT} bytes, as in a batch. Then the file comes back as the script's output.
     */
    private static final byte[] RUN = """
            ulimit -f %d
            ./prog < /dev/null > output
            ran=$?
            cat output
            exit $ran
            """.formatted(Batch.MOST_OUTPUT / 512).getBytes(StandardCharsets.US_ASCII);

    private static final byte[] NO_INPUT = {};

    private final Launcher launcher;

    private Oracle(Launcher launcher) {
        this.launcher = launcher;
    }

    /**
     * Finds GnuCOBOL from this machine and checks its version.
     *
     * @throws OracleException if GnuCOBOL is unavailable or is not the pinned version
     */
    public static Oracle open() {
        return open(Launcher.forThisMachine(), OracleVersions.locked());
    }

    static Oracle open(Launcher launcher, OracleVersions locked) {
        Oracle oracle = new Oracle(launcher);
        locked.requireSameAs(oracle.liveVersions(), launcher.target());
        return oracle;
    }

    /**
     * Compiles a program with GnuCOBOL and runs it with empty standard input.
     *
     * @param source the program's bytes, exactly as stored on disk
     * @throws RejectedByOracleException if GnuCOBOL does not compile the program
     * @throws OracleException if the run takes longer than its time limit, or writes {@link Batch#MOST_OUTPUT} bytes or
     *     more
     */
    public ProgramResult compileAndRun(byte[] source) throws RejectedByOracleException {
        try (WorkDirectory directory = new WorkDirectory(launcher)) {
            directory.write("prog.cbl", source);
            CommandResult compiled = runIn(directory, COMPILE_SECONDS, COMPILE, NO_INPUT, String.join(" ", COMPILE));
            if (compiled.exitCode() != 0) {
                throw new RejectedByOracleException(compiled.describeFailure());
            }
            CommandResult run = runIn(directory, RUN_SECONDS, List.of("sh"), RUN, "./prog");
            if (run.stdout().length >= Batch.MOST_OUTPUT) {
                throw new OracleException(
                        "./prog wrote " + Batch.MOST_OUTPUT + " bytes or more, the most that one run can write");
            }
            return new ProgramResult(run.stdout(), run.exitCode());
        }
    }

    /**
     * Compiles and runs many programs in one call, several at a time. Each one is treated as
     * {@link #compileAndRun} treats it, but one that does not end only has a result that says so. On Windows this
     * is much faster, because a call has to start wsl.exe.
     *
     * @param sources printable ASCII, each with a line feed at its end
     * @return one result for each program, in the same order
     */
    public List<BatchResult> compileAndRunAll(List<byte[]> sources) {
        return compileAndRunAll(sources, RUN_SECONDS);
    }

    List<BatchResult> compileAndRunAll(List<byte[]> sources, String runSeconds) {
        if (sources.isEmpty()) {
            return List.of();
        }
        String compile = "timeout " + COMPILE_SECONDS + " " + String.join(" ", COMPILE);
        String run = "timeout " + runSeconds + " ./prog";
        CommandResult result = runClean(List.of(), List.of("sh"), Batch.script(sources, compile, run));
        if (result.exitCode() != 0) {
            throw new OracleException("a batch of " + sources.size() + " programs gave " + result.describeFailure());
        }
        return Batch.results(result.stdout(), sources.size());
    }

    /** @param what names the command in the message if it does not finish */
    private CommandResult runIn(
            WorkDirectory directory, String seconds, List<String> command, byte[] stdin, String what) {
        List<String> limited = new ArrayList<>(List.of("timeout", seconds));
        limited.addAll(command);
        CommandResult result = runClean(List.of("-C", directory.path()), limited, stdin);
        if (result.exitCode() == Batch.STOPPED) {
            throw new OracleException(what + " did not finish in " + seconds + " seconds");
        }
        return result;
    }

    private OracleVersions liveVersions() {
        String ubuntu = query("cat", "/etc/os-release").lines()
                .filter(line -> line.startsWith("VERSION_ID="))
                .map(line -> line.substring("VERSION_ID=".length()).replace("\"", ""))
                .findFirst()
                .orElse("");
        String packageVersion = query("dpkg-query", "-W", "-f=${Version}", "gnucobol3");
        String cobc = query("cobc", "--version").lines().findFirst().orElse("");
        return new OracleVersions(ubuntu, packageVersion, cobc);
    }

    private String query(String... command) {
        CommandResult result = runClean(List.of(), List.of(command), NO_INPUT);
        if (result.exitCode() != 0) {
            throw new OracleException("GnuCOBOL is not available on " + launcher.target() + ": "
                    + String.join(" ", command) + " gave " + result.describeFailure());
        }
        return result.stdoutText();
    }

    /**
     * Runs a command with a cleared environment, so neither a locale nor a COB_ setting can change
     * the output, and only what the Ubuntu packages installed is found.
     */
    private CommandResult runClean(List<String> envOptions, List<String> command, byte[] stdin) {
        List<String> full = new ArrayList<>(List.of("env", "-i"));
        full.addAll(envOptions);
        full.addAll(List.of("PATH=/usr/bin:/bin", "LC_ALL=C"));
        full.addAll(command);
        return launcher.run(full, stdin);
    }
}
