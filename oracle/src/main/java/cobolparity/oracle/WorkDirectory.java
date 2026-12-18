package cobolparity.oracle;

import java.util.List;
import java.util.regex.Pattern;

/**
 * A new directory in the Linux file system, deleted on close. It is under /tmp and never under
 * /mnt, so no Windows file system can touch the bytes.
 */
final class WorkDirectory implements AutoCloseable {
    private static final Pattern CREATED = Pattern.compile("/tmp/cobol-parity\\.[A-Za-z0-9]{10}");
    private static final byte[] NO_INPUT = {};

    private final Launcher launcher;
    private final String path;

    WorkDirectory(Launcher launcher) {
        this.launcher = launcher;
        CommandResult created = launcher.run(List.of("mktemp", "-d", "/tmp/cobol-parity.XXXXXXXXXX"), NO_INPUT);
        String name = created.stdoutText().strip();
        // The path is deleted recursively later, so accept nothing but what was asked for.
        if (created.exitCode() != 0 || !CREATED.matcher(name).matches()) {
            throw new OracleException("cannot create a directory on " + launcher.target() + ": "
                    + created.describeFailure());
        }
        this.path = name;
    }

    /** The absolute Linux path of a file in this directory. */
    String path(String fileName) {
        return path + "/" + fileName;
    }

    /** The absolute Linux path of this directory. */
    String path() {
        return path;
    }

    /** Creates a file holding exactly these bytes. */
    void write(String fileName, byte[] content) {
        CommandResult written = launcher.run(List.of("dd", "of=" + path(fileName), "status=none"), content);
        if (written.exitCode() != 0) {
            throw new OracleException("cannot write " + path(fileName) + ": " + written.describeFailure());
        }
    }

    @Override
    public void close() {
        launcher.run(List.of("rm", "-rf", path), NO_INPUT);
    }
}
