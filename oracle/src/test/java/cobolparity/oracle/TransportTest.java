package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/** This machine's launcher changes no byte in either direction, and reports exit codes exactly. */
@Tag("oracle")
class TransportTest {
    private static final byte[] NO_INPUT = {};
    private static final long SEED = 20261219L;

    private final Launcher launcher = Launcher.forThisMachine();

    static Stream<Named<byte[]>> payloads() {
        byte[] allValues = new byte[256];
        for (int i = 0; i < allValues.length; i++) {
            allValues[i] = (byte) i;
        }
        // Larger than any pipe buffer, with every pair of neighbouring bytes likely to occur.
        byte[] large = new byte[1 << 20];
        new SplittableRandom(SEED).nextBytes(large);
        return Stream.of(
                Named.of("all 256 byte values", allValues),
                Named.of("line endings", "\r\n\n\r\r\n\r\r\n\n\u001a\r\n".getBytes(StandardCharsets.ISO_8859_1)),
                Named.of("no final line feed", "A\nB".getBytes(StandardCharsets.ISO_8859_1)),
                Named.of("nothing", NO_INPUT),
                Named.of("1 MiB of random bytes, seed " + SEED, large));
    }

    /** The hash is computed on the Linux side, so this checks the inward direction alone. */
    @ParameterizedTest
    @MethodSource("payloads")
    void standardInputArrivesUnchanged(byte[] payload) throws Exception {
        try (WorkDirectory directory = new WorkDirectory(launcher)) {
            directory.write("payload", payload);
            CommandResult hash = launcher.run(List.of("sha256sum", directory.path("payload")), NO_INPUT);
            String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
            assertEquals(expected, hash.stdoutText().split(" ")[0]);
        }
    }

    @ParameterizedTest
    @MethodSource("payloads")
    void standardOutputAndErrorReturnUnchanged(byte[] payload) {
        try (WorkDirectory directory = new WorkDirectory(launcher)) {
            directory.write("payload", payload);
            String file = directory.path("payload");

            CommandResult out = launcher.run(List.of("cat", file), NO_INPUT);
            assertArrayEquals(payload, out.stdout());
            assertEquals(0, out.stderr().length);
            assertEquals(0, out.exitCode());

            directory.write("script", ("cat " + file + " >&2\n").getBytes(StandardCharsets.US_ASCII));
            CommandResult err = launcher.run(List.of("sh", directory.path("script")), NO_INPUT);
            assertArrayEquals(payload, err.stderr());
            assertEquals(0, err.stdout().length);
            assertEquals(0, err.exitCode());
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "exit 0      | 0",
        "exit 1      | 1",
        "exit 9      | 9",
        "exit 255    | 255",
        "kill -9 $$  | 137",
        "kill -11 $$ | 139",
    })
    void exitCodeIsReportedAsLinuxDoes(String script, int expected) {
        try (WorkDirectory directory = new WorkDirectory(launcher)) {
            directory.write("script", (script + "\n").getBytes(StandardCharsets.US_ASCII));
            assertEquals(expected, launcher.run(List.of("sh", directory.path("script")), NO_INPUT).exitCode());
        }
    }

    @Test
    void workDirectoryIsInTheLinuxFileSystemAndIsRemoved() {
        WorkDirectory directory = new WorkDirectory(launcher);
        try (directory) {
            directory.write("file", NO_INPUT);
            assertEquals(0, launcher.run(List.of("test", "-f", directory.path("file")), NO_INPUT).exitCode());
            String type = launcher.run(List.of("stat", "-f", "-c", "%T", directory.path()), NO_INPUT).stdoutText();
            assertEquals(false, type.startsWith("v9fs"), type);
        }
        assertEquals(1, launcher.run(List.of("test", "-e", directory.path()), NO_INPUT).exitCode());
    }
}
