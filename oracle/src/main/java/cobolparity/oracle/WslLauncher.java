package cobolparity.oracle;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Runs commands in a WSL distribution. For JVMs that run on Windows. */
public final class WslLauncher implements Launcher {

    /**
     * Runs its arguments as a command and returns the exit code as Linux reports it. Without
     * this, wsl.exe turns "killed by signal 9" into exit code 9 instead of 137. It is written
     * without spaces or quotes, so no command line has anything to change in it.
     */
    private static final String REPORT_EXIT_CODE = "$@;exit";

    private final String distribution;

    public WslLauncher(String distribution) {
        this.distribution = distribution;
    }

    @Override
    public CommandResult run(List<String> command, byte[] stdin) {
        Launcher.requirePlainArguments(command);
        List<String> full = new ArrayList<>(
                List.of("wsl.exe", "-d", distribution, "--exec", "sh", "-c", REPORT_EXIT_CODE, "sh"));
        full.addAll(command);
        // WSL_UTF8 makes wsl.exe write its own messages as UTF-8 instead of UTF-16.
        CommandResult result = Processes.run(full, Map.of("WSL_UTF8", "1"), stdin);
        if (result.exitCode() < 0 || result.exitCode() > 255) {
            // Linux exit codes fit in a byte, so this one is from wsl.exe itself.
            throw new OracleException("wsl.exe could not use " + target() + ": " + result.describeFailure());
        }
        return result;
    }

    @Override
    public String target() {
        return "the WSL distribution " + distribution;
    }
}
