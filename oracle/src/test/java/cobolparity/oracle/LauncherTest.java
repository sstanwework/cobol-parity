package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What every launcher refuses, checked without starting the oracle. */
class LauncherTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "two words", "\"quoted\"", "it's", "back\\slash", "a;b", "a&b", "a|b", "a>b", "*", "a\nb", "a\tb", "é"})
    void argumentsThatACommandLineCouldChangeAreRefused(String argument) {
        List<String> command = List.of("echo", argument);
        assertThrows(IllegalArgumentException.class, () -> new WslLauncher("Any").run(command, new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> new DirectLauncher().run(command, new byte[0]));
    }

    @Test
    void argumentsTheHarnessNeedsArePlain() {
        assertDoesNotThrow(() -> Launcher.requirePlainArguments(
                List.of("dpkg-query", "-W", "-f=${Version}", "gnucobol3", "PATH=/usr/bin:/bin", "/tmp/cobol-parity.aZ09")));
    }

    @Test
    void aProgramThatCannotStartIsAnOracleFailure() {
        OracleException e = assertThrows(
                OracleException.class,
                () -> Processes.run(List.of("no-such-program-cobol-parity"), Map.of(), new byte[0]));
        assertTrue(e.getMessage().startsWith("cannot start no-such-program-cobol-parity"), e.getMessage());
    }
}
