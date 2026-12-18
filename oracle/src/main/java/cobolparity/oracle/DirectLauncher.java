package cobolparity.oracle;

import java.util.List;
import java.util.Map;

/** Runs commands directly. For JVMs that already run on Linux. */
public final class DirectLauncher implements Launcher {

    @Override
    public CommandResult run(List<String> command, byte[] stdin) {
        Launcher.requirePlainArguments(command);
        return Processes.run(command, Map.of(), stdin);
    }

    @Override
    public String target() {
        return "this Linux system";
    }
}
