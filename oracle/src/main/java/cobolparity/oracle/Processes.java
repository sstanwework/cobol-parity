package cobolparity.oracle;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Starts a process and moves raw bytes in and out of it. */
final class Processes {
    /** Far longer than any command needs. A first call may have to start the WSL virtual machine. */
    private static final long LIMIT_SECONDS = 120;

    private Processes() {}

    static CommandResult run(List<String> command, Map<String, String> environment, byte[] stdin) {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.environment().putAll(environment);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new OracleException("cannot start " + command.getFirst() + ": " + e.getMessage(), e);
        }
        // All three streams move at once: a process blocks when a pipe nobody reads is full.
        ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();
        try {
            Future<byte[]> stdout = streams.submit(() -> process.getInputStream().readAllBytes());
            Future<byte[]> stderr = streams.submit(() -> process.getErrorStream().readAllBytes());
            streams.submit(() -> writeAndClose(process.getOutputStream(), stdin));
            if (!process.waitFor(LIMIT_SECONDS, TimeUnit.SECONDS)) {
                throw new OracleException(unfinished(command));
            }
            return new CommandResult(
                    process.exitValue(),
                    stdout.get(LIMIT_SECONDS, TimeUnit.SECONDS),
                    stderr.get(LIMIT_SECONDS, TimeUnit.SECONDS));
        } catch (TimeoutException e) {
            throw new OracleException(unfinished(command), e);
        } catch (ExecutionException e) {
            throw new OracleException("cannot read the output of " + command, e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OracleException("interrupted while running " + command, e);
        } finally {
            process.destroyForcibly();
            streams.shutdownNow();
        }
    }

    private static String unfinished(List<String> command) {
        return "no result after " + LIMIT_SECONDS + " seconds from " + command;
    }

    private static void writeAndClose(OutputStream out, byte[] bytes) {
        try (out) {
            out.write(bytes);
        } catch (IOException e) {
            // The process ended without reading all its input. Its exit code says whether
            // that was a failure.
        }
    }
}
